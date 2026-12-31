#!/usr/bin/env python3
"""Polite, idempotent monitor for HNBGU public notice pages.

No AI-generated claims are published: source titles/dates are preserved, PDFs
are stored unchanged, and each item links back to its official source.
"""
from __future__ import annotations

import calendar
import hashlib
import io
import json
import os
import re
import sys
import time
import uuid
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timedelta, timezone
from urllib.parse import unquote, urljoin, urlparse, urlunparse

import requests
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry
from bs4 import BeautifulSoup
from hnbgu_academic_documents import dates_in_text, extract_academic_events, extract_pdf_text_with_ocr
from hnbgu_ai_calendar import extract_events_with_ai
from hnbgu_notice_excerpt import NoticeExcerpt, describe_notice
from hnbgu_content_router import extract_academic_content
from hnbgu_source_index import read_source_key_pages
from hnbgu_run_guard import latest_production_run, monitor_paused, should_start_automatic
from hnbgu_source_fetch import (SourceFetcher, SourceTooLarge, SourceResponse, allowed_url,
                                BASE_DOMAIN, USER_AGENT)

DISCOVERY_SEEDS = (
    "https://www.hnbgu.ac.in/index.php/sitemap",
    "https://www.hnbgu.ac.in/",
)
SOURCE_KEYWORDS = (
    "whatsnew", "notice", "notices", "notification", "circular", "appointment",
    "examination", "exam", "admission", "academic-calendar", "academic_calendar",
    "prospectus", "merit", "news", "recruitment", "scholarship", "result",
    "holiday", "calendar", "date-sheet", "datesheet", "time-table", "timetable",
    "syllabus", "vacancy", "selection", "interview",
)
SOURCES = (
    # Process base examination tables before the latest "What's New" revisions.
    # Revised date sheets then supersede matching dates from the original schedule.
    "https://www.hnbgu.ac.in/main-examination",
    "https://www.hnbgu.ac.in/index.php/main-examination",
    "https://www.hnbgu.ac.in/index.php/professional-examination",
    "https://www.hnbgu.ac.in/index.php/academic-calendar",
    "https://hnbgu.ac.in/admission-prospectus",
    *(f"https://www.hnbgu.ac.in/notification-circulars?page={page}" for page in range(3)),
    *(f"https://www.hnbgu.ac.in/appointment?page={page}" for page in range(3)),
    "https://www.hnbgu.ac.in/allwhatsnew",
)
BUCKET = "hnbgu-official-documents"
MAX_PDF_BYTES = 24 * 1024 * 1024
MAX_ITEMS_PER_SOURCE = 20
MAX_DYNAMIC_SOURCE_PAGES = 16
SOURCE_FETCH_WORKERS = 3
ARCHIVE_WINDOW_DAYS = 180
IMPORTANT_WINDOW_DAYS = 7
CAMPUS_ZONE = timezone(timedelta(hours=5, minutes=30))
_HEARTBEAT_LAST_WRITE = 0.0
_EVENT_BATCHES: dict[tuple[str, str], list[dict]] = {}
_EVENT_LAST_FLUSH: dict[tuple[str, str], float] = {}
SESSION = requests.Session()
SESSION.headers.update({"User-Agent": USER_AGENT, "Accept": "text/html,application/pdf;q=0.9,*/*;q=0.8"})
# Retry transient upstream and Supabase failures. POSTs here are safe to retry:
# notices use source_key upserts and PDF objects use content-addressed paths + x-upsert.
RETRY_POLICY = Retry(
    total=4, connect=4, read=4, status=4,
    backoff_factor=1.0, respect_retry_after_header=True,
    status_forcelist=(408, 425, 429, 500, 502, 503, 504),
    allowed_methods=frozenset({"GET", "POST"}),
    raise_on_status=False,
)
ADAPTER = HTTPAdapter(max_retries=RETRY_POLICY, pool_connections=10, pool_maxsize=10)
SESSION.mount("https://", ADAPTER)
SESSION.mount("http://", ADAPTER)

SOURCE_FETCHER = SourceFetcher()


VIDEO_HOSTS = ("youtube.com", "youtu.be", "youtube-nocookie.com", "vimeo.com", "dailymotion.com", "dai.ly")


def is_video_url(url: str) -> bool:
    """Identify video destinations that must never become student notices."""
    parsed = urlparse((url or "").strip())
    host = (parsed.hostname or "").lower()
    if any(host == domain or host.endswith("." + domain) for domain in VIDEO_HOSTS):
        return True
    return (parsed.path or "").lower().endswith((".mp4", ".m3u8", ".webm", ".mov"))


def is_hindi_locale_url(url: str) -> bool:
    """Recognize the university's Hindi-localized URL namespace."""
    path = (urlparse((url or "").strip()).path or "").lower()
    return bool(re.search(r"(?:^|/)hi(?:/|$)", path))


def contains_devanagari(value: str) -> bool:
    """Keep Hindi-language source titles out of canonical English notice records."""
    return bool(re.search("[\\u0900-\\u097f]", value or ""))


def canonical_url(url: str) -> str:
    parsed = urlparse(url)
    host = (parsed.hostname or "").lower()
    if host == "www.hnbgu.ac.in":
        host = BASE_DOMAIN
    path = re.sub(r"/+", "/", parsed.path or "/")
    return urlunparse(("https", host, path, "", parsed.query, ""))


def fetch(url: str, timeout: int = 35) -> SourceResponse:
    # Cache only successful public page reads for this invocation, including the
    # discovery scan. All body reads are retried by the bounded source transport.
    return SOURCE_FETCHER.fetch(url, read_timeout=min(timeout, 25), cache=True)


def is_relevant_source(url: str, label: str = "") -> bool:
    """Accept real university information listings, not generic profile pages."""
    if is_video_url(url) or is_hindi_locale_url(url):
        return False
    parsed = urlparse(url)
    path = (parsed.path or "").lower().replace("_", "-")
    label_text = " ".join((label or "").lower().split())
    # These sitemap entries are informational landing pages, not content feeds.
    # Keep them only when their visible navigation label explicitly identifies a
    # notice/result/calendar listing.
    non_listing_markers = (
        "about-department", "/about/", "/faculty/", "/people/", "/staff/",
        "/profile/", "/contact", "/course-description",
        "career-counselling-placement-service", "placement-service",
        "/facilities/", "/facility/", "sports-facilities", "sports-infrastructure",
    )
    has_listing_label = any(term in label_text for term in (
        "notice", "circular", "notification", "result", "examination",
        "academic calendar", "date sheet", "timetable", "syllabus",
        "admission", "recruitment", "scholarship", "vacancy", "application",
        "selection", "interview", "news",
    ))
    if any(marker in path for marker in non_listing_markers) and not has_listing_label:
        return False

    candidate = (path + " " + label_text).replace(" ", "-")
    return any(keyword in candidate for keyword in SOURCE_KEYWORDS)


ACADEMIC_DOCUMENT_KEYWORDS = (
    "date sheet", "datesheet", "date-sheet", "time table", "timetable",
    "exam schedule", "examination schedule", "examination date",
    "academic calendar", "holiday list", "holiday notice", "semester examination",
    "end semester", "practical examination", "exam form", "examination form",
    "admit card", "academic schedule", "semester schedule",
    "back paper examination", "internal assessment",
    "assignment", "project work", "submission deadline", "last date for submission",
    "syllabus", "curriculum", "course structure", "scheme of examination",
    "exam time table", "course curriculum", "course outline", "unit wise", "unit-wise",
)

NOTICE_ROW_KEYWORDS = (
    "notice", "circular", "notification", "result", "examination", "exam",
    "date sheet", "datesheet", "timetable", "time table", "admission",
    "merit", "counselling", "counseling", "prospectus", "scholarship",
    "recruitment", "vacancy", "appointment", "selection", "interview",
    "academic calendar", "holiday", "syllabus", "registration", "application",
    "convocation", "commencement", "semester", "entrance", "ph.d", "phd",
    "fellowship", "award", "ordinance", "regulation", "fee", "last date",
)



NAVIGATION_ONLY_LABELS = {
    "english", "hindi", "हिंदी", "हिन्दी", "home", "about", "contact",
    "login", "log in", "search", "menu", "main content", "skip to main content",
    "accessibility", "sitemap",
}


SECTION_LANDING_PATHS = {
    "70-anniversary-of-constitution-day/notifications", "allwhatsnew",
    "training-and-placement-cell/notifications", "convocation/notifications",
    "notification-circulars", "entrance-examination", "professional-examination",
    "online-admission-form", "admission-counseling", "academic-calendar",
    "admission-form", "admission-prospectus",
}


def is_section_landing_page(url: str) -> bool:
    parsed = urlparse(url)
    return (
        parsed.hostname in ("hnbgu.ac.in", "www.hnbgu.ac.in")
        and not parsed.query
        and parsed.path.removeprefix("/index.php").strip("/").lower() in SECTION_LANDING_PATHS
    )


def is_navigation_only_label(title: str) -> bool:
    normalized = " ".join((title or "").casefold().split())
    return normalized in NAVIGATION_ONLY_LABELS

def is_relevant_notice_row(title: str) -> bool:
    normalized = " ".join((title or "").casefold().split())
    return (
        len(normalized) >= 4
        and not contains_devanagari(title)
        and any(term in normalized for term in NOTICE_ROW_KEYWORDS)
    )


def is_listing_source_page(url: str, label: str = "") -> bool:
    """A crawlable listing page, distinct from a PDF/link discovered inside it."""
    path = urlparse(url).path.lower()
    if path.endswith((".pdf", ".doc", ".docx", ".xls", ".xlsx", ".png", ".jpg", ".jpeg")):
        return False
    return is_relevant_source(url, label)



CALENDAR_EVENT_KEYWORDS = (
    "academic calendar", "university calendar", "admission prospectus", "prospectus 2026",
    "holiday list", "holiday notice",
    "academic schedule", "semester schedule", "campus event calendar",
    "commencement schedule", "academic events calendar",
    # HNBGU publishes dated academic events as ordinary notices/date sheets,
    # not always under a page or filename containing the word "calendar".
    "commencement of classes", "commencement of academic session",
    "class commencement", "date sheet", "datesheet", "date-sheet",
    "examination schedule", "exam schedule", "examination dates", "exam dates",
    "examination time table", "exam time table", "time table", "timetable", "semester examination schedule",
)

ACADEMIC_DOCUMENT_PARSER_VERSION = "2026-12-17-content-aware-notice-calendar-v5"


def is_exam_center_document(title: str, source_url: str = "") -> bool:
    evidence = " ".join((title or "", source_url or "")).casefold().replace("_", " ")
    evidence = re.sub(r"[-_/]+", " ", evidence)
    return bool(re.search(r"\bexam(?:ination)?\s+cent(?:er|re)\b", evidence))


def is_deterministic_calendar_document(title: str, source_url: str = "") -> bool:
    """Date sheets and holiday tables are parsed from source tables, never guessed by AI."""
    evidence = " ".join((title or "", source_url or "")).casefold().replace("_", " ")
    evidence = re.sub(r"[-_/]+", " ", evidence)
    return any(keyword in evidence for keyword in (
        "date sheet", "datesheet", "examination schedule", "exam schedule",
        "admission prospectus", "prospectus 2026",
        "examination dates", "exam dates",
        "examination time table", "exam time table", "time table", "timetable",
        "holiday list", "gazette and restricted holiday",
    ))


def apply_official_reference_routing(classification: dict, title: str, source_url: str = "") -> dict:
    """Keep official date-sheet/holiday/exam-centre PDFs visible without urgent pushes.

    Their calendar rows are separately parsed and audience-scoped; the PDF itself
    remains available as an official reference in the student notice feed.
    """
    result = dict(classification)
    if not (
        is_deterministic_calendar_document(title, source_url)
        or is_exam_center_document(title, source_url)
    ):
        return result
    review_reason = str(result.get("audience_review_reason") or "").casefold()
    reference_evidence = " ".join((title or "", source_url or "")).casefold()
    # Never override the explicit safeguards for postgraduate/clinical or staff
    # documents; only mixed UG reference PDFs and semester-only exam-centre lists
    # receive the safe, non-urgent student-feed route.
    if any(term in review_reason for term in ("postgraduate", "clinical", "staff", "governance", "recruitment")):
        return result
    if re.search(r"\b(recruitment|faculty|staff|interview|appointment|selection|tender|quotation)\b", reference_evidence):
        return result
    audience = result.get("audience") or {"isEntireUniversity": True}
    result["audience"] = audience
    result["audience_review_required"] = False
    result["audience_review_reason"] = ""
    result["scope"] = "Official HNBGU reference"
    result["notify"] = False
    result["important"] = False
    result["priority"] = "NORMAL"
    result["importance_reason"] = "Official reference PDF; no urgent alert."
    result["notify_reason"] = "Urgent push suppressed; the official PDF remains in the normal updates digest."
    result["routing_reason"] = (
        "Official reference PDF is visible in notices; individual calendar events retain their verified course/semester audience."
    )
    return result


def is_calendar_event_candidate(title: str, source_url: str = "") -> bool:
    """Select official documents likely to contain dated university/student events.

    Do not require the literal word 'calendar': HNBGU commonly publishes
    commencement dates and examination schedules as ordinary notices.
    """
    evidence = " ".join((title or "", source_url or "")).casefold().replace("_", " ")
    evidence = re.sub(r"[-_/]+", " ", evidence)
    # Exam-centre allocations are notices, not dated academic events.
    if is_exam_center_document(title, source_url):
        return False
    if any(keyword in evidence for keyword in CALENDAR_EVENT_KEYWORDS):
        return True
    # "Commencement of B.Ed First Semester" and similar official HNBGU
    # notices omit both "calendar" and the phrase "commencement of classes".
    return bool(
        re.search(r"\bcommencement\b", evidence)
        and re.search(r"\b(classes?|semester|academic session|course)\b", evidence)
        and not re.search(r"\b(interview|recruitment|appointment|selection)\b", evidence)
    )

def is_academic_document_candidate(title: str, source_url: str = "") -> bool:
    """Restrict calendar extraction to documents likely to contain academic dates."""
    evidence = " ".join((title or "", source_url or "")).lower().replace("_", " ")
    return any(keyword in evidence for keyword in ACADEMIC_DOCUMENT_KEYWORDS)

ACADEMIC_EVENT_TEXT_KEYWORDS = (
    "exam", "examination", "date sheet", "datesheet", "timetable", "time table",
    "semester", "commencement", "academic session", "classes begin", "class begin",
    "holiday", "vacation", "last date", "deadline", "submission", "registration",
    "admission", "internal assessment", "practical", "assignment", "project",
    "entrance", "counselling", "counseling", "result",
)


def is_academic_event_text_candidate(title: str, source_text: str) -> bool:
    """Detect dated academic content even when the listing title is only 'Notice'."""
    text = " ".join((title or "", source_text or "")).casefold()
    if not dates_in_text(source_text or ""):
        return False
    return any(keyword in text for keyword in ACADEMIC_EVENT_TEXT_KEYWORDS)


def source_version_fingerprint(item: dict, *, parser_versioned: bool = False) -> str:
    """Stable source version; parser-versioned documents are rescanned after parser changes."""
    parts = [
        str(item.get("title", "")),
        str(item.get("source_last_updated", "")),
        canonical_url(item["source_link"]) if item.get("source_link") else "",
    ]
    if parser_versioned:
        parts.append(ACADEMIC_DOCUMENT_PARSER_VERSION)
        if "holiday" in (parts[0] + " " + parts[2]).casefold():
            parts.append("holiday-text-v1")
    return hashlib.sha256("\n".join(parts).encode("utf-8")).hexdigest()



def source_item_key(item: dict) -> str:
    """Build a stable key for linked and unlinked source rows.

    Rows without a downloadable URL still need a deterministic identity.
    Optional source fields are read defensively so one sparse row cannot
    abort processing of an entire listing page.
    """
    linked = str(item.get("source_link") or "").strip()
    if linked:
        identity = canonical_url(linked)
    else:
        parsed_page = urlparse(canonical_url(str(item.get("source_page_url") or "")))
        normalized_path = re.sub(r"^/index\.php(?=/|$)", "", parsed_page.path or "/").rstrip("/") or "/"
        normalized_page = urlunparse((parsed_page.scheme, parsed_page.netloc, normalized_path, "", parsed_page.query, ""))
        identity = "\n".join((
            normalized_page,
            " ".join(str(item.get("title") or "").casefold().split()),
            str(item.get("source_last_updated") or "").strip(),
        ))
    return hashlib.sha256(identity.encode("utf-8")).hexdigest()


def should_suppress_notice_feed(
    *,
    structured_candidate: bool,
    ai_status: str,
    review_error: bool,
    proposed_count: int,
    review_count: int,
    published_count: int,
    dry_run: bool,
    title: str,
) -> bool:
    """Suppress a duplicate notice only when structured content really routes.

    Review-only documents and mixed valid/review proposals are not published
    atomically, so their general notice must remain visible.
    """
    title_is_dedicated = bool(re.search(
        r"\b(assignment|assignments|project work|submission deadline|last date (of|for) submission|deadline|date sheet|datesheet|examination schedule|exam time table|scheme of examination|syllabus|curriculum|course structure|course curriculum|unit[- ]wise|course outline)\b",
        title or "",
        re.I,
    ))
    structured_publishable = (
        dry_run and proposed_count > 0 and review_count == 0
    ) or (
        not dry_run and published_count > 0
    )
    return bool(
        structured_candidate
        and ai_status == "VALIDATED"
        and not review_error
        and structured_publishable
        and title_is_dedicated
    )



def build_live_progress_payload(
    metrics: dict,
    *,
    pages_ok: int,
    pages_failed: int,
    records_discovered: int,
    academic_scans: int,
    academic_events: int,
    errors_count: int,
) -> dict:
    """Expose cumulative counters while the crawl is still running."""
    return {
        "pages_ok": pages_ok,
        "pages_failed": pages_failed,
        "records_discovered": records_discovered,
        "notices_new": metrics.get("notices_new", 0),
        "notices_updated": metrics.get("notices_updated", 0),
        "notices_unchanged": metrics.get("notices_unchanged", 0),
        "pdfs_downloaded": metrics.get("pdfs_downloaded", 0),
        "pdfs_failed": metrics.get("pdfs_failed", 0),
        "academic_scans": academic_scans,
        "academic_events": academic_events,
        "errors_count": errors_count,
    }

def build_structured_failure_review(
    source_key: str,
    source_url: str,
    source_hash: str,
    title: str,
    reason: str,
    pdf_text: str = "",
) -> dict:
    """Create one idempotent private-review entry when AI routing is unavailable."""
    review_id = hashlib.sha256(
        f"{source_key}|{source_hash}|ai-extraction-failed".encode("utf-8")
    ).hexdigest()[:32]
    return {
        "id": f"hnbgu_review_{review_id}",
        "source_document_key": source_key,
        "source_url": source_url,
        "source_hash": source_hash,
        "proposed_category": "UNCLASSIFIED",
        "confidence": 0,
        "reason": (
            "Automatic academic extraction failed. Manual course, semester and "
            "content-category verification is required before student-facing routing. "
            + (reason or "AI extraction unavailable.")
        )[:500],
        "extracted_payload": {
            "document_title": title[:500],
            "extraction_status": "FAILED",
            "failure_reason": (reason or "AI extraction unavailable.")[:700],
            "pdf_text_preview": (pdf_text or "")[:8000],
        },
    }


def build_calendar_failure_review(
    source_key: str,
    source_url: str,
    source_hash: str,
    title: str,
    reason: str,
    pdf_text: str = "",
    ai_trace: dict | None = None,
) -> dict:
    """Create an idempotent moderator task when calendar extraction yields no verified events."""
    review_id = hashlib.sha256(
        f"{source_key}|{source_hash}|calendar-human-review".encode("utf-8")
    ).hexdigest()[:32]
    trace = ai_trace or {}
    failure_reason = (reason or "No verified calendar events were extracted.")[:700]
    return {
        "id": f"hnbgu_calendar_review_{review_id}",
        "source_document_key": source_key,
        "source_url": source_url,
        "source_hash": source_hash,
        "proposed_category": "ACADEMIC_CALENDAR",
        "confidence": 0,
        "reason": (
            "Calendar extraction did not produce a verified event. A Moderator must inspect "
            "the official source and report dates, course and semester scope. "
            + failure_reason
        )[:500],
        "extracted_payload": {
            "document_title": title[:500],
            "extraction_status": str(trace.get("status") or "NEEDS_REVIEW")[:80],
            "review_kind": "ACADEMIC_CALENDAR",
            "failure_reason": failure_reason,
            "pdf_text_preview": (pdf_text or "")[:8000],
            "ai_provider": str(trace.get("provider") or "")[:120],
            "ai_model": str(trace.get("model") or "")[:160],
            "ai_attempts": trace.get("attempts") or [],
            "ai_response": str(trace.get("response") or "")[:4000],
        },
    }


def should_hold_document_for_review(*, structured_candidate: bool, ai_status: str) -> bool:
    """Fail closed for academic PDFs when structured extraction did not complete."""
    return bool(structured_candidate and ai_status == "FAILED")

def extract_sitemap_locations(soup: BeautifulSoup, base_url: str) -> list[str]:
    """Read XML sitemap loc values, keeping only official HNBGU HTTPS URLs."""
    locations = []
    for node in soup.find_all("loc"):
        raw = node.get_text(" ", strip=True)
        if not raw:
            continue
        candidate = canonical_url(urljoin(base_url, raw))
        if allowed_url(candidate):
            locations.append(candidate)
    return list(dict.fromkeys(locations))


def discover_source_pages() -> list[str]:
    """Discover newly added HNBGU source sections from XML sitemaps and HTML navigation.

    New item URLs are not hardcoded. The crawl is limited to HTTPS HNBGU domains and
    subdomains; external destinations are retained as outbound links but never crawled.
    """
    discovered: list[str] = []
    visited_sitemaps: set[str] = set()
    discovery_failures = 0

    def inspect_seed(seed: str, depth: int = 0) -> None:
        nonlocal discovery_failures
        if seed in visited_sitemaps or depth > 2 or len(visited_sitemaps) >= 8:
            return
        visited_sitemaps.add(seed)
        response = None
        try:
            response = fetch(seed)
            soup = BeautifulSoup(response.content, "html.parser")
            locations = extract_sitemap_locations(soup, response.url)
            for candidate in locations:
                path = urlparse(candidate).path.lower()
                if path.endswith(".xml") and depth < 2:
                    inspect_seed(candidate, depth + 1)
                elif is_listing_source_page(candidate):
                    discovered.append(candidate)

            # HTML sitemaps and the homepage are handled alongside XML loc nodes.
            html_soup = BeautifulSoup(response.text, "html.parser")
            for anchor in html_soup.select("a[href]"):
                candidate = canonical_url(urljoin(response.url, anchor["href"].strip()))
                label = " ".join(anchor.get_text(" ", strip=True).split())
                if not allowed_url(candidate):
                    continue
                if candidate.rstrip("/") == canonical_url(response.url).rstrip("/"):
                    continue
                if is_listing_source_page(candidate, label):
                    discovered.append(candidate)
        except Exception as exc:
            discovery_failures += 1
            print(f"WARNING source discovery failed for {seed}: {exc}")
        finally:
            if response is not None:
                response.close()

    for seed in DISCOVERY_SEEDS:
        inspect_seed(seed)

    # Prioritize canonical notice/result/exam feeds before broader academic pages.
    def source_priority(url: str) -> tuple[int, str]:
        path = urlparse(url).path.lower()
        if any(word in path for word in ("notification", "notice", "whatsnew", "circular")):
            rank = 0
        elif any(word in path for word in ("examination", "exam", "date-sheet", "academic-calendar", "result")):
            rank = 1
        elif any(word in path for word in ("admission", "merit", "scholarship", "recruitment", "vacancy")):
            rank = 2
        elif any(word in path for word in ("appointment", "syllabus", "prospectus", "holiday")):
            rank = 3
        else:
            rank = 4
        return rank, url

    # Add pagination links from the highest-value source pages first.
    pages = sorted(set(discovered), key=source_priority)
    for page_url in pages[:MAX_DYNAMIC_SOURCE_PAGES]:
        response = None
        try:
            response = fetch(page_url, timeout=25)
            soup = BeautifulSoup(response.text, "html.parser")
            for anchor in soup.select("a[href], link[rel='next']"):
                href = anchor.get("href", "").strip()
                if not href:
                    continue
                candidate = canonical_url(urljoin(response.url, href))
                if not allowed_url(candidate):
                    continue
                parsed = urlparse(candidate)
                label = " ".join(anchor.get_text(" ", strip=True).split())
                if "page=" in parsed.query or is_listing_source_page(candidate, label):
                    if candidate != canonical_url(response.url):
                        discovered.append(candidate)
        except Exception as exc:
            print(f"WARNING pagination discovery failed for {page_url}: {exc}")
        finally:
            if response is not None:
                response.close()

    if discovery_failures >= len(DISCOVERY_SEEDS) and not discovered:
        raise RuntimeError("All HNBGU sitemap/homepage discovery seeds failed")
    result = sorted(set(discovered), key=source_priority)[:MAX_DYNAMIC_SOURCE_PAGES]
    print(f"Dynamic HNBGU discovery: {len(result)} additional source pages; seed_failures={discovery_failures}")
    return result


_DATE_PREFIX_RE = re.compile(r"^(?:last\s+updated|updated\s+on|published\s+on|posted\s+on|dated?|date)\s*[:\-]?\s*", re.I)
_ORDINAL_DAY_RE = re.compile(r"\b(\d{1,2})(?:st|nd|rd|th)\b", re.I)
_EMBEDDED_DATE_RE = re.compile(
    r"\b(?:\d{4}[-/.]\d{1,2}[-/.]\d{1,2}|\d{1,2}[-/.]\d{1,2}[-/.]\d{4}|\d{1,2}\s+[A-Za-z]{3,9},?\s+\d{4})\b"
)
_URL_YEAR_MONTH_RE = re.compile(r"/sites/default/files/(\d{4})/(\d{2})/|/sites/default/files/(\d{4})-(\d{2})/")
_DATE_FORMATS = (
    "%d/%m/%Y", "%d-%m-%Y", "%d.%m.%Y",
    "%d %B %Y", "%d %b %Y", "%d %B, %Y", "%d %b, %Y",
    "%Y-%m-%d", "%Y/%m/%d", "%Y.%m.%d",
)


def parse_date_optional(value: str) -> tuple[str, int | None]:
    """Parse an explicit source date into epoch millis, or None when unverifiable."""
    cleaned = " ".join((value or "").split())
    if not cleaned:
        return "", None
    candidates = [cleaned]
    stripped = _ORDINAL_DAY_RE.sub(r"\1", _DATE_PREFIX_RE.sub("", cleaned)).strip(" .,;:-")
    if stripped and stripped != cleaned:
        candidates.append(stripped)
    for match in _EMBEDDED_DATE_RE.finditer(_ORDINAL_DAY_RE.sub(r"\1", cleaned)):
        token = match.group(0).strip()
        if token not in candidates:
            candidates.append(token)
    for candidate in candidates:
        for fmt in _DATE_FORMATS:
            try:
                parsed = datetime.strptime(candidate, fmt).replace(tzinfo=timezone.utc)
                if 2015 <= parsed.year <= 2035:
                    return cleaned, int(parsed.timestamp() * 1000)
            except ValueError:
                pass
    return cleaned, None


def parse_date(value: str) -> tuple[str, int]:
    cleaned, parsed_ms = parse_date_optional(value)
    if parsed_ms is not None:
        return cleaned, parsed_ms
    return cleaned, int(datetime.now(timezone.utc).timestamp() * 1000)


def url_year_month(url: str) -> tuple[int, int] | None:
    """Extract (year, month) from HNBGU Drupal upload paths like /sites/default/files/2026-06/."""
    match = _URL_YEAR_MONTH_RE.search(str(url or ""))
    if not match:
        return None
    year = int(match.group(1) or match.group(3))
    month = int(match.group(2) or match.group(4))
    if 2015 <= year <= 2035 and 1 <= month <= 12:
        return year, month
    return None


def past_month_end_ms(url: str, *, now_ms: int | None = None) -> int | None:
    """Return a conservative upper-bound millis for an older YYYY-MM upload URL, else None."""
    ym = url_year_month(url)
    if ym is None:
        return None
    year, month = ym
    current_ms = now_ms if now_ms is not None else monitor_now_ms()
    current_dt = datetime.fromtimestamp(current_ms / 1000, tz=timezone.utc)
    if (year, month) >= (current_dt.year, current_dt.month):
        return None
    last_day = calendar.monthrange(year, month)[1]
    end_dt = datetime(year, month, last_day, 23, 59, 59, tzinfo=timezone.utc)
    return min(int(end_dt.timestamp() * 1000), current_ms)


def is_archived_source_item(item: dict, now_ms: int | None = None) -> bool:
    """Keep old archive rows out of the live feed while preserving their trace."""
    raw_date = " ".join(str(item.get("source_last_updated", "")).split())
    current_ms = now_ms if now_ms is not None else monitor_now_ms()
    cutoff_ms = current_ms - ARCHIVE_WINDOW_DAYS * 24 * 60 * 60 * 1000
    if raw_date:
        _, published_ms = parse_date_optional(raw_date)
        if published_ms is not None:
            return published_ms < cutoff_ms
    # Undated items with a verified old upload path (e.g. /sites/default/files/2025-05/)
    # are archived too; undated items without a URL month remain conservatively kept.
    fallback_end_ms = past_month_end_ms(str(item.get("source_link") or ""), now_ms=current_ms)
    return fallback_end_ms is not None and fallback_end_ms < cutoff_ms


def classify(title: str) -> tuple[str, bool]:
    """Backward-compatible coarse category/importance classifier."""
    text = title.lower()
    if any(k in text for k in ("exam", "examination", "date sheet", "datesheet", "admit card", "back paper", "result", "answer key")):
        important = any(k in text for k in (
            "date sheet", "datesheet", "exam date", "admit card",
            "last date", "date extension", "extended", "result"
        ))
        return "EXAM", important
    if any(k in text for k in ("admission", "counselling", "counseling", "merit list", "hostel", "registration")):
        return "ACADEMIC", any(k in text for k in ("last date", "date extension", "merit list", "counselling schedule"))
    if any(k in text for k in (
        "syllabus", "academic calendar", "academic session", "commencement of classes",
        "commencement of academic session", "internal", "semester", " sem ", "course", "holiday",
    )):
        return "ACADEMIC", any(k in text for k in ("holiday list", "university closed", "last date", "revised calendar"))
    if any(k in text for k in ("placement", "internship", "job", "recruitment")):
        return "PLACEMENT", any(k in text for k in ("last date", "interview", "walk-in"))
    if any(k in text for k in ("sports", "tournament", "selection trial", "fest", "seminar", "workshop", "event")):
        return "EVENT", False
    return "GENERAL", False


BSC_COURSE_IDS = (
    "bsc_cs", "bsc_life", "bsc_phy", "bsc_chem", "bsc_math", "bsc_bot",
    "bsc_zoo", "bsc_micro", "bsc_biochem", "bsc_biotech", "bsc_geology",
    "bsc_stats", "bsc_geog", "bsc_anthro", "bsc_econ", "bsc_defence",
    "bsc_yogic", "bsc_forestry", "bsc_horti",
)
BTECH_COURSE_IDS = ("btech_cse", "btech_ece", "btech_it", "btech_me", "btech_ie")

COURSE_PATTERNS = {
    "bsc_life": r"\b(b\.?\s*sc\.?\s*life\s*sciences?|life\s*sciences?)\b",
    "bsc_cs": r"\b(b\.?\s*sc\.?\s*(computer\s*science|cs)|computer\s*science)\b",
    "bsc_phy": r"\b(b\.?\s*sc\.?\s*physics|physics)\b",
    "bsc_chem": r"\b(b\.?\s*sc\.?\s*chemistry|chemistry)\b",
    "bsc_math": r"\b(b\.?\s*sc\.?\s*maths?|mathematics?)\b",
    "bsc_bot": r"\b(b\.?\s*sc\.?\s*botany|botany)\b",
    "bsc_zoo": r"\b(b\.?\s*sc\.?\s*zoology|zoology)\b",
    "bsc_micro": r"\b(b\.?\s*sc\.?\s*microbiology|microbiology)\b",
    "bsc_biochem": r"\b(b\.?\s*sc\.?\s*biochemistry|biochemistry)\b",
    "bsc_biotech": r"\b(b\.?\s*sc\.?\s*biotechnology|biotechnology)\b",
    "bsc_geology": r"\b(b\.?\s*sc\.?\s*geology|geology)\b",
    "bsc_stats": r"\b(b\.?\s*sc\.?\s*statistics?|statistics?)\b",
    "bsc_geog": r"\b(b\.?\s*sc\.?\s*geography|geography)\b",
    "bsc_anthro": r"\b(b\.?\s*sc\.?\s*anthropology|anthropology)\b",
    "bsc_econ": r"\b(b\.?\s*sc\.?\s*economics?|economics?)\b",
    "bsc_defence": r"\b(defence\s*studies|defense\s*studies)\b",
    "bsc_yogic": r"\b(yogic\s*science|yoga\s*science)\b",
    "bsc_forestry": r"\b(forestry)\b",
    "bsc_horti": r"\b(horticulture)\b",
    "bcom": r"\b(b\.?\s*com\.?|commerce)\b",
    "bba": r"\b(b\.?\s*b\.?\s*a\.?|business\s*administration)\b",
    "btech_cse": r"\b(b\.?\s*tech\.?\s*(computer\s*science|cse)|computer\s*science\s*engineering)\b",
    "btech_ece": r"\b(electronics\s*(and|&)\s*communication|b\.?\s*tech\.?\s*ece)\b",
    "btech_it": r"\b(information\s*technology|b\.?\s*tech\.?\s*it)\b",
    "btech_me": r"\b(mechanical\s*engineering|b\.?\s*tech\.?\s*me)\b",
    "btech_ie": r"\b(instrumentation\s*engineering|b\.?\s*tech\.?\s*ie)\b",
    "bpharm": r"\b(b\.?\s*pharm|pharmacy)\b",
    "bhm": r"\b(b\.?\s*h\.?\s*m\.?|hotel\s*management)\b",
    "bed": r"\b(b\.?\s*ed\.?|bachelor\s*of\s*education)\b",
    "bped": r"\b(b\.?\s*p\.?\s*ed\.?|physical\s*education)\b",
    "blib": r"\b(b\.?\s*lib|library\s*science)\b",
    "ba_hons": r"\b(b\.?\s*a\.?\s*(honours|hons)|bachelor\s*of\s*arts)\b",
    "ba_jmc": r"\b(journalism|mass\s*communication|ba\s*jmc)\b",
}


def extract_pdf_text(data: bytes, max_pages: int = 8, *, keep_lines: bool = False) -> str:
    """Extract bounded native/OCR text for routing; the source PDF stays unchanged."""
    if not data:
        return ""
    try:
        raw = extract_pdf_text_with_ocr(
            data, max_pages=max_pages, max_ocr_pages=min(max_pages, 6)
        )
        if keep_lines:
            return raw[:16000]
        # Keep blank-line boundaries so a PDF masthead with phone/email is
        # filtered separately from the first instruction. Join wrapped lines.
        blocks = re.split(r"\n[ \t\r]*\n", raw)
        return "\n\n".join(" ".join(block.split()) for block in blocks if block.strip())[:16000]
    except Exception as exc:
        print(f"WARNING PDF text extraction unavailable: {exc}")
        return ""



def semester_scope_from_text(value: str) -> list[int]:
    """Return semester numbers explicitly evidenced by a title or document text."""
    text = " ".join((value or "").casefold().split())
    if re.search(r"\bodd\s*(?:semester|sem\.?)\b", text):
        return [1, 3, 5, 7]
    if re.search(r"\beven\s*(?:semester|sem\.?)\b", text):
        return [2, 4, 6, 8]

    mapping = {
        "first": 1, "1st": 1,
        "second": 2, "2nd": 2,
        "third": 3, "3rd": 3,
        "fourth": 4, "4th": 4,
        "fifth": 5, "5th": 5,
        "sixth": 6, "6th": 6,
        "seventh": 7, "7th": 7,
        "eighth": 8, "8th": 8,
        "i": 1, "ii": 2, "iii": 3, "iv": 4,
        "v": 5, "vi": 6, "vii": 7, "viii": 8,
    }
    pattern = re.compile(
        r"\b(?:semester|sem\.?)\s*(1st|2nd|3rd|4th|5th|6th|7th|8th|"
        r"first|second|third|fourth|fifth|sixth|seventh|eighth|"
        r"1|2|3|4|5|6|7|8|i{1,3}|iv|v|vi|vii|viii)\b"
        r"|\b(1st|2nd|3rd|4th|5th|6th|7th|8th|"
        r"first|second|third|fourth|fifth|sixth|seventh|eighth|"
        r"1|2|3|4|5|6|7|8|i{1,3}|iv|v|vi|vii|viii)\s*(?:semester|sem\.?)\b",
        re.I,
    )
    result: list[int] = []
    for match in pattern.finditer(text):
        raw = (match.group(1) or match.group(2) or "").casefold()
        number = int(raw) if raw.isdigit() else mapping.get(raw)
        if number in range(1, 9) and number not in result:
            result.append(number)
    return result


def is_student_academic_document_candidate(title: str, pdf_text: str = "") -> bool:
    """Identify student academic PDFs without mistaking staff exams/recruitment for student content."""
    title_text = " ".join((title or "").casefold().split())
    staff_or_governance = bool(re.search(
        r"\b(recruitment|promotion|staff|employee|non[- ]?teaching|"
        r"assistant registrar|registrar|driver post|ldce|group[- ]?[abc]\s+posts?|"
        r"guest faculty|faculty recruitment|research associate|research assistant|"
        r"junior research fellow|jrf|project assistant|field worker|"
        r"roster|convocation|academic council|executive council)\b",
        title_text,
        re.IGNORECASE,
    ))
    if staff_or_governance:
        return False
    title_candidate = bool(re.search(
        r"\b(assignment|assignments|project work|submission deadline|"
        r"last date (?:of|for) submission|date sheet|datesheet|"
        r"examination schedule|exam time table|exam form|examination form|"
        r"form submission|date extension of examination|exam center|exam centre|"
        r"examination cent(?:er|re)|back[- ]paper examination|"
        r"special back[- ]paper|scheme of examination|"
        r"syllabus|curriculum|course structure|course curriculum|"
        r"unit[- ]wise|course outline|internal assessment|internal theory|"
        r"internal[- ]external|student assessment|semester examination|"
        r"odd semester|even semester)\b",
        title_text,
        re.IGNORECASE,
    ))
    if title_candidate:
        return True
    # Do not promote arbitrary notices to academic documents because the PDF
    # happens to mention an exam/assignment in a footer or unrelated section.
    academic_context = bool(re.search(
        r"\b(date\s*sheet|datesheet|timetable|time\s*table|exam(?:ination)?|"
        r"assignment|course\s*work|syllabus|curriculum|admission|entrance|"
        r"academic\s+session|commencement\s+of\s+classes|"
        r"semester|question\s+paper)\b",
        title_text,
        re.IGNORECASE,
    ))
    pdf_excerpt = (pdf_text or "")[:5000]
    pdf_candidate = bool(re.search(
        r"\b(assignment|assignments|project work|submission deadline|"
        r"last date (?:of|for) submission|date sheet|datesheet|"
        r"examination schedule|exam time table|exam form|examination form|"
        r"form submission|exam center|exam centre|examination cent(?:er|re)|"
        r"back[- ]paper examination|special back[- ]paper|"
        r"scheme of examination|syllabus|curriculum|course structure|"
        r"course curriculum|unit[- ]wise|course outline|internal theory|"
        r"internal[- ]external)\b",
        pdf_excerpt,
        re.IGNORECASE,
    ))
    pdf_context = bool(re.search(
        r"\b(semester|course|student|department|programme|program|"
        r"examination|academic session|year|b\.?\s*sc|b\.?\s*a|"
        r"b\.?\s*com|m\.?\s*sc|m\.?\s*a)\b",
        pdf_excerpt,
        re.IGNORECASE,
    ))
    # A generic "Notification No. ..." title can still be academic when the
    # opening PDF text independently contains both a specific academic action
    # and course/semester/student context. Staff/governance titles were rejected
    # above, so this does not revive recruitment or convocation false positives.
    return pdf_candidate and (academic_context or pdf_context)

def classify_content(title: str, pdf_text: str = "") -> dict:
    """Classify content, its importance and academic audience using evidence in title/PDF."""
    title_text = " ".join((title or "").lower().split())
    evidence = " ".join((title_text, (pdf_text or "")[:12000].lower()))
    category, title_important = classify(title_text)
    context_category, _ = classify(evidence)
    # A PDF can contain unrelated course/exam tables or references. Only let
    # document text refine a generic title when the title itself identifies an
    # academic document type; convocation, recruitment and governance notices
    # must not inherit EXAM/ASSIGNMENT labels from incidental PDF text.
    academic_title_context = bool(
        re.search(
            r"\b(date\s*sheet|datesheet|timetable|time\s*table|exam(?:ination)?|"
            r"assignment|course\s*work|syllabus|admission|entrance|result|"
            r"academic\s+calendar|semester|question\s+paper)\b",
            title_text,
            flags=re.IGNORECASE,
        )
        # Some HNBGU listing rows use a generic title such as "Notice". In that
        # case, only dated academic evidence in the PDF body may refine category
        # and student audience; incidental words without a source date cannot.
        or is_academic_event_text_candidate(title, pdf_text)
    )
    if category == "GENERAL" and context_category != "GENERAL" and academic_title_context:
        category = context_category
    staff_or_governance_notice = bool(re.search(
        r"\b(recruitment|promotion|staff|employee|non[- ]?teaching|"
        r"assistant registrar|registrar|driver post|ldce|group[- ]?[abc]\s+posts?|"
        r"guest faculty|faculty recruitment|research associate|research assistant|"
        r"junior research fellow|jrf|project assistant|field worker|roster|"
        r"deputation|librarian|internal audit officer|director of physical education|"
        r"convocation committee|affiliation processing fees?|"
        r"temporary positions?|project fellow|walk[- ]?in[- ]interview|"
        r"post of|posts of|vacanc(?:y|ies)|appointment)\b",
        title_text,
        flags=re.IGNORECASE,
    ))
    if staff_or_governance_notice:
        category = (
            "PLACEMENT"
            if any(term in title_text for term in (
                "recruitment", "vacancy", "vacancies", "research associate",
                "research assistant", "project fellow", "guest faculty",
                "walk-in-interview", "temporary positions",
            ))
            else "GENERAL"
        )
    important_terms = (
        "revised date sheet", "revised datesheet", "date sheet", "datesheet",
        "admit card", "result declared", "result notification", "back paper",
        "exam form", "examination form", "last date", "deadline", "date extended",
        "extension of date", "merit list", "counselling schedule", "counseling schedule",
        "holiday list", "university closed",
    )
    important = title_important or any(term in title_text for term in important_terms)
    # Only genuinely time-sensitive exam/result/application changes send a push.
    notify_terms = (
        "date sheet", "datesheet", "admit card", "result", "back paper",
        "exam form", "examination form", "last date", "deadline",
        "date extended", "extension of date", "merit list", "counselling schedule",
        "counseling schedule",
    )
    # Push decisions must be supported by the source title, not a stray
    # deadline/result phrase elsewhere in a multi-page PDF.
    notify = any(term in title_text for term in notify_terms)
    if staff_or_governance_notice:
        important = False
        notify = False
    if category == "GENERAL" and "holiday" in evidence:
        category = "ACADEMIC"

    # Prefer the title. Use PDF evidence only when it identifies one semester
    # (or explicitly says Odd/Even Semester); do not cross-combine mixed tables.
    semester_values = semester_scope_from_text(title_text)
    if not staff_or_governance_notice and not semester_values and pdf_text and academic_title_context:
        pdf_semesters = semester_scope_from_text((pdf_text or "")[:6000])
        if len(pdf_semesters) == 1 or pdf_semesters in ([1, 3, 5, 7], [2, 4, 6, 8]):
            semester_values = pdf_semesters
    semester = semester_values[0] if len(semester_values) == 1 else None
    semester_label = (
        f"Semester {semester_values[0]}" if len(semester_values) == 1
        else ("Semesters " + ", ".join(map(str, semester_values)) if semester_values else "")
    )

    # Avoid routing unmapped postgraduate/clinical notices to undergraduate
    # cohorts simply because a subject name overlaps (for example, MDS Microbiology).
    postgraduate = bool(re.search(
        r"\b(m\.?\s*sc\.?|m\.?\s*a\.?|m\.?\s*com\.?|m\.?\s*tech\.?|m\.?\s*pharm\.?|m\.?\s*lib\.?|m\.?\s*ed\.?|mca|mba|ll\.?m\.?|ph\.?d\.?|master(?:'s)?|postgraduate|post-graduate|\bpg\b|b\.?\s*d\.?\s*s\.?|m\.?\s*d\.?\s*s\.?)",
        title_text,
        flags=re.IGNORECASE,
    ))
    matched_courses = [
        course_id for course_id, pattern in COURSE_PATTERNS.items()
        if re.search(pattern, title_text, flags=re.IGNORECASE)
    ]
    generic_btech = bool(re.search(
        r"\b(?:b\.?\s*tech\.?|bachelor\s+of\s+technology)(?=\s|$|[.,;:])",
        title_text, flags=re.IGNORECASE,
    ))
    mixed_btech_programmes = bool(re.search(
        r"\b(?:b\.?\s*(?:sc|a|com|ed|pharm|h\.?m|p\.?ed|lib|ca)\.?|b\.?\s*b\.?\s*a\.?|m\.?\s*ed\.?)\b",
        title_text, flags=re.IGNORECASE,
    ))
    specific_btech = any(course_id in BTECH_COURSE_IDS for course_id in matched_courses)
    if generic_btech and mixed_btech_programmes:
        # Do not guess which part of a mixed-programme announcement is intended.
        matched_courses = []
    elif generic_btech and not specific_btech:
        matched_courses.extend(BTECH_COURSE_IDS)
    explicit_bsc = bool(re.search(
        r"\b(b\.?\s*sc\.?|bsc|bachelor(?:'s)?\s+of\s+science)\b",
        title_text,
        flags=re.IGNORECASE,
    ))
    explicit_non_bsc_degree = bool(re.search(
        r"\b(m\.?\s*sc\.?|m\.?\s*tech\.?|b\.?\s*tech\.?|b\.?\s*com\.?|b\.?\s*b\.?\s*a\.?|b\.?\s*ed\.?|b\.?\s*p\.?\s*ed\.?|b\.?\s*pharm\.?|b\.?\s*lib\.?|b\.?\s*a\.?)\b",
        title_text,
        flags=re.IGNORECASE,
    ))
    # A generic "professional courses" title may cover several unrelated
    # programmes. A single course name found in the first PDF pages is not
    # enough evidence to narrow that notice to one course.
    generic_professional = bool(re.search(
        r"\bprofessional\s+(?:courses?|programmes?|programs?)\b",
        title_text,
        flags=re.IGNORECASE,
    ))
    if staff_or_governance_notice or postgraduate or generic_professional:
        # Unmapped postgraduate/clinical and multi-programme professional
        # notices are not safely inferable from an overlapping subject word.
        matched_courses = []
    elif explicit_non_bsc_degree and not explicit_bsc:
        matched_courses = [course_id for course_id in matched_courses if not course_id.startswith("bsc_")]

    # If the title is broad (for example, "Date sheet for programmes"), use the
    # opening PDF pages only when the title itself did not identify a course.
    if (
        not matched_courses and pdf_text and academic_title_context
        and not staff_or_governance_notice and not postgraduate
        and not generic_professional and not explicit_non_bsc_degree
    ):
        first_pages = (pdf_text or "")[:6000].lower()
        matched_courses = [
            course_id for course_id, pattern in COURSE_PATTERNS.items()
            if re.search(pattern, first_pages, flags=re.IGNORECASE)
        ]

    generic_bsc = not staff_or_governance_notice and not postgraduate and bool(re.search(
        r"\b(b\.?\s*sc\.?|bsc|bachelor(?:'s)?\s+of\s+science)(?:\s|$)",
        title_text,
        flags=re.IGNORECASE,
    ))
    if matched_courses:
        audience = {
            "isEntireUniversity": False,
            "allCampuses": True,
            "campuses": [],
            "allCourses": False,
            "courseIds": list(dict.fromkeys(matched_courses)),
            "allSemesters": not bool(semester_values),
            "semesters": semester_values,
            "allSections": True,
            "sections": [],
        }
        scope = ", ".join(matched_courses)
        if semester_label:
            scope += f" · {semester_label}"
    elif generic_bsc:
        audience = {
            "isEntireUniversity": False,
            "allCampuses": True,
            "campuses": [],
            "allCourses": False,
            "courseIds": list(BSC_COURSE_IDS),
            "allSemesters": not bool(semester_values),
            "semesters": semester_values,
            "allSections": True,
            "sections": [],
        }
        scope = "All B.Sc. programmes" + (f" · {semester_label}" if semester_label else "")
    elif semester_values and not postgraduate:
        audience = {
            "isEntireUniversity": False,
            "allCampuses": True,
            "campuses": [],
            "allCourses": True,
            "courseIds": [],
            "allSemesters": False,
            "semesters": semester_values,
            "allSections": True,
            "sections": [],
        }
        scope = f"All courses · {semester_label}"
    else:
        audience = {"isEntireUniversity": True}
        scope = "Entire HNBGU"
    # Do not narrow a multi-programme professional notice to one UG cohort
    # merely because its PDF happens to mention that course first.
    semester_only_scope = bool(
        semester_values and not matched_courses and not generic_bsc
        and not staff_or_governance_notice and not postgraduate and not generic_professional
    )
    audience_review_required = bool(
        staff_or_governance_notice
        or ((postgraduate or generic_professional) and not matched_courses)
        or semester_only_scope
    )
    audience_review_reason = (
        "The source title identifies a staff, recruitment or university-governance process; "
        "it must not be targeted to student courses without manual verification."
        if staff_or_governance_notice else
        "The title identifies multiple professional programmes but no single verified CampusOne course scope; a course name appearing inside the PDF is insufficient to narrow the audience."
        if generic_professional else
        "The programme is postgraduate/clinical and is not mapped to a verified CampusOne course ID."
        if postgraduate else
        f"The semester scope ({semester_label}) is known, but no verified course is identified."
        if semester_only_scope else ""
    )
    if audience_review_required:
        important = False
        notify = False
        scope = (
            "Audience review required · Staff/governance notice"
            if staff_or_governance_notice else
            "Audience review required · Professional programmes"
            if generic_professional else
            f"Audience review required · {semester_label}; course not identified"
            if semester_only_scope else
            "Audience review required · Entire HNBGU"
        )
    priority = "HIGH" if important else "NORMAL"
    if staff_or_governance_notice:
        routing_reason = "Staff/governance notice; withheld from student course targeting pending manual review."
    elif matched_courses:
        routing_reason = "Title/PDF evidence matched the verified course catalogue patterns."
    elif generic_bsc:
        routing_reason = "A generic B.Sc. signal was found; routed to the verified B.Sc. course set."
    elif semester_only_scope:
        routing_reason = "Semester scope was identified without a verified course; held for private audience review instead of broadcasting across all courses."
    elif semester_values and not postgraduate:
        routing_reason = "Semester scope was explicitly identified."
    elif postgraduate:
        routing_reason = "Postgraduate/clinical programme is outside the verified course catalogue; audience requires manual review."
    else:
        routing_reason = "No verified course or semester scope was identified; retained as university-wide."
    matched_important = next((term for term in important_terms if term in title_text), "")
    importance_reason = (
        f"Matched high-priority evidence: {matched_important}"
        if matched_important else
        ("Title-level classifier marked this as important." if title_important else "No configured high-priority evidence matched.")
    )
    matched_notify = next((term for term in notify_terms if term in title_text), "")
    notify_reason = (
        f"Push keyword matched: {matched_notify}"
        if matched_notify else "No urgent exam/result/deadline push keyword matched."
    )
    if audience_review_required:
        notify_reason = (
            "Push suppressed: staff/governance notice is not verified as student-audience content."
            if staff_or_governance_notice else
            "Push suppressed: programme/cohort scope is not mapped to a verified course ID."
        )
    return {
        "category": category,
        "important": important,
        "notify": notify,
        "priority": priority,
        "audience": audience,
        "scope": scope,
        "routing_reason": routing_reason,
        "importance_reason": importance_reason,
        "notify_reason": notify_reason,
        "audience_review_required": audience_review_required,
        "audience_review_reason": audience_review_reason,
    }


def find_pdf_link(row, page_url: str) -> str:
    """Return the best official linked document/page, not only URLs ending in .pdf."""
    ranked = []
    for anchor in row.find_all("a", href=True):
        href = anchor["href"].strip()
        if not href or href.startswith(("javascript:", "mailto:", "tel:", "#")):
            continue
        decoded_href = unquote(href)
        # The university sometimes exposes a shortened display URL with an
        # ellipsis in the actual href. It can never resolve to the real PDF.
        if "\u2026" in decoded_href or "..." in decoded_href:
            continue
        candidate = urljoin(page_url, href)
        if is_video_url(candidate):
            continue
        # External result portals may be linked from official HNBGU pages.
        # Preserve HTTPS destinations, but never crawl or download them.
        parsed_candidate = urlparse(candidate)
        if parsed_candidate.scheme != "https" or not parsed_candidate.hostname:
            continue
        label = " ".join(anchor.get_text(" ", strip=True).lower().split())
        path = urlparse(candidate).path.lower()
        is_pdf = ".pdf" in path
        row_text = " ".join(row.get_text(" ", strip=True).lower().split())
        if is_pdf:
            filename = unquote(path.rsplit("/", 1)[-1]).lower()
            def normalized_document_tokens(value: str) -> set[str]:
                tokens = set(re.findall(r"[a-z]{4,}", value))
                normalized = set()
                for token in tokens:
                    if token in {"examination", "examinations"}:
                        normalized.add("exam")
                    elif token.endswith("s") and len(token) > 4:
                        normalized.add(token[:-1])
                    else:
                        normalized.add(token)
                return normalized

            filename_tokens = normalized_document_tokens(filename)
            filename_tokens -= {
                "list", "file", "document", "download", "official", "final",
                "revised", "updated", "notice", "order", "university", "hnbgu",
            }
            row_tokens = normalized_document_tokens(row_text + " " + label)
            if len(filename_tokens) >= 2 and not (filename_tokens & row_tokens):
                continue
        action_label = any(word in label for word in ("download", "view", "file", "click here", "read more", "details"))
        relevance = any(word in (label + " " + path) for word in (
            "notice", "result", "exam", "admission", "merit", "holiday", "calendar",
            "prospectus", "circular", "appointment", "scholarship", "recruitment"
        ))
        score = (100 if is_pdf else 0) + (25 if action_label else 0) + (15 if relevance else 0) + (5 if label else 0)
        ranked.append((score, candidate))
    return max(ranked, default=(0, ""))[1]


def pdf_from_landing_page(url: str) -> str:
    if not allowed_url(url):
        return ""
    if ".pdf" in urlparse(url).path.lower():
        return canonical_url(url)
    response = fetch(url, timeout=15)
    try:
        content_type = response.headers.get("Content-Type", "").lower()
        if "pdf" in content_type:
            return canonical_url(response.url)
        if "text/html" not in content_type:
            return ""
        soup = BeautifulSoup(response.text, "html.parser")
        for anchor in soup.select("a[href]"):
            candidate = urljoin(response.url, anchor["href"])
            if allowed_url(candidate) and ".pdf" in urlparse(candidate).path.lower():
                return canonical_url(candidate)
        return ""
    finally:
        response.close()


def parse_source_page(url: str, allow_anchor_fallback: bool = False) -> list[dict]:
    if is_hindi_locale_url(url):
        return []
    response = fetch(url)
    try:
        soup = BeautifulSoup(response.text, "html.parser")
        items = []
        # A revised or fetched date must never replace an explicit publication date.
        publication_columns = {}
        for table in soup.select("table"):
            header = table.find("tr")
            if header:
                for index, cell in enumerate(header.find_all(["th", "td"], recursive=False)):
                    label = " ".join(cell.stripped_strings).casefold().strip(" .:")
                    if label in {"published", "published on", "publish date", "published date",
                                 "date of publication", "publication date", "notice date", "date of issue"}:
                        publication_columns[id(table)] = index
                        break
        rows = soup.select("table tr")
        for row in rows:
            cells = row.find_all(["td", "th"], recursive=False)
            if len(cells) < 2:
                continue
            title_index = 1 if len(cells) > 2 and cells[0].get_text(" ", strip=True).strip().isdigit() else 0
            title = " ".join(cells[title_index].get_text(" ", strip=True).split())
            normalized_title = title.lower().replace("\xa0", " ").strip()
            if (
                is_navigation_only_label(title)
                or len(title) < 4
                or not re.search(r"[A-Za-z\u0900-\u097f]", title)
                or contains_devanagari(title)
                or normalized_title in {
                    "title", "sr. no.", "sr.no.", "s. no.", "s.no.",
                    "sl. no.", "sl.no.", "serial number", "s no",
                }
            ):
                continue
            date_index = publication_columns.get(id(row.find_parent("table")), len(cells) - 1)
            updated = " ".join(cells[date_index].stripped_strings) if date_index < len(cells) else ""
            linked = find_pdf_link(row, response.url)
            video_link = next((
                urljoin(response.url, anchor.get("href", ""))
                for anchor in row.select("a[href]")
                if is_video_url(urljoin(response.url, anchor.get("href", "")))
                and urlparse(urljoin(response.url, anchor.get("href", ""))).scheme == "https"
                and urlparse(urljoin(response.url, anchor.get("href", ""))).hostname
            ), "")
            # Keep a video-only row in the private monitor trace so the admin
            # terminal can preview it. The processing loop marks it SKIPPED
            # before classification, notice writes or notification dispatch.
            if not linked and video_link:
                extra_context = [
                    " ".join(cell.get_text(" ", strip=True).split())
                    for index, cell in enumerate(cells)
                    if index not in {title_index, date_index}
                    and " ".join(cell.get_text(" ", strip=True).split())
                    and not " ".join(cell.get_text(" ", strip=True).split()).isdigit()
                ]
                items.append({
                    "title": title[:500],
                    "description": " · ".join(dict.fromkeys(extra_context))[:1200],
                    "source_page_url": canonical_url(response.url),
                    "source_link": canonical_url(video_link),
                    "source_last_updated": updated,
                })
                if len(items) >= MAX_ITEMS_PER_SOURCE:
                    break
                continue
            # Skip navigation/service rows such as "Hindi", "Sports Board" and
            # "UCCPS". Keep linked documents even when their title is unusually
            # short, but require a meaningful academic/admin title otherwise.
            if not linked and not is_relevant_notice_row(title):
                continue
            extra_context = [
                " ".join(cell.get_text(" ", strip=True).split())
                for index, cell in enumerate(cells)
                if index not in {title_index, date_index}
                and " ".join(cell.get_text(" ", strip=True).split())
                and not " ".join(cell.get_text(" ", strip=True).split()).isdigit()
            ]
            description = " · ".join(dict.fromkeys(extra_context))[:1200]
            items.append({
                "title": title[:500],
                "description": description,
                "source_page_url": canonical_url(response.url),
                "source_link": canonical_url(linked) if linked else "",
                "source_last_updated": updated,
            })
            if len(items) >= MAX_ITEMS_PER_SOURCE:
                break

        if items or not allow_anchor_fallback:
            if not rows and not allow_anchor_fallback:
                raise RuntimeError(f"No notice table found at {url}; page layout may have changed")
            return items

        # Newly added HNBGU sections may publish linked lists/cards instead of tables.
        for anchor in soup.select("main a[href], article a[href], .view-content a[href], table a[href], ul a[href]"):
            if anchor.find_parent(["nav", "header", "footer", "aside"]) or anchor.find_parent(
                attrs={"role": "navigation"}
            ) or anchor.find_parent(class_=re.compile(r"(^|[-_])(menu|navbar|navigation|breadcrumb)([-_]|$)", re.I)):
                continue
            raw_href = anchor["href"].strip()
            decoded_href = unquote(raw_href)
            if "\u2026" in decoded_href or "..." in decoded_href:
                continue
            candidate = urljoin(response.url, raw_href)
            parsed_candidate = urlparse(candidate)
            if parsed_candidate.scheme != "https" or not parsed_candidate.hostname:
                continue
            # Undated section landing pages are crawl targets, never publications.
            if is_section_landing_page(candidate):
                continue
            label = " ".join(anchor.get_text(" ", strip=True).split())
            if is_navigation_only_label(label):
                continue
            parent = anchor.find_parent(["tr", "li", "article"])
            context = " ".join(parent.get_text(" ", strip=True).split()) if parent else label
            title = (context or label).strip()[:500]
            if (
                not title
                or contains_devanagari(title)
                or (not is_video_url(candidate) and not is_relevant_source(candidate, label + " " + title))
                or (is_video_url(candidate) and not (
                    is_relevant_notice_row(title)
                    or any(term in (label + " " + title).lower() for term in (
                        "lecture", "recorded", "class", "webinar", "workshop",
                        "training", "orientation", "course", "examination", "exam",
                        "admission", "syllabus", "notice", "circular", "result",
                    ))
                ))
            ):
                continue
            if candidate.rstrip("/") == canonical_url(response.url).rstrip("/"):
                continue
            parent_description = " ".join(parent.get_text(" ", strip=True).split()) if parent else ""
            description = parent_description.replace(title, "", 1).strip(" ·|:-")[:1200]
            items.append({
                "title": title,
                "description": description,
                "source_page_url": canonical_url(response.url),
                "source_link": canonical_url(candidate),
                "source_last_updated": "",
            })
            if len(items) >= MAX_ITEMS_PER_SOURCE:
                break
        return list({item["source_link"] or item["title"]: item for item in items}.values())
    finally:
        response.close()


def supabase_headers(service_key: str) -> dict:
    return {
        "apikey": service_key,
        "Authorization": f"Bearer {service_key}",
        "Content-Type": "application/json",
        "Accept": "application/json",
    }


def monitor_now_ms() -> int:
    return int(datetime.now(timezone.utc).timestamp() * 1000)


def monitor_event(api_url: str, service_key: str, run_id: str | None,
                  stage: str, message: str, level: str = "INFO",
                  details: dict | None = None) -> None:
    """Best-effort telemetry with a throttled runner heartbeat."""
    global _HEARTBEAT_LAST_WRITE
    if not run_id:
        return
    payload = {
        "run_id": run_id, "level": level, "stage": stage,
        "message": str(message)[:1000], "details": sanitize_postgres_value(details or {}),
        "created_at": monitor_now_ms(),
    }
    # Batch routine events only. Runner transitions and errors flush immediately.
    key = (api_url, run_id)
    pending = _EVENT_BATCHES.setdefault(key, [])
    pending.append(payload)
    now = time.monotonic()
    if (stage == "runner" or level != "INFO" or len(pending) >= 12
            or now - _EVENT_LAST_FLUSH.get(key, -30.0) >= 30):
        batch = _EVENT_BATCHES.pop(key)
        _EVENT_LAST_FLUSH[key] = now
        try:
            response = SESSION.post(
                f"{api_url}/rest/v1/hnbgu_monitor_run_events",
                headers={**supabase_headers(service_key), "Prefer": "return=minimal"},
                json=batch, timeout=20,
            )
            response.raise_for_status()
        except Exception as exc:
            print(f"WARNING monitor telemetry batch failed ({stage}, {len(batch)} events): {exc}")
    # The source page can take several minutes to process its PDFs/AI. Refresh
    # the run heartbeat independently of page counters, at most once per minute.
    now_monotonic = time.monotonic()
    if now_monotonic - _HEARTBEAT_LAST_WRITE >= 60:
        _HEARTBEAT_LAST_WRITE = now_monotonic
        monitor_update_run(api_url, service_key, run_id, {})


def monitor_update_run(api_url: str, service_key: str, run_id: str | None,
                       payload: dict) -> None:
    if not run_id:
        return
    try:
        response = SESSION.patch(
            f"{api_url}/rest/v1/hnbgu_monitor_runs",
            params={"id": f"eq.{run_id}"},
            headers={**supabase_headers(service_key), "Prefer": "return=minimal"},
            json={**payload, "heartbeat_at": monitor_now_ms()},
            timeout=20,
        )
        response.raise_for_status()
    except Exception as exc:
        print(f"WARNING monitor telemetry update failed: {exc}")


def mark_stale_monitor_runs(api_url: str, service_key: str, stale_after_minutes: int = 90) -> None:
    """Close runs whose runner disappeared; allow long diagnostic/production cycles to finish."""
    now = monitor_now_ms()
    cutoff = now - stale_after_minutes * 60 * 1000
    try:
        response = SESSION.patch(
            f"{api_url}/rest/v1/hnbgu_monitor_runs",
            params={"status": "eq.RUNNING", "heartbeat_at": f"lt.{cutoff}"},
            headers={**supabase_headers(service_key), "Prefer": "return=minimal"},
            json={
                "status": "FAILED",
                "finished_at": now,
                "summary": "Runner stopped before final telemetry; marked stale by the next invocation.",
                "last_error": "The workflow ended or was cancelled before the monitor could finalize its run.",
                "heartbeat_at": now,
            },
            timeout=20,
        )
        response.raise_for_status()
    except Exception as exc:
        print(f"WARNING stale monitor-run reconciliation failed: {exc}")


def expire_monitor_details(api_url: str, service_key: str, now: int) -> None:
    """Keep three days of new per-document traces and 45 days of summaries.
    Leave pre-rollout records under the existing retention policy.
    """
    rollout = int(datetime(2026, 12, 19, tzinfo=timezone.utc).timestamp() * 1000)
    cutoff = now - 3 * 86400000
    if cutoff <= rollout or "--dry-run" in sys.argv[1:]:
        return
    for table in ("hnbgu_monitor_run_events", "hnbgu_monitor_run_items"):
        try:
            SESSION.delete(
                f"{api_url}/rest/v1/{table}",
                params={"and": f"(created_at.gte.{rollout},created_at.lt.{cutoff})"},
                headers=supabase_headers(service_key), timeout=30,
            ).raise_for_status()
        except requests.RequestException as exc:
            print(f"WARNING trace retention will retry: {exc}")


def start_monitor_run(api_url: str, service_key: str) -> str | None:
    mark_stale_monitor_runs(api_url, service_key)
    run_id = str(uuid.uuid4())
    workflow_run_id = os.environ.get("GITHUB_RUN_ID", "")
    server_url = os.environ.get("GITHUB_SERVER_URL", "https://github.com").rstrip("/")
    repository = os.environ.get("GITHUB_REPOSITORY", "")
    workflow_url = (
        f"{server_url}/{repository}/actions/runs/{workflow_run_id}"
        if workflow_run_id and repository else ""
    )
    # Include every provider injected by the workflow. Cloudflare was previously
    # omitted here, making a Cloudflare-only configuration look empty in the terminal.
    providers = [
        name for name, key in (
            ("groq", "GROQ_API_KEY"),
            ("openrouter", "OPENROUTER_API_KEY"),
            ("cloudflare", "CLOUDFLARE_API_TOKEN"),
        ) if os.environ.get(key, "").strip()
        and (name != "cloudflare" or os.environ.get("CLOUDFLARE_ACCOUNT_ID", "").strip())
    ]
    now = monitor_now_ms()
    payload = {
        "id": run_id, "status": "RUNNING",
        "trigger_type": os.environ.get("GITHUB_EVENT_NAME", "manual"),
        "workflow_run_id": workflow_run_id,
        "workflow_run_number": int(os.environ.get("GITHUB_RUN_NUMBER", "0") or 0),
        "workflow_name": os.environ.get("GITHUB_WORKFLOW", "HNBGU Official Notice Monitor"),
        "workflow_url": workflow_url,
        "commit_sha": os.environ.get("GITHUB_SHA", ""),
        "started_at": now, "heartbeat_at": now,
        "ai_providers_configured": providers,
        "ai_models_used": [],
    }
    try:
        response = SESSION.post(
            f"{api_url}/rest/v1/hnbgu_monitor_runs",
            headers={**supabase_headers(service_key), "Prefer": "return=minimal"},
            json=payload, timeout=30,
        )
        response.raise_for_status()
        # Keep the run table bounded during production cycles. A diagnostic run
        # must not delete even old telemetry; it writes only its own trace rows.
        if "--dry-run" not in sys.argv[1:]:
            try:
                expire_monitor_details(api_url, service_key, now)
                cutoff = now - 45 * 24 * 60 * 60 * 1000
                SESSION.delete(
                    f"{api_url}/rest/v1/hnbgu_monitor_runs",
                    params={"started_at": f"lt.{cutoff}"},
                    headers=supabase_headers(service_key), timeout=30,
                ).raise_for_status()
            except Exception:
                print("WARNING monitor retention maintenance will retry on a later cycle")
        monitor_event(api_url, service_key, run_id, "runner",
                      "Runner started; connecting to official HNBGU sources.",
                      details={"trigger": payload["trigger_type"], "dry_run": "--dry-run" in sys.argv[1:]})
        return run_id
    except Exception as exc:
        print(f"WARNING monitor run telemetry unavailable: {exc}")
        return None


MONITOR_RUN_ITEM_DEFAULTS = {
    # Keep this allow-list aligned with the SQL table and its telemetry migrations.
    # Every row sent in one PostgREST array must have exactly the same object keys.
    "run_id": "",
    "source_key": "",
    "title": "",
    "source_page_url": "",
    "source_url": "",
    "document_url": "",
    "published_at_text": "",
    "decision": "SKIPPED",
    "category": "",
    "importance": "",
    "notify_students": False,
    "audience": {},
    "audience_scope": "",
    "routing_reason": "",
    "importance_reason": "",
    "notify_reason": "",
    "source_hash": "",
    "pdf_bytes": 0,
    "pdf_text_preview": "",
    "ai_status": "",
    "ai_provider": "",
    "ai_model": "",
    "ai_response": "",
    "ai_attempts": [],
    "extracted_events": [],
    "result_reason": "",
    "error": "",
    "created_at": 0,
    "structured_ai_status": "NOT_INVOKED",
    "structured_ai_provider": "",
    "structured_ai_model": "",
    "structured_ai_attempts": [],
    "structured_ai_response": "",
    "structured_content_counts": {},
    "structured_publish_counts": {},
}


def sanitize_postgres_value(value):
    """Remove PostgreSQL-incompatible NUL characters from text, including nested JSON."""
    if isinstance(value, str):
        return value.replace("\x00", "")
    if isinstance(value, dict):
        return {
            sanitize_postgres_value(key): sanitize_postgres_value(item)
            for key, item in value.items()
        }
    if isinstance(value, (list, tuple)):
        return [sanitize_postgres_value(item) for item in value]
    return value


def normalize_monitor_item_row(row: dict) -> dict:
    """Return homogeneous real table columns with PostgreSQL-safe nested text."""
    normalized = {}
    for column, default in MONITOR_RUN_ITEM_DEFAULTS.items():
        value = row.get(column, default)
        normalized[column] = sanitize_postgres_value(default if value is None else value)
    return normalized


def save_monitor_items(api_url: str, service_key: str, rows: list[dict]) -> int:
    """Persist homogeneous item traces; return the number of rows still lost."""
    if not rows:
        return 0
    failed_rows = 0
    headers = {**supabase_headers(service_key), "Prefer": "return=minimal"}
    for offset in range(0, len(rows), 25):
        batch = [normalize_monitor_item_row(row) for row in rows[offset:offset + 25]]
        try:
            response = SESSION.post(
                f"{api_url}/rest/v1/hnbgu_monitor_run_items",
                headers=headers, json=batch, timeout=45,
            )
            response.raise_for_status()
            continue
        except Exception as exc:
            response_text = getattr(locals().get("response"), "text", "")
            print(
                "WARNING could not persist monitor item batch: "
                f"{exc}; response={response_text[:1200]}"
            )
            # Defend against PostgREST schema-cache/key-shape edge cases without
            # silently discarding a whole batch. One-row inserts are unambiguous.
            if "PGRST102" not in response_text and "All object keys must match" not in response_text:
                failed_rows += len(batch)
                continue
            for row in batch:
                try:
                    single = SESSION.post(
                        f"{api_url}/rest/v1/hnbgu_monitor_run_items",
                        headers=headers, json=[row], timeout=30,
                    )
                    single.raise_for_status()
                except Exception as row_exc:
                    failed_rows += 1
                    row_response = getattr(locals().get("single"), "text", "")
                    print(
                        "ERROR could not persist monitor item row: "
                        f"{row_exc}; response={row_response[:800]}"
                    )
    return failed_rows


def existing_sources(api_url: str, service_key: str) -> dict[str, dict[str, str]]:
    rows = read_source_key_pages(SESSION, api_url, supabase_headers(service_key), "notices", {
        "source_origin": "eq.HNBGU_AUTO",
        "select": "source_key,title,category,priority,notify_students,source_last_updated,source_url,source_page_url,attachment_url,attachment_type,source_hash,audience,created_at,is_hidden",
    })
    return {
        row["source_key"]: {
            "last_updated": row.get("source_last_updated", ""),
            "attachment_url": row.get("attachment_url", ""),
            "attachment_type": row.get("attachment_type", ""),
            "source_hash": row.get("source_hash", ""),
            "audience": row.get("audience") or {},
            "title": row.get("title", ""),
            "category": row.get("category", ""),
            "priority": row.get("priority", ""),
            "notify_students": row.get("notify_students", False),
            "source_url": row.get("source_url", ""),
            "source_page_url": row.get("source_page_url", ""),
            "created_at": int(row.get("created_at") or 0),
            "is_hidden": bool(row.get("is_hidden", False)),
        }
        for row in rows or [] if row.get("source_key")
    }

def should_retry_private_pdf_attachment(linked_url: str, previous: dict | None) -> bool:
    """Retry PDF sources whose published record still only points to the external URL."""
    if not linked_url or not previous:
        return False
    if not previous.get("attachment_url"):
        return True

    attachment_type = str(previous.get("attachment_type") or "").strip().upper()
    parsed_path = unquote(urlparse(linked_url).path or "").lower()
    return attachment_type != "PDF" and parsed_path.endswith(".pdf")


def download_pdf(url: str, *, article: list[str] | None = None) -> bytes | None:
    try:
        response = SOURCE_FETCHER.fetch(url, max_bytes=MAX_PDF_BYTES,
                                        read_timeout=25, budget_seconds=85)
    except SourceTooLarge:
        print(f"SKIP oversized PDF: {url}")
        return None
    # Extensionless Drupal downloads may be served as application/octet-stream.
    if response.content.startswith(b"%PDF-"):
        return response.content
    content_type = response.headers.get("Content-Type", "").lower()
    if article is None or "text/html" not in content_type or not allowed_url(response.url):
        return None
    soup = BeautifulSoup(response.content[:512000], "html.parser")
    for node in soup.select("nav, footer, aside, form, script, style, .views-row"):
        node.decompose()
    roots = soup.select("article, main .field--name-body")
    if not roots or not all(roots[0] in r.parents for r in roots[1:]):
        return None
    article.extend(p.get_text(" ", strip=True) for p in roots[0].select("p")[:20])
    # Follow at most one unambiguous document in this article, never a site-wide link.
    documents = set()
    for node in roots[0].select("a[href], iframe[src], object[data], embed[src]"):
        raw = node.get("href") or node.get("src") or node.get("data") or ""
        candidate = urljoin(response.url, raw.strip())
        if allowed_url(candidate) and unquote(urlparse(candidate).path).lower().endswith(".pdf"):
            documents.add(canonical_url(candidate))
    if len(documents) == 1 and canonical_url(response.url) not in documents:
        return download_pdf(documents.pop())
    return None


STORAGE_UPLOAD_MAX_ATTEMPTS = 4
STORAGE_UPLOAD_RETRYABLE_STATUS = {408, 425, 429, 500, 502, 503, 504, 520, 522, 524}


def upload_pdf(api_url: str, service_key: str, data: bytes) -> tuple[str, str]:
    """Upload a content-addressed PDF with bounded retries for transient storage failures."""
    digest = hashlib.sha256(data).hexdigest()
    path = f"official/{digest}.pdf"
    url = f"{api_url}/storage/v1/object/{BUCKET}/{path}"
    headers = {
        "apikey": service_key,
        "Authorization": f"Bearer {service_key}",
        "Content-Type": "application/pdf",
        "x-upsert": "true",
    }

    for attempt in range(STORAGE_UPLOAD_MAX_ATTEMPTS):
        try:
            response = SESSION.post(
                url,
                headers=headers,
                data=data,
                timeout=120,
            )
            if response.status_code in STORAGE_UPLOAD_RETRYABLE_STATUS:
                if attempt == STORAGE_UPLOAD_MAX_ATTEMPTS - 1:
                    response.raise_for_status()
                print(
                    f"WARNING transient storage upload HTTP {response.status_code}; "
                    f"retrying attempt {attempt + 2}/{STORAGE_UPLOAD_MAX_ATTEMPTS}"
                )
                response.close()
                time.sleep(2 ** attempt)
                continue

            # Permanent client/auth errors are raised immediately, without retries.
            response.raise_for_status()
            return f"{api_url}/storage/v1/object/authenticated/{BUCKET}/{path}", digest
        except (requests.exceptions.ConnectionError, requests.exceptions.Timeout) as exc:
            if attempt == STORAGE_UPLOAD_MAX_ATTEMPTS - 1:
                raise
            print(
                f"WARNING transient storage connection failure ({type(exc).__name__}); "
                f"retrying attempt {attempt + 2}/{STORAGE_UPLOAD_MAX_ATTEMPTS}"
            )
            time.sleep(2 ** attempt)

    raise RuntimeError("Private PDF storage upload exhausted retry attempts.")


def build_notice_payload(item: dict, source_key: str, attachment_url: str,
                         source_hash: str, created_at: int,
                         category: str, notify: bool,
                         audience: dict | None = None,
                         important: bool | None = None,
                         scope: str = "Entire HNBGU",
                         is_hidden: bool = False) -> dict:
    if is_video_url(item.get("source_link", "")) or is_video_url(attachment_url):
        raise ValueError("YouTube/video URLs cannot be published as university notices.")
    if is_hindi_locale_url(item.get("source_page_url", "")) or is_hindi_locale_url(item.get("source_link", "")):
        raise ValueError("Hindi-localized HNBGU source URLs are excluded from canonical notice records.")
    if contains_devanagari(item.get("title", "")):
        raise ValueError("Hindi-script source titles are excluded from canonical notice records.")
    is_important = notify if important is None else important
    excerpt = item.get("_notice_excerpt")
    if not isinstance(excerpt, NoticeExcerpt):
        excerpt = describe_notice(item)
    # Audience, priority, dates and source are already structured fields.
    # An empty body is a source-only notice; never fabricate an instruction.
    body = excerpt.text
    return {
        # Do not send an id: public.notices.id is UUID with a database default.
        "section_key": "global",
        "title": item["title"],
        "body": body,
        "category": category,
        # When no PDF copy is available, keep the newly discovered official
        # HTML/result page as a normal external link inside the app.
        "attachment_url": attachment_url or item.get("source_link") or item["source_page_url"],
        "attachment_type": "PDF" if attachment_url else "LINK",
        "is_pinned": False,
        "priority": "HIGH" if is_important else "NORMAL",
        "is_official": True,
        "author_uid": "hnbgu-official-source",
        "author_name": "HNBGU Official Source",
        "author_role": "ADMIN",
        "is_read": False,
        "audience": audience or {"isEntireUniversity": True},
        "created_at": created_at,
        "source_origin": "HNBGU_AUTO",
        "source_key": source_key,
        "source_url": item["source_link"] or item["source_page_url"],
        "source_page_url": item["source_page_url"],
        "source_last_updated": item["source_last_updated"],
        "source_hash": source_hash,
        "notify_students": notify,
        "is_hidden": bool(is_hidden),
    }


def publish_notice(api_url: str, service_key: str, item: dict, source_key: str,
                   attachment_url: str, source_hash: str, created_at: int,
                   classification: dict, *, is_hidden: bool = False) -> str:
    """Upsert an official notice and return its database ID for digest deep links."""
    payload = build_notice_payload(
        item,
        source_key,
        attachment_url,
        source_hash,
        created_at,
        classification["category"],
        classification["notify"],
        audience=classification["audience"],
        important=classification["important"],
        scope=classification["scope"],
        is_hidden=is_hidden,
    )
    response = SESSION.post(
        f"{api_url}/rest/v1/notices",
        params={"on_conflict": "source_key", "select": "id"},
        headers={**supabase_headers(service_key), "Prefer": "resolution=merge-duplicates,return=representation"},
        json=payload,
        timeout=45,
    )
    response.raise_for_status()
    try:
        rows = response.json()
    except (ValueError, TypeError):
        rows = []
    notice_id = rows[0].get("id") if isinstance(rows, list) and rows and isinstance(rows[0], dict) else None
    if not notice_id:
        raise RuntimeError(f"Notice upsert did not return an ID for source {source_key[:16]}")
    return str(notice_id)


def dedupe_digest_items(items: list[dict]) -> list[dict]:
    """Keep one entry per source identity so alias listing pages cannot repeat lines."""
    unique: list[dict] = []
    seen: set[str] = set()
    for item in items or []:
        identity = str(item.get("source_key") or item.get("notice_id") or "").strip()
        if identity and identity in seen:
            continue
        if identity:
            seen.add(identity)
        unique.append(item)
    return unique


def build_notification_digest_payload(kind: str, bucket: dict, digest_key: str, *,
                                      require_notice_id: bool = True) -> dict:
    """Build a deduplicated inbox + push digest linked to a real published notice."""
    items = dedupe_digest_items(bucket.get("items") or [])
    if not items:
        raise ValueError("Notification digest cannot be empty")
    notice_id = next((str(item.get("notice_id") or "").strip() for item in items
                      if str(item.get("notice_id") or "").strip()), "")
    if require_notice_id and not notice_id:
        raise ValueError("Notification digest requires a published notice ID")
    if kind == "urgent":
        title = f"HNBGU: {len(items)} important update" + ("s" if len(items) != 1 else "")
        category = "exam" if any(item.get("category") == "EXAM" for item in items) else "announcement"
    else:
        title = f"HNBGU: {len(items)} new updates"
        category = "announcement"
    names = [str(item.get("title") or "") for item in items[:3] if item.get("title")]
    body = " • ".join(names)
    if len(items) == 1:
        line = str(items[0].get("excerpt") or "").strip()
        if line and names:
            title = names[0]
            body = line
        elif kind != "urgent":
            title = "HNBGU: 1 new update"
    if len(items) > 3:
        body += f" • and {len(items) - 3} more. Open CampusOne for details."
    return {
        "section_key": "global",
        "audience_target": bucket["audience"],
        "title": title[:120],
        "body": body[:1200],
        "category": category,
        "target_type": "NOTICE",
        "target_id": notice_id,
        "persist_inbox": True,
        "dedupe_key": digest_key,
    }




def hide_legacy_auto_notices(api_url: str, service_key: str) -> int:
    """Hide old localized notices and undated examination menu imports.

    Uses the trusted service-role REST path so the notices audience guard sees the
    same server identity as the production monitor. Rows are hidden, never deleted.
    """
    table_url = f"{api_url}/rest/v1/notices"
    headers = supabase_headers(service_key)
    matching_ids: list[str] = []
    offset = 0
    page_size = 500

    while True:
        response = SESSION.get(
            table_url,
            headers=headers,
            params={
                "select": "id,title,source_page_url,source_url,attachment_url,attachment_type,source_last_updated,notify_students",
                "source_origin": "eq.HNBGU_AUTO",
                "is_hidden": "eq.false",
                "order": "id.asc",
                "limit": page_size,
                "offset": offset,
            },
            timeout=30,
        )
        response.raise_for_status()
        rows = response.json()
        if not isinstance(rows, list):
            raise RuntimeError("Supabase notices query returned an unexpected payload")
        for row in rows:
            if not isinstance(row, dict):
                continue
            if (
                (
                    row.get("attachment_type") == "LINK"
                    and row.get("source_page_url") == "https://hnbgu.ac.in/examination"
                    and row.get("source_last_updated") == ""
                    and row.get("notify_students") is False
                    and row.get("source_url") == row.get("attachment_url")
                    and is_section_landing_page(row.get("source_url") or "")
                )
                or contains_devanagari(str(row.get("title") or ""))
                or is_hindi_locale_url(str(row.get("source_page_url") or ""))
                or is_hindi_locale_url(str(row.get("source_url") or ""))
                or is_hindi_locale_url(str(row.get("attachment_url") or ""))
            ):
                row_id = str(row.get("id") or "").strip()
                if row_id:
                    matching_ids.append(row_id)
        if len(rows) < page_size:
            break
        offset += len(rows)

    hidden = 0
    for start in range(0, len(matching_ids), 50):
        batch = matching_ids[start:start + 50]
        response = SESSION.patch(
            table_url,
            params={
                "source_origin": "eq.HNBGU_AUTO",
                "is_hidden": "eq.false",
                "id": f"in.({','.join(batch)})",
            },
            headers={**headers, "Prefer": "return=minimal"},
            json={
                "is_hidden": True,
                "notify_students": False,
                "updated_at": monitor_now_ms(),
            },
            timeout=30,
        )
        response.raise_for_status()
        hidden += len(batch)

    return hidden


def demote_stale_auto_notice_priorities(
    api_url: str,
    service_key: str,
    *,
    now: datetime | None = None,
    window_days: int = IMPORTANT_WINDOW_DAYS,
) -> int:
    """Demote stale or undated unpinned HNBGU_AUTO HIGH/URGENT notices back to NORMAL.

    Keeps manual moderator/admin notices, pinned items and created_at history intact
    so genuinely latest official notices stay higher-priority than aged-out scans.
    """
    table_url = f"{api_url}/rest/v1/notices"
    headers = supabase_headers(service_key)
    current = now or datetime.now(timezone.utc)
    stale_ids: list[str] = []
    offset = 0
    page_size = 500

    while True:
        response = SESSION.get(
            table_url,
            headers=headers,
            params={
                "select": "id,source_last_updated,source_url,attachment_url,created_at,priority",
                "source_origin": "eq.HNBGU_AUTO",
                "is_pinned": "eq.false",
                "priority": "in.(HIGH,URGENT)",
                "order": "id.asc",
                "limit": page_size,
                "offset": offset,
            },
            timeout=30,
        )
        response.raise_for_status()
        rows = response.json()
        if not isinstance(rows, list):
            raise RuntimeError("Supabase notices priority query returned an unexpected payload")
        for row in rows:
            if not isinstance(row, dict):
                continue
            source_date = str(row.get("source_last_updated") or "")
            source_url = str(row.get("source_url") or row.get("attachment_url") or "")
            if not is_important_for_recency(
                source_date, source_url=source_url, now=current, window_days=window_days
            ):
                row_id = str(row.get("id") or "").strip()
                if row_id:
                    stale_ids.append(row_id)
        if len(rows) < page_size:
            break
        offset += len(rows)

    demoted = 0
    updated_at = int(current.timestamp() * 1000)
    for start in range(0, len(stale_ids), 50):
        batch = stale_ids[start:start + 50]
        response = SESSION.patch(
            table_url,
            params={
                "source_origin": "eq.HNBGU_AUTO",
                "is_pinned": "eq.false",
                "priority": "in.(HIGH,URGENT)",
                "id": f"in.({','.join(batch)})",
            },
            headers={**headers, "Prefer": "return=minimal"},
            json={
                "priority": "NORMAL",
                "notify_students": False,
                "updated_at": updated_at,
            },
            timeout=30,
        )
        response.raise_for_status()
        demoted += len(batch)

    return demoted


def hide_existing_notice(api_url: str, service_key: str, source_key: str) -> None:
    """Hide a previously published notice after it is routed or held for private review."""
    if not source_key:
        return
    response = SESSION.patch(
        f"{api_url}/rest/v1/notices",
        params={"source_key": f"eq.{source_key}"},
        headers={**supabase_headers(service_key), "Prefer": "return=minimal"},
        json={
            "is_hidden": True,
            "notify_students": False,
            "updated_at": int(datetime.now(timezone.utc).timestamp() * 1000),
        },
        timeout=30,
    )
    response.raise_for_status()

def existing_academic_scans(api_url: str, service_key: str) -> dict[str, dict] | None:
    """Return all scanned PDF identities; None means the migration is not installed."""
    rows = read_source_key_pages(
        SESSION, api_url, supabase_headers(service_key), "academic_document_scans",
        {"select": "source_key,source_hash,source_version,status,scanned_at"}, optional=True,
    )
    if rows is None:
        print("INFO academic document pipeline is waiting for its Supabase migration")
        return None
    return {
        row["source_key"]: {
            "source_hash": row.get("source_hash", ""),
            "source_version": row.get("source_version", ""),
            "status": row.get("status", ""),
            "scanned_at": int(row.get("scanned_at", 0) or 0),
        }
        for row in rows if row.get("source_key")
    }


def publish_academic_events(
    api_url: str, service_key: str, source_document_key: str, events: list[dict]
) -> int:
    """Atomically replace every event extracted from one official source PDF."""
    response = SESSION.post(
        f"{api_url}/rest/v1/rpc/campusone_replace_academic_document_events",
        headers=supabase_headers(service_key),
        json=sanitize_postgres_value({"p_source_document_key": source_document_key, "p_events": events}),
        timeout=60,
    )
    response.raise_for_status()
    return int(response.json() or 0)



def publish_structured_academic_content(api_url: str, service_key: str, source_document_key: str, content: dict, *, replace_records: bool = True) -> dict:
    """Publish validated assignments/exams/syllabus topics idempotently and queue uncertain rows."""
    assignments = content.get("assignments", [])
    exams = content.get("exams", [])
    topics = content.get("syllabus_topics", [])
    published = {"assignments": 0, "exams": 0, "syllabus_topics": 0, "review": 0}
    if replace_records:
        response = SESSION.post(
            f"{api_url}/rest/v1/rpc/campusone_publish_academic_content",
            headers=supabase_headers(service_key),
            json=sanitize_postgres_value({
                "p_source_document_key": source_document_key,
                "p_assignments": assignments,
                "p_exams": exams,
                "p_syllabus_topics": topics,
            }),
            timeout=90,
        )
        response.raise_for_status()
        result = response.json() or {}
        published.update({key: int(result.get(key, 0) or 0) for key in ("assignments", "exams", "syllabus_topics")})
    review_rows = content.get("review", [])
    for offset in range(0, len(review_rows), 25):
        batch = review_rows[offset:offset + 25]
        if not batch:
            continue
        try:
            response = SESSION.post(
                f"{api_url}/rest/v1/academic_content_review_queue",
                params={"on_conflict": "id"},
                headers={**supabase_headers(service_key), "Prefer": "resolution=merge-duplicates,return=minimal"},
                json=sanitize_postgres_value(batch), timeout=45,
            )
            response.raise_for_status()
            published["review"] += len(batch)
        except Exception as exc:
            # Structured records have already committed atomically. Do not
            # report them as failed or also publish a duplicate notice merely
            # because the separate review-queue write failed.
            published["review_error"] = str(exc)[:500]
            print(f"WARNING academic review queue persistence failed: {exc}")
    return published


def record_academic_scan(api_url: str, service_key: str, source_key: str,
                         source_hash: str, source_url: str, event_count: int, status: str,
                         source_version: str = "") -> None:
    payload = {
        "source_key": source_key, "source_hash": source_hash, "source_url": source_url,
        "source_version": source_version, "event_count": event_count, "status": status,
        "scanned_at": int(datetime.now(timezone.utc).timestamp() * 1000),
    }
    response = SESSION.post(
        f"{api_url}/rest/v1/academic_document_scans",
        params={"on_conflict": "source_key"},
        headers={**supabase_headers(service_key), "Prefer": "resolution=merge-duplicates,return=minimal"},
        json=payload,
        timeout=30,
    )
    response.raise_for_status()



# Quota exhaustion can persist beyond one monitor cycle.
# Back off failed AI extraction for six hours; changed source versions still run immediately.
ACADEMIC_SCAN_FAILED_RETRY_MS = 6 * 60 * 60 * 1000


def is_academic_scan_reusable(
    scan_entry: dict | None,
    source_version: str,
    *,
    now_ms: int | None = None,
    failed_retry_ms: int = ACADEMIC_SCAN_FAILED_RETRY_MS,
) -> bool:
    """Reuse successful scans indefinitely; retry failed scans after one monitor interval."""
    if not scan_entry or not source_version:
        return False
    if scan_entry.get("source_version") != source_version:
        return False
    status = str(scan_entry.get("status", "")).upper()
    if status in {
        "PARSED", "NO_MATCH", "VALIDATED", "SKIPPED",
        "CALENDAR_PARSED", "CALENDAR_NO_MATCH",
        "STRUCTURED_ROUTED", "STRUCTURED_REVIEW",
    }:
        return True
    if status == "FAILED":
        scanned_at = int(scan_entry.get("scanned_at", 0) or 0)
        current = now_ms if now_ms is not None else int(
            datetime.now(timezone.utc).timestamp() * 1000
        )
        return scanned_at > 0 and 0 <= current - scanned_at < failed_retry_ms
    return False

def is_recent_source_item(value: str, now: datetime | None = None) -> bool:
    """Only notify for newly published/updated records with a verifiable recent date."""
    _, parsed_ms = parse_date_optional(value)
    if parsed_ms is None:
        return False
    current = now or datetime.now(timezone.utc)
    # Date-only listing values encode the printed civil date at UTC midnight.
    return datetime.fromtimestamp(parsed_ms / 1000, timezone.utc).date() == current.astimezone(CAMPUS_ZONE).date()


def is_important_for_recency(
    value: str,
    *,
    source_url: str = "",
    now: datetime | None = None,
    window_days: int = IMPORTANT_WINDOW_DAYS,
) -> bool:
    """Allow HIGH/IMPORTANT priority only for verifiably recent notices (default 7 days)."""
    _, parsed_ms = parse_date_optional(value)
    if parsed_ms is None:
        return False
    current = now or datetime.now(timezone.utc)
    age = current.timestamp() - (parsed_ms / 1000.0)
    if not (-86400 <= age <= window_days * 86400):
        return False
    return True


def resolve_notice_created_at(
    raw_date: str,
    *,
    source_url: str = "",
    previous_created_at: int = 0,
    now_ms: int | None = None,
) -> int:
    """Pick the most truthful created_at without bumping old/undated notices to now()."""
    _, parsed_ms = parse_date_optional(raw_date)
    if parsed_ms is not None:
        return parsed_ms
    if previous_created_at and int(previous_created_at) > 0:
        return int(previous_created_at)
    current_ms = now_ms if now_ms is not None else monitor_now_ms()
    fallback_month_ms = past_month_end_ms(source_url, now_ms=current_ms)
    if fallback_month_ms is not None:
        return fallback_month_ms
    return 0


def apply_recency_policy(
    classification: dict,
    source_last_updated: str,
    *,
    source_url: str = "",
    now: datetime | None = None,
) -> tuple[dict, bool, bool]:
    """Ensure older or undated scans never overwrite latest-notice priority or push alerts."""
    recent_for_push = is_recent_source_item(source_last_updated, now=now)
    recent_for_importance = is_important_for_recency(
        source_last_updated, source_url=source_url, now=now
    )
    result = dict(classification)
    was_important = bool(result.get("important"))
    result["notify"] = bool(result.get("notify") and recent_for_push)
    result["important"] = bool(was_important and recent_for_importance)
    result["priority"] = "HIGH" if result["important"] else "NORMAL"
    if was_important and not recent_for_importance:
        result["importance_reason"] = (
            f"Demoted to NORMAL: source date is older than {IMPORTANT_WINDOW_DAYS} days or unverified."
        )
    return result, recent_for_push, recent_for_importance


def enqueue_notification(api_url: str, service_key: str, notification_id: str, payload: dict) -> None:
    response = SESSION.post(
        f"{api_url}/rest/v1/hnbgu_notification_outbox",
        params={"on_conflict": "id"},
        headers={**supabase_headers(service_key), "Prefer": "resolution=ignore-duplicates,return=minimal"},
        json={"id": notification_id, "payload": payload, "status": "PENDING"},
        timeout=30,
    )
    response.raise_for_status()


def dispatch_pending_notifications(api_url: str, service_key: str) -> tuple[int, int]:
    from monitor_push_dispatch import dispatch
    # The queue owns retries. Do not transparently replay a claim or push POST.
    with requests.Session() as session:
        return dispatch(session, api_url, supabase_headers(service_key))


def run() -> int:
    api_url = os.environ.get("SUPABASE_URL", "").rstrip("/")
    service_key = os.environ.get("SUPABASE_SERVICE_ROLE_KEY", "")
    if not api_url or not service_key:
        raise RuntimeError("SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY GitHub secrets are required")
    if not api_url.startswith("https://"):
        raise RuntimeError("SUPABASE_URL must be an HTTPS Supabase project URL")

    dry_run = "--dry-run" in sys.argv[1:]
    # Dispatch independently of ingestion's freshness guard. Never send during diagnostics.
    if not dry_run:
        try:
            from owner_security_push import deliver
            sent, deferred = deliver(api_url, service_key)
            print(f"Owner security push accepted={sent}, deferred={deferred}")
        except Exception as exc:
            print(f"WARNING owner security dispatch unavailable ({type(exc).__name__})")
    if not dry_run and monitor_paused(SESSION, api_url, supabase_headers(service_key)):
        print("Monitor paused via monitor_controls; skipping ingestion and notification dispatch.")
        return 0
    if not dry_run and os.environ.get("CAMPUSONE_AUTOMATIC_MONITOR", "").lower() == "true":
        latest = latest_production_run(SESSION, api_url, supabase_headers(service_key))
        monitor_reason = os.environ.get("CAMPUSONE_MONITOR_REASON", "auto")
        if not should_start_automatic(latest, monitor_now_ms(), reason=monitor_reason):
            try:
                dispatch_pending_notifications(api_url, service_key)
            except Exception as exc:
                print(f"WARNING delivery worker unavailable ({type(exc).__name__})")
            print("Automatic monitor skipped: a recent or active production run already covers this cycle.")
            return 0
    run_id = start_monitor_run(api_url, service_key)
    if not run_id:
        raise RuntimeError("Monitor baseline telemetry unavailable; refusing untracked ingestion")
    monitor_event(api_url, service_key, run_id, "mode",
                  "Diagnostic mode: no notices, document storage, calendar rows or push notifications will be written."
                  if dry_run else "Production ingestion mode enabled.",
                  details={"dry_run": dry_run})
    try:
        result = _run_monitor(api_url, service_key, run_id, dry_run=dry_run)
        if not dry_run:
            try:
                from monitor_study_drafts import generate_pending
                with requests.Session() as session:
                    count = generate_pending(session, api_url, supabase_headers(service_key))
                    print(f"Study drafts prepared for review={count}")
            except Exception as exc:
                print(f"WARNING study worker unavailable ({type(exc).__name__})")
        return result
    except Exception as exc:
        monitor_event(api_url, service_key, run_id, "runner",
                      f"Run aborted: {type(exc).__name__}: {str(exc)[:700]}",
                      level="ERROR")
        monitor_update_run(api_url, service_key, run_id, {
            "status": "FAILED", "finished_at": monitor_now_ms(),
            "last_error": f"{type(exc).__name__}: {str(exc)[:1500]}",
            "summary": "Runner aborted before completion.",
        })
        raise


def _run_monitor(api_url: str, service_key: str, run_id: str | None,
                 dry_run: bool = False) -> int:
    known = existing_sources(api_url, service_key)
    scanned_documents = existing_academic_scans(api_url, service_key)
    academic_scans = academic_events = 0
    digest_buckets: dict[tuple[str, str, str], dict] = {}
    processed_versions: set[tuple[str, str, str]] = set()
    excerpt_budget = 8  # New/revised recent notices only. Historical loads stay local.
    processed, skipped, errors = 0, 0, 0
    trace_errors = 0
    archived_skipped = 0
    pages_ok, pages_failed, discovered = 0, 0, 0
    item_rows: list[dict] = []
    metrics = {
        "sources_total": 0, "pages_ok": 0, "pages_failed": 0,
        "records_discovered": 0, "notices_new": 0, "notices_updated": 0,
        "notices_unchanged": 0, "pdfs_downloaded": 0, "pdfs_failed": 0,
        "academic_scans": 0, "academic_events": 0,
        "notifications_queued": 0, "notifications_sent": 0,
        "notifications_failed": 0, "errors_count": 0,
    }
    monitor_event(api_url, service_key, run_id, "database",
                  f"Loaded {len(known)} existing official notice identities for deduplication.",
                  details={"known_notice_count": len(known), "dry_run": dry_run})
    if not dry_run:
        try:
            hidden_legacy = hide_legacy_auto_notices(api_url, service_key)
            if hidden_legacy:
                monitor_event(
                    api_url, service_key, run_id, "data_quality",
                    f"Hidden {hidden_legacy} legacy localized or navigation HNBGU notice records; rows were preserved and student notifications disabled.",
                    details={"legacy_auto_notices_hidden": hidden_legacy},
                )
        except Exception as exc:
            errors += 1
            metrics["errors_count"] = errors
            print(f"WARNING legacy notice cleanup will retry next production run: {exc}")
            monitor_event(
                api_url, service_key, run_id, "data_quality",
                f"Legacy notice cleanup failed and will retry next production run: {str(exc)[:500]}",
                level="ERROR",
            )
            monitor_update_run(api_url, service_key, run_id, {"errors_count": errors})
        try:
            demoted_stale = demote_stale_auto_notice_priorities(api_url, service_key)
            if demoted_stale:
                print(f"Demoted {demoted_stale} stale/undated HNBGU_AUTO HIGH/URGENT notices to NORMAL")
                monitor_event(
                    api_url, service_key, run_id, "data_quality",
                    f"Demoted {demoted_stale} stale or undated HNBGU official notices from HIGH/URGENT to NORMAL so newer notices keep higher priority.",
                    details={"stale_priorities_demoted": demoted_stale, "important_window_days": IMPORTANT_WINDOW_DAYS},
                )
        except Exception as exc:
            errors += 1
            metrics["errors_count"] = errors
            print(f"WARNING stale notice priority demotion will retry next production run: {exc}")
            monitor_event(
                api_url, service_key, run_id, "data_quality",
                f"Stale notice priority demotion failed and will retry next production run: {str(exc)[:500]}",
                level="ERROR",
            )
            monitor_update_run(api_url, service_key, run_id, {"errors_count": errors})

    # Fixed high-value listings remain guaranteed; new sections discovered in
    # the HNBGU sitemap/homepage are added without editing a static URL list.
    source_pages = list(SOURCES)
    try:
        source_pages.extend(discover_source_pages())
    except Exception as exc:
        errors += 1
        print(f"ERROR dynamic source discovery failed: {exc}")
        monitor_event(api_url, service_key, run_id, "discovery",
                      f"Dynamic sitemap/navigation discovery failed: {str(exc)[:500]}",
                      level="ERROR")
    source_pages = list(dict.fromkeys(source_pages))
    metrics["sources_total"] = len(source_pages)
    print(f"Monitoring {len(source_pages)} official HNBGU source pages")
    monitor_event(api_url, service_key, run_id, "discovery",
                  f"Discovered {len(source_pages)} fixed and dynamic HNBGU source pages.",
                  details={"sources": source_pages[:100]})
    monitor_update_run(api_url, service_key, run_id, {"sources_total": len(source_pages)})

    def fetch_listing_page(source_page: str) -> list[dict]:
        is_fixed_source = source_page in SOURCES
        return parse_source_page(source_page, allow_anchor_fallback=not is_fixed_source)

    # Listing pages are independent read-only requests. Fetch them concurrently
    # so monitor cycles do not spend most of their time waiting on slow pages.
    with ThreadPoolExecutor(max_workers=SOURCE_FETCH_WORKERS) as executor:
        page_futures = {page: executor.submit(fetch_listing_page, page) for page in source_pages}

    for source_page in source_pages:
        try:
            items = page_futures[source_page].result()
            pages_ok += 1
            discovered += len(items)
            metrics["pages_ok"] = pages_ok
            metrics["records_discovered"] = discovered
            print(f"{source_page}: discovered {len(items)} records")
            monitor_event(api_url, service_key, run_id, "fetch",
                          f"Fetched listing page: {len(items)} records found.",
                          details={"source_page": source_page, "records_found": len(items)})
            monitor_update_run(api_url, service_key, run_id, {
                "pages_ok": pages_ok, "records_discovered": discovered,
            })
        except Exception as exc:
            pages_failed += 1
            errors += 1
            metrics["pages_failed"] = pages_failed
            metrics["errors_count"] = errors
            print(f"ERROR reading {source_page} after retries: {exc}")
            monitor_event(api_url, service_key, run_id, "fetch",
                          f"Could not read source page: {str(exc)[:500]}",
                          level="ERROR", details={"source_page": source_page})
            continue

        for item in items:
            linked = str(item.get("source_link") or "").strip()
            source_key = source_item_key(item)
            item_record = {
                "run_id": run_id, "source_key": source_key, "title": item.get("title", ""),
                "source_page_url": item.get("source_page_url", ""),
                "source_url": item.get("source_link", ""),
                "published_at_text": item.get("source_last_updated", ""),
                "decision": "SKIPPED", "created_at": monitor_now_ms(),
            }
            version_key = (source_key, str(item.get("source_last_updated") or ""), linked)
            if version_key in processed_versions:
                skipped += 1
                item_rows.append({
                    **item_record,
                    "result_reason": "Duplicate alias listing page in this run; the same source version was already processed.",
                })
                continue
            processed_versions.add(version_key)
            try:
                if is_video_url(linked) or is_hindi_locale_url(linked) or is_hindi_locale_url(item.get("source_page_url", "")):
                    item_record["decision"] = "SKIPPED"
                    item_record["result_reason"] = "YouTube/video or Hindi-localized destination excluded from official notice ingestion."
                    item_rows.append(item_record)
                    skipped += 1
                    continue
                if contains_devanagari(item.get("title", "")):
                    item_record["decision"] = "SKIPPED"
                    item_record["result_reason"] = "Hindi-script source title excluded; canonical notices remain English for app-selected translation."
                    item_rows.append(item_record)
                    skipped += 1
                    continue
                if is_archived_source_item(item) and parse_date_optional(item["source_last_updated"])[1] is None:
                    item_record["decision"] = "SKIPPED"
                    item_rows.append(item_record)
                    skipped += 1
                    continue
                academic_candidate = is_calendar_event_candidate(item["title"], linked)
                exam_center_document = is_exam_center_document(item["title"], linked)
                item_fingerprint = source_version_fingerprint(
                    # Recheck prior generic-title PDFs once after the parser change;
                    # their academic context is only knowable after extracting the PDF.
                    item, parser_versioned=bool(linked)
                )
                previous = known.get(source_key, {})
                has_published_date = bool(item["source_last_updated"].strip())
                same_version = previous.get("last_updated") == item["source_last_updated"]
                needs_document_retry = should_retry_private_pdf_attachment(linked, previous)
                scan_entry = scanned_documents.get(source_key, {}) if scanned_documents is not None else {}
                same_academic_source_version = is_academic_scan_reusable(
                    scan_entry, item_fingerprint
                )
                cached_scan_status = (
                    str(scan_entry.get("status", "")).upper()
                    if same_academic_source_version else ""
                )
                cached_structured_routed = cached_scan_status == "STRUCTURED_ROUTED"
                cached_review_required = cached_scan_status in {"STRUCTURED_REVIEW", "FAILED"}
                # Reclassify legacy empty-audience rows once, unless this exact
                # source version has already been scanned or is in retry cooldown.
                needs_reclassification = (
                    bool(previous) and not previous.get("audience")
                    and not same_academic_source_version
                )
                # Cache every linked PDF, not only calendar documents. This stops
                # staff notices, reviewed documents and AI failures being downloaded
                # and reprocessed on every monitor cycle.
                needs_academic_scan = (
                    scanned_documents is not None
                    and bool(linked)
                    and not same_academic_source_version
                )
                needs_unknown_date_fingerprint = (
                    not has_published_date and not previous
                    and not same_academic_source_version
                )
                article: list[str] = []
                attachment_url = previous.get("attachment_url", "") if same_version and previous.get("attachment_type") == "PDF" else ""
                data = None
                pdf_fetch_failed = False
                if linked and (
                    (not same_version and not same_academic_source_version)
                    or needs_document_retry
                    or needs_unknown_date_fingerprint
                    or needs_reclassification
                    or needs_academic_scan
                ):
                    try:
                        data = download_pdf(linked, article=article)
                        if data:
                            metrics["pdfs_downloaded"] += 1
                            monitor_event(api_url, service_key, run_id, "pdf",
                                          f"Downloaded PDF ({len(data)} bytes): {item['title']}",
                                          details={"title": item["title"], "document_url": linked,
                                                   "bytes": len(data)})
                    except Exception as exc:
                        pdf_fetch_failed = True
                        errors += 1
                        metrics["pdfs_failed"] += 1
                        print(f"WARNING PDF fetch failed for {item['title']}: {exc}")
                        monitor_event(api_url, service_key, run_id, "pdf",
                                      f"PDF download failed for {item['title']}: {str(exc)[:400]}",
                                      level="WARNING", details={"document_url": linked})

                current_source_hash = (
                    hashlib.sha256(data).hexdigest()
                    if data else (
                        previous.get("source_hash", "")
                        if previous and previous.get("source_hash") else
                        scan_entry.get("source_hash", "")
                        if same_academic_source_version and scan_entry.get("source_hash") else
                        item_fingerprint
                    )
                )

                if (
                    same_academic_source_version and not previous and data is None
                    and cached_scan_status in {"STRUCTURED_ROUTED", "STRUCTURED_REVIEW", "FAILED"}
                ):
                    skipped += 1
                    item_rows.append({
                        **item_record, "source_key": source_key, "decision": "UNCHANGED",
                        "category": "ACADEMIC", "importance": "ROUTINE",
                        "notify_students": False, "audience": {},
                        "audience_scope": (
                            "Private review required"
                            if cached_scan_status in {"STRUCTURED_REVIEW", "FAILED"}
                            else "Already routed to dedicated academic section"
                        ),
                        "source_hash": scan_entry.get("source_hash", ""),
                        "ai_status": cached_scan_status,
                        "result_reason": (
                            "This source version remains in private review; retry is deferred until the next retry window."
                            if cached_scan_status in {"STRUCTURED_REVIEW", "FAILED"}
                            else "Structured academic content for this source version is already routed; duplicate notice publishing is suppressed."
                        ),
                    })
                    continue

                if has_published_date and same_version and not needs_document_retry and not needs_reclassification and not needs_academic_scan:
                    skipped += 1
                    metrics["notices_unchanged"] += 1
                    unchanged_classification = classify_content(item["title"])
                    item_rows.append({
                        **item_record, "source_key": source_key, "decision": "UNCHANGED",
                        "category": previous.get("category", unchanged_classification["category"]),
                        "importance": previous.get("priority", "NORMAL"),
                        "notify_students": False,
                        "audience": previous.get("audience") or unchanged_classification["audience"],
                        "audience_scope": unchanged_classification["scope"],
                        "routing_reason": "Existing published record is unchanged; stored audience retained.",
                        "importance_reason": "Classification was not rerun because source version is unchanged.",
                        "notify_reason": "No notification is generated because this source is unchanged.",
                        "source_hash": previous.get("source_hash", ""),
                        "result_reason": "Date/version unchanged; skipped to prevent duplicate writes.",
                    })
                    continue
                if not has_published_date and previous.get("source_hash") == current_source_hash and not needs_document_retry and not needs_reclassification and not needs_academic_scan:
                    skipped += 1
                    metrics["notices_unchanged"] += 1
                    unchanged_classification = classify_content(item["title"])
                    item_rows.append({
                        **item_record, "source_key": source_key, "decision": "UNCHANGED",
                        "category": previous.get("category", unchanged_classification["category"]),
                        "importance": previous.get("priority", "NORMAL"),
                        "notify_students": False,
                        "audience": previous.get("audience") or unchanged_classification["audience"],
                        "audience_scope": unchanged_classification["scope"],
                        "routing_reason": "Content hash is unchanged; stored audience retained.",
                        "importance_reason": "Classification was not rerun because source hash is unchanged.",
                        "notify_reason": "No notification is generated because this source is unchanged.",
                        "source_hash": previous.get("source_hash", ""),
                        "result_reason": "Content fingerprint unchanged; skipped to prevent duplicates.",
                    })
                    continue

                content_hash = ""
                if data:
                    if dry_run:
                        content_hash = hashlib.sha256(data).hexdigest()
                    else:
                        try:
                            attachment_url, content_hash = upload_pdf(api_url, service_key, data)
                        except Exception as exc:
                            errors += 1
                            metrics["pdfs_failed"] += 1
                            print(f"WARNING PDF upload failed for {item['title']}; record retained without attachment: {exc}")
                            monitor_event(api_url, service_key, run_id, "storage",
                                          f"Private PDF upload failed: {str(exc)[:400]}",
                                          level="ERROR", details={"title": item["title"], "document_url": linked})
                source_hash = content_hash or current_source_hash
                holiday_pdf = "holiday" in (item["title"] + " " + (item.get("source_link") or "")).casefold()
                pdf_evidence = extract_pdf_text(data, keep_lines=True) if data and holiday_pdf else (
                    extract_pdf_text(data) if data else ""
                )
                pdf_text = " ".join(pdf_evidence.split())
                # Listing titles are often generic (e.g. "Notice"). Inspect the
                # extracted source text too so dated academic notices enter the
                # same validated calendar pipeline.
                calendar_candidate = academic_candidate or is_academic_event_text_candidate(
                    item.get("title", ""), pdf_text
                )
                structured_content: dict = {"assignments": [], "exams": [], "syllabus_topics": [], "review": []}
                structured_trace: dict = {"status": "NOT_INVOKED", "reason": "Document did not match an academic structured-content candidate."}
                structured_result = {"assignments": 0, "exams": 0, "syllabus_topics": 0, "review": 0}
                # Date sheets/calendar tables and exam-centre lists have deterministic
                # handling; do not spend model quota extracting the same facts twice.
                structured_candidate = bool(
                    data
                    and not calendar_candidate
                    and not exam_center_document
                    and is_student_academic_document_candidate(item.get("title", ""), pdf_text)
                )
                if structured_candidate:
                    try:
                        structured_content = extract_academic_content(
                            pdf_bytes=data, document_title=item["title"],
                            source_document_key=source_key,
                            source_url=item["source_link"] or item["source_page_url"],
                            source_hash=source_hash, trace=structured_trace,
                        )
                        if structured_trace.get("status") == "FAILED":
                            raise RuntimeError(
                                structured_trace.get("reason") or "All academic AI providers failed."
                            )
                        has_validated_records = any(structured_content.get(k) for k in ("assignments", "exams", "syllabus_topics"))
                        has_review_items = bool(structured_content.get("review"))
                        if not dry_run and structured_trace.get("status") == "VALIDATED" and (has_validated_records or has_review_items):
                            # Any ambiguous row makes this document revision non-atomic:
                            # keep the previously published version intact and queue proposals.
                            structured_result = publish_structured_academic_content(
                                api_url, service_key, source_key, structured_content,
                                replace_records=not has_review_items,
                            )
                            if not has_review_items and structured_content.get("syllabus_topics"):
                                try:
                                    from monitor_study_drafts import enqueue
                                    enqueue(SESSION, api_url, supabase_headers(service_key), structured_content["syllabus_topics"])
                                except Exception as exc:
                                    structured_result["review_error"] = "Study draft enqueue failed"
                                    print(f"WARNING study enqueue failed ({type(exc).__name__})")
                        elif dry_run:
                            structured_result = {k: len(structured_content.get(k, [])) for k in structured_result}
                        monitor_event(api_url, service_key, run_id, "academic-routing",
                                      "Academic document classified and validated.",
                                      details={"title": item["title"], "ai_status": structured_trace.get("status"),
                                               "provider": structured_trace.get("provider", ""),
                                               "model": structured_trace.get("model", ""),
                                               "proposed": {k: len(structured_content.get(k, [])) for k in structured_content},
                                               "published": structured_result})
                        if structured_trace.get("status") == "VALIDATED" and not structured_result.get("review_error") and scanned_documents is not None:
                            structured_count = sum(len(structured_content.get(k, [])) for k in ("assignments", "exams", "syllabus_topics"))
                            review_count = len(structured_content.get("review", []))
                            if not dry_run:
                                record_academic_scan(
                                    api_url, service_key, source_key, source_hash,
                                    item["source_link"] or item["source_page_url"],
                                    structured_count + review_count,
                                    (
                                        "STRUCTURED_REVIEW" if review_count else
                                        "STRUCTURED_ROUTED" if structured_count else "NO_MATCH"
                                    ),
                                    source_version=item_fingerprint,
                                )
                            scanned_documents[source_key] = {
                                "source_hash": source_hash,
                                "source_version": item_fingerprint,
                                "status": (
                                    "STRUCTURED_REVIEW" if review_count else
                                    "STRUCTURED_ROUTED" if structured_count else "NO_MATCH"
                                ),
                                "scanned_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                            }
                    except Exception as route_exc:
                        failure_reason = str(route_exc)[:700]
                        structured_trace.update({"status": "FAILED", "reason": failure_reason})
                        structured_content = {
                            "assignments": [], "exams": [], "syllabus_topics": [],
                            "review": [build_structured_failure_review(
                                source_key=source_key,
                                source_url=item["source_link"] or item["source_page_url"],
                                source_hash=source_hash,
                                title=item["title"],
                                reason=failure_reason,
                                pdf_text=pdf_text,
                            )],
                        }
                        if dry_run:
                            structured_result = {
                                "assignments": 0, "exams": 0, "syllabus_topics": 0,
                                "review": 1,
                            }
                        else:
                            structured_result = publish_structured_academic_content(
                                api_url, service_key, source_key, structured_content,
                                replace_records=False,
                            )
                            if structured_result.get("review_error"):
                                errors += 1
                            elif scanned_documents is not None:
                                try:
                                    record_academic_scan(
                                        api_url, service_key, source_key, source_hash,
                                        item["source_link"] or item["source_page_url"],
                                        0, "FAILED", source_version=item_fingerprint,
                                    )
                                except Exception as scan_exc:
                                    errors += 1
                                    print(f"WARNING failed to persist structured retry cooldown: {scan_exc}")
                        if dry_run:
                            scanned_documents[source_key] = {
                                "source_hash": source_hash,
                                "source_version": item_fingerprint,
                                "status": "FAILED",
                                "scanned_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                            }
                        elif scanned_documents is not None and not structured_result.get("review_error"):
                            scanned_documents[source_key] = {
                                "source_hash": source_hash,
                                "source_version": item_fingerprint,
                                "status": "FAILED",
                                "scanned_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                            }
                        print(
                            f"WARNING structured academic routing failed for {item['title']}; "
                            "document held for private review: " + failure_reason
                        )
                        monitor_event(api_url, service_key, run_id, "academic-routing",
                                      f"Structured routing unavailable; document held for private review: {failure_reason[:350]}",
                                      level="WARNING",
                                      details={"title": item["title"], "review_records": 1,
                                               "review_persisted": not dry_run and not bool(structured_result.get("review_error")),
                                               "dry_run": dry_run})
                if (
                    linked and scanned_documents is not None
                    and not same_academic_source_version and not pdf_fetch_failed
                    and (
                        not data
                        or (not calendar_candidate and not structured_candidate)
                    )
                ):
                    scan_status = "NO_MATCH"
                    if not dry_run:
                        try:
                            record_academic_scan(
                                api_url, service_key, source_key, source_hash,
                                item["source_link"] or item["source_page_url"],
                                0, scan_status, source_version=item_fingerprint,
                            )
                        except Exception as scan_exc:
                            errors += 1
                            print(f"WARNING failed to persist non-academic scan cache: {scan_exc}")
                    scanned_documents[source_key] = {
                        "source_hash": source_hash,
                        "source_version": item_fingerprint,
                        "status": scan_status,
                        "scanned_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                    }
                classification = classify_content(
                    item["title"],
                    pdf_text + " " + item["source_page_url"] + " " + item["source_link"],
                )
                classification = apply_official_reference_routing(
                    classification, item["title"], item["source_link"] or item["source_page_url"]
                )
                # Historical backfills and records without a verifiable publish date
                # remain NORMAL priority and silent so new/latest notices lead the feed.
                publish_classification, recent_for_push, recent_for_importance = apply_recency_policy(
                    classification,
                    item["source_last_updated"],
                    source_url=item["source_link"] or item["source_page_url"],
                )
                created_at = resolve_notice_created_at(
                    item["source_last_updated"],
                    source_url=item["source_link"] or item["source_page_url"],
                    previous_created_at=int(previous.get("created_at") or 0),
                )
                structured_published_count = sum(structured_result.get(k, 0) for k in ("assignments", "exams", "syllabus_topics"))
                structured_proposed_count = sum(len(structured_content.get(k, [])) for k in ("assignments", "exams", "syllabus_topics"))
                structured_review_count = len(structured_content.get("review", []))
                route_only_document = cached_structured_routed or should_suppress_notice_feed(
                    structured_candidate=structured_candidate,
                    ai_status=structured_trace.get("status", ""),
                    review_error=bool(structured_result.get("review_error")),
                    proposed_count=structured_proposed_count,
                    review_count=structured_review_count,
                    published_count=structured_published_count,
                    dry_run=dry_run,
                    title=item.get("title", ""),
                )
                _, published_ms = parse_date_optional(item["source_last_updated"])
                date_review = published_ms is None or (
                    datetime.fromtimestamp(published_ms / 1000, timezone.utc).date() > datetime.now(CAMPUS_ZONE).date()
                )
                hold_for_review = (
                    date_review
                    or cached_review_required
                    or should_hold_document_for_review(
                        structured_candidate=structured_candidate,
                        ai_status=structured_trace.get("status", ""),
                    )
                    or bool(classification.get("audience_review_required"))
                )
                if (date_review or classification.get("audience_review_required")) and structured_result.get("review", 0) == 0:
                    scope_review = build_structured_failure_review(
                        source_key=source_key,
                        source_url=item["source_link"] or item["source_page_url"],
                        source_hash=source_hash,
                        title=item["title"],
                        reason="Publication date is missing, invalid or in the future." if date_review else classification.get(
                            "audience_review_reason",
                            "The document requires private manual audience review.",
                        ),
                        pdf_text=pdf_text,
                    )
                    structured_result["review"] = 1 if dry_run else 0
                    if not dry_run:
                        persisted = publish_structured_academic_content(
                            api_url, service_key, source_key,
                            {"assignments": [], "exams": [], "syllabus_topics": [], "review": [scope_review]},
                            replace_records=False,
                        )
                        structured_result["review"] = persisted.get("review", 0)
                        if persisted.get("review_error"):
                            errors += 1
                # Missing source metadata alone must not withdraw a previously verified notice.
                if previous and (route_only_document or (hold_for_review and (
                    not date_review or classification.get("audience_review_required") or cached_review_required
                ))):
                    if dry_run:
                        monitor_event(
                            api_url, service_key, run_id, "notice-routing",
                            "Diagnostic: would hide the previously published notice because this source is held for review or routed to a dedicated academic section.",
                            details={"source_key": source_key, "dry_run": True},
                        )
                    else:
                        try:
                            hide_existing_notice(api_url, service_key, source_key)
                        except Exception as hide_exc:
                            errors += 1
                            print(f"WARNING could not hide previous student notice for {item['title']}: {hide_exc}")
                            monitor_event(
                                api_url, service_key, run_id, "notice-routing",
                                f"Could not hide previous student notice: {str(hide_exc)[:350]}",
                                level="ERROR", details={"source_key": source_key},
                            )
                notice_id = ""
                excerpt = NoticeExcerpt("", "NOT_PUBLISHED")
                if hold_for_review:
                    monitor_event(api_url, service_key, run_id, "notice-routing",
                                  "Student-facing notice suppressed; academic document requires private manual review.",
                                  level="WARNING",
                                  details={"source_key": source_key, "review_records": structured_result.get("review", 0),
                                           "reason": (
                                               classification.get("audience_review_reason", "")
                                               or structured_trace.get("reason", "")
                                               or "This source version is already queued for private review; retry is deferred."
                                           )[:400]})
                elif not route_only_document:
                    eligible = not dry_run and recent_for_push and excerpt_budget > 0 and (
                        not previous or not same_version or previous.get("source_hash") != source_hash
                    )
                    excerpt = describe_notice(item, pdf_evidence, "\n\n".join(article), allow_ai=eligible)
                    if excerpt.method in {"AI_EXTRACT", "EXCERPT_FALLBACK"} or excerpt.provider:
                        excerpt_budget -= 1
                    item = {**item, "_notice_excerpt": excerpt}
                    if not dry_run:
                        notice_id = publish_notice(
                            api_url, service_key, item, source_key, attachment_url,
                            source_hash, created_at, publish_classification,
                            is_hidden=bool(previous.get("is_hidden", False)) if same_version else False,
                        )
                    else:
                        monitor_event(api_url, service_key, run_id, "notice",
                                      f"Diagnostic: would publish/update {item['title']}.",
                                      details={"source_key": source_key, "category": classification["category"],
                                               "audience": classification["audience"], "scope": classification["scope"]})
                else:
                    monitor_event(api_url, service_key, run_id, "notice-routing",
                                  "Notice feed suppressed because validated structured academic content was routed to its dedicated section.",
                                  details={"source_key": source_key, "proposed_records": structured_proposed_count,
                                           "published_records": structured_published_count,
                                           "destination_counts": structured_result})
                if recent_for_push and not route_only_document and not hold_for_review and not previous:
                    bucket_kind = "urgent" if classification["notify"] else "digest"
                    audience_json = __import__("json").dumps(
                        classification["audience"], sort_keys=True, separators=(",", ":")
                    )
                    bucket = digest_buckets.setdefault(
                        (bucket_kind, audience_json, source_key),
                        {"audience": classification["audience"], "items": []},
                    )
                    bucket["items"].append({
                        "source_key": source_key,
                        "notice_id": notice_id,
                        "excerpt": excerpt.text,
                        "title": item["title"],
                        "category": classification["category"],
                        "source_url": item["source_link"] or item["source_page_url"],
                    })
                ai_trace: dict = {"status": "NOT_INVOKED", "reason": "No academic PDF extraction was needed for this item."}
                extracted_events: list[dict] = []
                calendar_extraction_failed = False
                if data and calendar_candidate and scanned_documents is None:
                    ai_trace = {
                        "status": "SKIPPED_SCAN_INDEX_UNAVAILABLE",
                        "reason": "Supabase academic_document_scans could not be read; automatic event extraction was skipped to avoid duplicate writes.",
                    }
                if scanned_documents is not None and data and calendar_candidate:
                    try:
                        official_source_url = item["source_link"] or item["source_page_url"]
                        extracted_events = extract_academic_events(
                            pdf_bytes=data,
                            document_title=item["title"],
                            source_document_key=source_key,
                            source_url=official_source_url,
                            source_page_url=item["source_page_url"],
                            page_text=pdf_evidence if holiday_pdf else "",
                        )
                        if extracted_events:
                            ai_trace = {
                                "status": "NOT_NEEDED_DETERMINISTIC_FOUND",
                                "reason": "The deterministic PDF/table parser already extracted validated academic events.",
                            }
                        elif is_deterministic_calendar_document(item["title"], official_source_url):
                            ai_trace = {
                                "status": "NOT_INVOKED_DETERMINISTIC_ONLY",
                                "reason": "Date-sheet/timetable/holiday tables are source-parsed only; AI fallback is disabled to avoid guessed dates and quota use.",
                            }
                        else:
                            ai_trace = {"status": "NOT_INVOKED", "reason": "Deterministic parser found no calendar event; checking AI fallback."}
                            try:
                                extracted_events = extract_events_with_ai(
                                    pdf_bytes=data,
                                    document_title=item["title"],
                                    source_document_key=source_key,
                                    source_url=official_source_url,
                                    source_page_url=item["source_page_url"],
                                    source_hash=source_hash,
                                    trace=ai_trace,
                                )
                            except Exception as ai_exc:
                                ai_trace.update({"status": "FAILED", "reason": str(ai_exc)[:700]})
                                print(f"WARNING AI calendar fallback failed for {item['title']}: {ai_exc}")
                        if ai_trace.get("provider") and ai_trace.get("model"):
                            pair = {"provider": ai_trace["provider"], "model": ai_trace["model"]}
                            used = metrics.setdefault("_ai_models_used", [])
                            if pair not in used:
                                used.append(pair)
                                # Persist actual successful AI usage immediately; a later
                                # cancellation must not erase the model/provider evidence.
                                monitor_update_run(api_url, service_key, run_id, {"ai_models_used": used})
                        if not dry_run:
                            inserted = publish_academic_events(
                                api_url, service_key, source_key, extracted_events
                            )
                            scan_status = (
                                "FAILED" if ai_trace.get("status") == "FAILED" or (calendar_candidate and not extracted_events)
                                else ("CALENDAR_PARSED" if inserted else "CALENDAR_NO_MATCH")
                            )
                            record_academic_scan(
                                api_url, service_key, source_key, source_hash,
                                official_source_url, inserted, scan_status,
                                source_version=item_fingerprint,
                            )
                            scanned_documents[source_key] = {
                                "source_hash": source_hash,
                                "source_version": item_fingerprint,
                                "status": scan_status,
                                "scanned_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                            }
                        else:
                            inserted = len(extracted_events)
                            # Diagnostics do not mutate the database, but the
                            # current process still remembers scans to avoid
                            # downloading the same source twice in duplicate feeds.
                            scanned_documents[source_key] = {
                                "source_hash": source_hash,
                                "source_version": item_fingerprint,
                            }
                        academic_scans += 1
                        academic_events += inserted
                        metrics["academic_scans"] = academic_scans
                        metrics["academic_events"] = academic_events
                        print(f"ACADEMIC_SCAN [{inserted} events] {item['title']}")
                        monitor_event(api_url, service_key, run_id, "calendar",
                                      f"Calendar extraction produced {len(extracted_events)} validated events.",
                                      details={"title": item["title"], "ai_status": ai_trace.get("status"),
                                               "provider": ai_trace.get("provider", ""),
                                               "model": ai_trace.get("model", "")})
                    except Exception as exc:
                        calendar_extraction_failed = True
                        ai_trace.update({"status": "FAILED", "reason": str(exc)[:700]})
                        print(f"WARNING academic table extraction failed for {item['title']}: {exc}")
                        if not dry_run:
                            try:
                                record_academic_scan(
                                    api_url, service_key, source_key, source_hash,
                                    item["source_link"] or item["source_page_url"],
                                    0, "FAILED", source_version=item_fingerprint,
                                )
                            except Exception as scan_exc:
                                errors += 1
                                print(f"WARNING failed to persist calendar retry cooldown: {scan_exc}")
                        scanned_documents[source_key] = {
                            "source_hash": source_hash,
                            "source_version": item_fingerprint,
                            "status": "FAILED",
                            "scanned_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                        }
                        monitor_event(api_url, service_key, run_id, "calendar",
                                      f"Calendar extraction failed; retry deferred: {str(exc)[:400]}",
                                      level="WARNING", details={"title": item["title"]})
                calendar_review_queued = 0
                calendar_review_reason = ""
                if calendar_candidate and (not extracted_events or calendar_extraction_failed):
                    if pdf_fetch_failed:
                        calendar_review_reason = "The official PDF could not be downloaded. Moderator verification from the source page is required."
                    elif not data:
                        calendar_review_reason = "No readable PDF copy was available for calendar extraction. Moderator must inspect the official source page."
                    else:
                        calendar_review_reason = str(
                            ai_trace.get("reason") or "No validated calendar events were returned by the parser or AI provider."
                        )
                    calendar_review = build_calendar_failure_review(
                        source_key=source_key,
                        source_url=item["source_link"] or item["source_page_url"],
                        source_hash=source_hash,
                        title=item["title"],
                        reason=calendar_review_reason,
                        pdf_text=pdf_text,
                        ai_trace=ai_trace,
                    )
                    if dry_run:
                        calendar_review_queued = 1
                    else:
                        persisted_review = publish_structured_academic_content(
                            api_url,
                            service_key,
                            source_key,
                            {
                                "assignments": [],
                                "exams": [],
                                "syllabus_topics": [],
                                "review": [calendar_review],
                            },
                            replace_records=False,
                        )
                        calendar_review_queued = int(persisted_review.get("review", 0) or 0)
                        if persisted_review.get("review_error"):
                            errors += 1
                            metrics["errors_count"] = errors
                            monitor_event(
                                api_url, service_key, run_id, "calendar-review",
                                "Calendar extraction failed and the human-review task could not be saved.",
                                level="ERROR",
                                details={"title": item["title"], "error": persisted_review["review_error"][:400]},
                            )
                    monitor_event(
                        api_url, service_key, run_id, "calendar-review",
                        "Calendar extraction needs a human check; the source has been queued privately for Moderator review."
                        if calendar_review_queued else
                        "Calendar extraction needs a human check; diagnostic mode would queue a Moderator review task.",
                        level="WARNING",
                        details={
                            "title": item["title"],
                            "review_kind": "ACADEMIC_CALENDAR",
                            "review_queued": bool(calendar_review_queued),
                            "ai_status": ai_trace.get("status", ""),
                            "provider": ai_trace.get("provider", ""),
                            "model": ai_trace.get("model", ""),
                        },
                    )

                decision = "UPDATED" if previous else "NEW"
                if not route_only_document and not hold_for_review:
                    if decision == "NEW":
                        metrics["notices_new"] += 1
                    else:
                        metrics["notices_updated"] += 1
                known[source_key] = {
                    "last_updated": item["source_last_updated"],
                    "attachment_url": attachment_url,
                    "source_hash": source_hash,
                    "audience": {} if hold_for_review else classification["audience"],
                    "category": classification["category"],
                    "priority": publish_classification["priority"],
                    "notify_students": False if hold_for_review else publish_classification["notify"],
                    "created_at": created_at,
                    "is_hidden": bool(previous.get("is_hidden", False)) if same_version else False,
                }
                # Structured extraction can use a different provider from calendar
                # extraction. Record both immediately, before the next long PDF starts.
                live_ai_models = metrics.setdefault("_ai_models_used", [])
                for trace in (structured_trace, ai_trace, {"provider": excerpt.provider, "model": excerpt.model}):
                    provider_name = str(trace.get("provider") or "").strip()
                    model_name = str(trace.get("model") or "").strip()
                    if provider_name and model_name:
                        pair = {"provider": provider_name, "model": model_name}
                        if pair not in live_ai_models:
                            live_ai_models.append(pair)
                            monitor_update_run(api_url, service_key, run_id, {"ai_models_used": live_ai_models})

                item_rows.append({
                    **item_record,
                    "source_key": source_key,
                    "document_url": linked,
                    "decision": decision,
                    "category": classification["category"],
                    "importance": "IMPORTANT" if publish_classification["important"] else "MODERATE",
                    "notify_students": bool(publish_classification["notify"]) and not hold_for_review,
                    "audience": {} if hold_for_review else classification["audience"],
                    "audience_scope": "Private review required" if hold_for_review else classification["scope"],
                    "routing_reason": (
                        classification.get("audience_review_reason", "")
                        if classification.get("audience_review_required") else
                        "Previously failed/uncertain source version remains in private review until its retry window expires."
                        if cached_review_required else
                        "AI academic extraction failed; held for private manual review with no student-facing routing."
                        if hold_for_review else classification.get("routing_reason", "")
                    ),
                    "importance_reason": publish_classification.get("importance_reason", ""),
                    "notify_reason": (
                        "Push suppressed: academic extraction failed and document is held for private review."
                        if hold_for_review else
                        classification.get("notify_reason", "") +
                        (" Eligible for the urgent notification route." if classification["notify"] else " Routine digest route only.")
                        if recent_for_push else
                        classification.get("notify_reason", "") +
                        " Notification suppressed because the source date is not within the verified 48-hour window."
                    ),
                    "source_hash": source_hash,
                    "pdf_bytes": len(data) if data else 0,
                    "pdf_text_preview": pdf_text[:1200],
                    "ai_status": (
                        structured_trace.get("status", "NOT_INVOKED")
                        if structured_candidate and structured_trace.get("status") != "NOT_INVOKED"
                        else ai_trace.get("status", "NOT_INVOKED")
                    ),
                    "ai_provider": structured_trace.get("provider", "") or ai_trace.get("provider", ""),
                    "ai_model": structured_trace.get("model", "") or ai_trace.get("model", ""),
                    "ai_response": (
                        str(structured_trace.get("response", "") or ai_trace.get("response", ""))[:6000]
                    ),
                    "ai_attempts": (
                        list(structured_trace.get("attempts", [])) + list(ai_trace.get("attempts", []))
                    )[:40],
                    "extracted_events": extracted_events,
                    "structured_ai_status": structured_trace.get("status", "NOT_INVOKED"),
                    "structured_ai_provider": structured_trace.get("provider", ""),
                    "structured_ai_model": structured_trace.get("model", ""),
                    "structured_ai_attempts": structured_trace.get("attempts", []),
                    "structured_ai_response": structured_trace.get("response", ""),
                    "structured_content_counts": {k: len(structured_content.get(k, [])) for k in structured_content},
                    "structured_publish_counts": structured_result,
                    "result_reason": (
                        "Diagnostic only: would hold this document for private review; no student-facing content was changed."
                        if dry_run and hold_for_review else
                        classification.get("audience_review_reason", "Audience requires private review.")
                        if classification.get("audience_review_required") else
                        "Previously failed/uncertain source version remains in private review until its retry window expires."
                        if cached_review_required else
                        "Academic extraction failed; document held for private manual review, with no student-facing notice or push."
                        if hold_for_review else
                        "Diagnostic only: would route structured academic content; no student-facing content was changed."
                        if dry_run and route_only_document else
                        "Diagnostic only: would publish notice; no content was changed."
                        if dry_run else
                        (
                            f"Structured content routed: {structured_result.get('assignments', 0)} assignments, "
                            f"{structured_result.get('exams', 0)} exams, "
                            f"{structured_result.get('syllabus_topics', 0)} syllabus topics; "
                            f"{structured_result.get('review', 0)} items held for review."
                        )
                        if route_only_document else
                        f"Notice published. Description: {excerpt.method}."
                    ),
                })
                processed += 1
                level = "IMPORTANT" if publish_classification["important"] else "MODERATE"
                print(
                    f"{'DRY_RUN' if dry_run else 'UPSERTED'} [{classification['category']}/{level}] "
                    f"[{classification['scope']}] {item['title']}"
                )
                monitor_event(api_url, service_key, run_id, "classify",
                              (
                                  f"{decision}: {item['title']} → PRIVATE REVIEW"
                                  if hold_for_review else
                                  f"{decision}: {item['title']} → {classification['category']} / {classification['scope']}"
                              ),
                              details={"source_key": source_key, "decision": decision,
                                       "importance": level,
                                       "description_method": excerpt.method,
                                       "description_provider": excerpt.provider,
                                       "description_model": excerpt.model,
                                       "notify": False if hold_for_review else publish_classification["notify"],
                                       "review_required": hold_for_review,
                                       "routing_reason": (
                                           "AI extraction failed; private manual review required."
                                           if hold_for_review else classification.get("routing_reason", "")
                                       )})
                time.sleep(0.2)
            except Exception as exc:
                processed_versions.discard(version_key)
                errors += 1
                metrics["errors_count"] = errors
                item_rows.append({
                    **item_record, "source_key": source_key, "decision": "ERROR",
                    "result_reason": "Item processing failed before a publish decision completed.",
                    "error": str(exc)[:1500],
                })
                print(f"ERROR processing {item.get('title', 'unknown')}: {exc}")
                monitor_event(api_url, service_key, run_id, "item",
                              f"Item processing failed: {item.get('title', 'unknown')}: {str(exc)[:450]}",
                              level="ERROR", details={"source_key": source_key, "source_url": item.get("source_link", "")})
            finally:
                # Persist batches during the run so an open terminal can inspect
                # documents before the complete source crawl finishes.
                if len(item_rows) >= 10:
                    lost_rows = save_monitor_items(api_url, service_key, item_rows)
                    if lost_rows:
                        trace_errors += lost_rows
                        monitor_event(
                            api_url, service_key, run_id, "telemetry",
                            f"Could not persist {lost_rows} monitor item trace rows; notice ingestion continues.",
                            level="WARNING", details={"failed_rows": lost_rows},
                        )
                    item_rows.clear()
                    monitor_update_run(
                        api_url, service_key, run_id,
                        build_live_progress_payload(
                            metrics,
                            pages_ok=pages_ok,
                            pages_failed=pages_failed,
                            records_discovered=discovered,
                            academic_scans=academic_scans,
                            academic_events=academic_events,
                            errors_count=errors,
                        ),
                    )

    # Keep each source in its own audience-scoped queue entry so a tap always
    # opens the exact notice and bucket membership cannot change the retry key.
    for (kind, audience_json, _), bucket in digest_buckets.items():
        items_for_audience = dedupe_digest_items(bucket["items"])
        if not items_for_audience:
            continue
        source_keys = sorted({item["source_key"] for item in items_for_audience})
        digest_key = hashlib.sha256(
            (kind + "|" + audience_json + "|" + "|".join(source_keys)).encode("utf-8")
        ).hexdigest()[:32]
        try:
            payload = build_notification_digest_payload(
                kind, {**bucket, "items": items_for_audience}, digest_key,
                require_notice_id=not dry_run,
            )
        except ValueError as exc:
            errors += 1
            metrics["errors_count"] = errors
            monitor_event(
                api_url, service_key, run_id, "notification",
                f"Digest not queued because its notice deep link is incomplete: {str(exc)[:300]}",
                level="ERROR",
                details={"kind": kind, "item_count": len(items_for_audience)},
            )
            continue
        if dry_run:
            metrics["notifications_queued"] += 1
            monitor_event(api_url, service_key, run_id, "notification",
                          f"Diagnostic: would queue {kind} digest for {len(items_for_audience)} items.",
                          details={"audience": bucket["audience"], "title": payload["title"], "item_count": len(items_for_audience)})
        else:
            try:
                enqueue_notification(api_url, service_key, f"hnbgu_{kind}_{digest_key}", payload)
                metrics["notifications_queued"] += 1
            except Exception as exc:
                errors += 1
                metrics["errors_count"] = errors
                print(f"ERROR queueing {kind} notification digest: {exc}")
                monitor_event(api_url, service_key, run_id, "notification",
                              f"Could not queue {kind} digest: {str(exc)[:400]}",
                              level="ERROR")

    if dry_run:
        metrics["notifications_sent"] = 0
        metrics["notifications_failed"] = 0
        monitor_event(api_url, service_key, run_id, "notification",
                      "Diagnostic mode: existing pending push queue was not dispatched.")
    else:
        try:
            push_sent, push_failed = dispatch_pending_notifications(api_url, service_key)
            metrics["notifications_sent"] = push_sent
            metrics["notifications_failed"] = push_failed
            print(f"Push delivery: queued_sent={push_sent}, pending_or_failed={push_failed}")
        except Exception as exc:
            errors += 1
            metrics["errors_count"] = errors
            print(f"ERROR dispatching notification outbox: {exc}")
            monitor_event(api_url, service_key, run_id, "notification",
                          f"Push dispatcher failed: {str(exc)[:450]}",
                          level="ERROR")

    metrics.update({
        "pages_ok": pages_ok, "pages_failed": pages_failed,
        "records_discovered": discovered, "notices_unchanged": metrics["notices_unchanged"],
        "academic_scans": academic_scans, "academic_events": academic_events,
        "errors_count": errors,
    })
    metrics["pages_failed"] = pages_failed
    metrics["pages_ok"] = pages_ok
    metrics["ai_models_used"] = metrics.pop("_ai_models_used", [])
    lost_rows = save_monitor_items(api_url, service_key, item_rows)
    if lost_rows:
        trace_errors += lost_rows
        monitor_event(
            api_url, service_key, run_id, "telemetry",
            f"Could not persist {lost_rows} monitor item trace rows; notice ingestion continues.",
            level="WARNING", details={"failed_rows": lost_rows},
        )
    status = "FAILED" if pages_ok == 0 else ("PARTIAL" if errors or pages_failed or trace_errors else "SUCCESS")
    summary = (
        f"{'DRY RUN · ' if dry_run else ''}{pages_ok} source pages read; {discovered} records found; "
        f"{metrics['notices_new']} new; {metrics['notices_updated']} updated; "
        f"{metrics['notices_unchanged']} unchanged; {archived_skipped} archived items skipped; "
        f"{metrics['academic_events']} calendar events."
    )
    error_parts = []
    if errors:
        error_parts.append(f"{errors} processing errors")
    if trace_errors:
        error_parts.append(f"{trace_errors} monitor trace rows not saved")
    monitor_update_run(api_url, service_key, run_id, {
        **metrics, "status": status, "finished_at": monitor_now_ms(),
        "summary": summary, "last_error": "; ".join(error_parts),
    })
    monitor_event(api_url, service_key, run_id, "runner", summary,
                  level="ERROR" if status == "FAILED" else ("WARNING" if status == "PARTIAL" else "INFO"),
                  details={"metrics": metrics, "item_traces": len(item_rows), "status": status})
    print(
        f"Finished: status={status}, pages_ok={pages_ok}, pages_failed={pages_failed}, "
        f"discovered={discovered}, new={metrics['notices_new']}, updated={metrics['notices_updated']}, "
        f"unchanged={metrics['notices_unchanged']}, academic_scans={academic_scans}, "
        f"academic_events={academic_events}, errors={errors}, trace_errors={trace_errors}, dry_run={dry_run}"
    )
    # A partial source outage is visible as a non-zero GitHub Actions result; the next run retries.
    return 1 if errors or pages_ok == 0 else 0


def validate_sources() -> int:
    """Fetch official listings without writing to Supabase and report PDF-link coverage."""
    discovered = 0
    linked = 0
    failures = 0
    source_pages = list(SOURCES)
    try:
        source_pages.extend(discover_source_pages())
    except Exception as exc:
        failures += 1
        print(f"ERROR validating dynamic discovery: {exc}")
    source_pages = list(dict.fromkeys(source_pages))
    print(f"Validating {len(source_pages)} fixed/discovered source pages concurrently (bounded CI smoke test)")
    # Match production's bounded parallel fetch strategy; sequential CI validation
    # can otherwise spend many minutes waiting on unrelated slow university pages.
    with ThreadPoolExecutor(max_workers=SOURCE_FETCH_WORKERS) as executor:
        page_futures = {
            source_page: executor.submit(
                parse_source_page,
                source_page,
                allow_anchor_fallback=source_page not in SOURCES,
            )
            for source_page in source_pages
        }
    for source_page in source_pages:
        try:
            items = page_futures[source_page].result()
            page_links = sum(1 for item in items if item["source_link"])
            discovered += len(items)
            linked += page_links
            print(f"VALID {source_page}: rows={len(items)}, document_links={page_links}")
        except Exception as exc:
            failures += 1
            print(f"ERROR validating {source_page}: {exc}")
    print(f"Source validation: discovered={discovered}, document_links={linked}, failed_pages={failures}")
    return 1 if failures or discovered == 0 or linked == 0 else 0


if __name__ == "__main__":
    if "--validate-sources" in sys.argv[1:]:
        sys.exit(validate_sources())
    sys.exit(run())
