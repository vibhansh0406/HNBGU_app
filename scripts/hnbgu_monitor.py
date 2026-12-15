#!/usr/bin/env python3
"""Polite, idempotent monitor for HNBGU public notice pages.

No AI-generated claims are published: source titles/dates are preserved, PDFs
are stored unchanged, and each item links back to its official source.
"""
from __future__ import annotations

import hashlib
import io
import os
import re
import sys
import time
from datetime import datetime, timezone
from urllib.parse import urljoin, urlparse, urlunparse

import requests
from requests.adapters import HTTPAdapter
from urllib3.util.retry import Retry
from bs4 import BeautifulSoup
from hnbgu_academic_documents import extract_academic_events
from hnbgu_ai_calendar import extract_events_with_ai

BASE_DOMAIN = "hnbgu.ac.in"
DISCOVERY_SEEDS = (
    "https://www.hnbgu.ac.in/sitemap.xml",
    "https://www.hnbgu.ac.in/index.php/sitemap",
    "https://www.hnbgu.ac.in/",
)
SOURCE_KEYWORDS = (
    "whatsnew", "notification", "circular", "appointment", "examination",
    "exam", "admission", "academic-calendar", "academic_calendar", "prospectus",
    "merit", "counselling", "download", "sports", "news", "event", "placement",
    "recruitment", "scholarship", "result", "holiday", "calendar", "date-sheet",
    "datesheet", "time-table", "timetable", "syllabus", "department", "faculty",
)
SOURCES = (
    "https://www.hnbgu.ac.in/allwhatsnew",
    "https://www.hnbgu.ac.in/main-examination",
    "https://www.hnbgu.ac.in/index.php/main-examination",
    "https://www.hnbgu.ac.in/index.php/professional-examination",
    "https://www.hnbgu.ac.in/index.php/academic-calendar",
    *(f"https://www.hnbgu.ac.in/notification-circulars?page={page}" for page in range(3)),
    *(f"https://www.hnbgu.ac.in/appointment?page={page}" for page in range(3)),
)
BUCKET = "hnbgu-official-documents"
MAX_PDF_BYTES = 24 * 1024 * 1024
MAX_ITEMS_PER_SOURCE = 40
USER_AGENT = "CampusOneAcademicMonitor/1.0 (+https://github.com/vibhansh0406/HNBGU_app)"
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


def allowed_url(url: str) -> bool:
    parsed = urlparse(url)
    host = (parsed.hostname or "").lower()
    return parsed.scheme == "https" and (
        host == BASE_DOMAIN or host.endswith("." + BASE_DOMAIN)
    )


def canonical_url(url: str) -> str:
    parsed = urlparse(url)
    host = (parsed.hostname or "").lower()
    if host == "www.hnbgu.ac.in":
        host = BASE_DOMAIN
    path = re.sub(r"/+", "/", parsed.path or "/")
    return urlunparse(("https", host, path, "", parsed.query, ""))


def fetch(url: str, timeout: int = 35) -> requests.Response:
    if not allowed_url(url):
        raise ValueError(f"Refusing non-HNBGU URL: {url}")
    response = SESSION.get(url, timeout=timeout, allow_redirects=True, stream=True)
    if not allowed_url(response.url):
        response.close()
        raise ValueError("HNBGU URL redirected outside the official university domain")
    response.raise_for_status()
    return response


def is_relevant_source(url: str, label: str = "") -> bool:
    candidate = (url + " " + label).lower().replace(" ", "-")
    return any(keyword in candidate for keyword in SOURCE_KEYWORDS)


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
        if seed in visited_sitemaps or depth > 2:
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
                elif is_relevant_source(candidate):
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
                if is_relevant_source(candidate, label):
                    discovered.append(candidate)
        except Exception as exc:
            discovery_failures += 1
            print(f"WARNING source discovery failed for {seed}: {exc}")
        finally:
            if response is not None:
                response.close()

    for seed in DISCOVERY_SEEDS:
        inspect_seed(seed)

    # Add pagination links from source pages discovered in the sitemap/navigation.
    pages = list(dict.fromkeys(discovered))
    for page_url in pages[:40]:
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
                if "page=" in parsed.query or is_relevant_source(candidate, label):
                    if candidate != canonical_url(response.url):
                        discovered.append(candidate)
        except Exception as exc:
            print(f"WARNING pagination discovery failed for {page_url}: {exc}")
        finally:
            if response is not None:
                response.close()

    if discovery_failures >= len(DISCOVERY_SEEDS) and not discovered:
        raise RuntimeError("All HNBGU sitemap/homepage discovery seeds failed")
    result = list(dict.fromkeys(discovered))[:80]
    print(f"Dynamic HNBGU discovery: {len(result)} additional source pages; seed_failures={discovery_failures}")
    return result


def parse_date(value: str) -> tuple[str, int]:
    value = " ".join(value.split())
    for fmt in ("%d/%m/%Y", "%d-%m-%Y", "%d.%m.%Y", "%d %B %Y", "%d %b %Y"):
        try:
            parsed = datetime.strptime(value, fmt).replace(tzinfo=timezone.utc)
            return value, int(parsed.timestamp() * 1000)
        except ValueError:
            pass
    return value, int(datetime.now(timezone.utc).timestamp() * 1000)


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
    if any(k in text for k in ("syllabus", "academic calendar", "internal", "semester", "course", "holiday")):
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


def extract_pdf_text(data: bytes, max_pages: int = 8) -> str:
    """Extract a bounded amount of PDF text for routing; the original PDF is unchanged."""
    if not data:
        return ""
    try:
        from pypdf import PdfReader
        reader = PdfReader(io.BytesIO(data), strict=False)
        chunks = []
        for page in reader.pages[:max_pages]:
            chunks.append(page.extract_text() or "")
        return re.sub(r"\s+", " ", " ".join(chunks))[:16000]
    except Exception as exc:
        print(f"WARNING PDF text extraction unavailable: {exc}")
        return ""


def classify_content(title: str, pdf_text: str = "") -> dict:
    """Classify content, its importance and academic audience using evidence in title/PDF."""
    title_text = " ".join((title or "").lower().split())
    evidence = " ".join((title_text, (pdf_text or "")[:12000].lower()))
    category, title_important = classify(title_text)
    context_category, _ = classify(evidence)
    if category == "GENERAL" and context_category != "GENERAL":
        category = context_category
    important_terms = (
        "revised date sheet", "revised datesheet", "date sheet", "datesheet",
        "admit card", "result declared", "result notification", "back paper",
        "exam form", "examination form", "last date", "deadline", "date extended",
        "extension of date", "merit list", "counselling schedule", "counseling schedule",
        "holiday list", "university closed",
    )
    important = title_important or any(term in evidence for term in important_terms)
    # Only genuinely time-sensitive exam/result/application changes send a push.
    notify_terms = (
        "date sheet", "datesheet", "admit card", "result", "back paper",
        "exam form", "examination form", "last date", "deadline",
        "date extended", "extension of date", "merit list", "counselling schedule",
        "counseling schedule",
    )
    notify = any(term in evidence for term in notify_terms)
    if category == "GENERAL" and "holiday" in evidence:
        category = "ACADEMIC"

    semester_evidence = title_text + " " + (pdf_text or "")[:6000].lower()
    semester_match = re.search(
        r"\b(?:semester|sem\.?)\s*(1|2|3|4|5|6|7|8|i{1,3}|iv|v|vi|vii|viii)\b",
        semester_evidence,
        flags=re.IGNORECASE,
    )
    semester_map = {"i": 1, "ii": 2, "iii": 3, "iv": 4, "v": 5, "vi": 6, "vii": 7, "viii": 8}
    semester = None
    if semester_match:
        raw = semester_match.group(1).lower()
        semester = int(raw) if raw.isdigit() else semester_map.get(raw)

    # Avoid routing postgraduate notices to undergraduate B.Sc. cohorts simply
    # because the subject name overlaps (for example, M.Sc. Botany).
    postgraduate = bool(re.search(
        r"\b(m\.?\s*sc\.?|m\.?\s*a\.?|m\.?\s*com\.?|m\.?\s*tech\.?|m\.?\s*pharm\.?|m\.?\s*lib\.?|mca|mba|ll\.?m\.?|ph\.?d\.?|master(?:'s)?|postgraduate|post-graduate|\bpg\b)",
        title_text,
        flags=re.IGNORECASE,
    ))
    matched_courses = [
        course_id for course_id, pattern in COURSE_PATTERNS.items()
        if re.search(pattern, title_text, flags=re.IGNORECASE)
    ]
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
    if postgraduate:
        # Postgraduate programmes are not part of the app's verified 33-course
        # UG catalogue. Never misroute them to a similarly named UG department.
        matched_courses = []
    elif explicit_non_bsc_degree and not explicit_bsc:
        matched_courses = [course_id for course_id in matched_courses if not course_id.startswith("bsc_")]

    # If the title is broad (for example, "Date sheet for programmes"), use the
    # opening PDF pages only when the title itself did not identify a course.
    if not matched_courses and pdf_text and not postgraduate and not explicit_non_bsc_degree:
        first_pages = (pdf_text or "")[:6000].lower()
        matched_courses = [
            course_id for course_id, pattern in COURSE_PATTERNS.items()
            if re.search(pattern, first_pages, flags=re.IGNORECASE)
        ]

    generic_bsc = not postgraduate and bool(re.search(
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
            "allSemesters": semester is None,
            "semesters": [] if semester is None else [semester],
            "allSections": True,
            "sections": [],
        }
        scope = ", ".join(matched_courses)
        if semester is not None:
            scope += f" · Semester {semester}"
    elif generic_bsc:
        audience = {
            "isEntireUniversity": False,
            "allCampuses": True,
            "campuses": [],
            "allCourses": False,
            "courseIds": list(BSC_COURSE_IDS),
            "allSemesters": semester is None,
            "semesters": [] if semester is None else [semester],
            "allSections": True,
            "sections": [],
        }
        scope = "All B.Sc. programmes" + (f" · Semester {semester}" if semester is not None else "")
    elif semester is not None and not postgraduate:
        audience = {
            "isEntireUniversity": False,
            "allCampuses": True,
            "campuses": [],
            "allCourses": True,
            "courseIds": [],
            "allSemesters": False,
            "semesters": [semester],
            "allSections": True,
            "sections": [],
        }
        scope = f"All courses · Semester {semester}"
    else:
        audience = {"isEntireUniversity": True}
        scope = "Entire HNBGU"
    # We cannot safely target a postgraduate programme until its course ID is
    # present in the verified CampusOne catalogue. Keep it visible for review,
    # but do not send an undergraduate-wide push or label it as confirmed important.
    if postgraduate and not matched_courses:
        important = False
        notify = False
        scope = "Audience review required · Entire HNBGU"
    priority = "HIGH" if important else "NORMAL"
    return {
        "category": category,
        "important": important,
        "notify": notify,
        "priority": priority,
        "audience": audience,
        "scope": scope,
    }


def find_pdf_link(row, page_url: str) -> str:
    """Return the best official linked document/page, not only URLs ending in .pdf."""
    ranked = []
    for anchor in row.find_all("a", href=True):
        href = anchor["href"].strip()
        if not href or href.startswith(("javascript:", "mailto:", "tel:", "#")):
            continue
        candidate = urljoin(page_url, href)
        # External result portals may be linked from official HNBGU pages.
        # Preserve HTTPS destinations, but never crawl or download them.
        parsed_candidate = urlparse(candidate)
        if parsed_candidate.scheme != "https" or not parsed_candidate.hostname:
            continue
        label = " ".join(anchor.get_text(" ", strip=True).lower().split())
        path = urlparse(candidate).path.lower()
        is_pdf = ".pdf" in path
        action_label = any(word in label for word in ("download", "view", "file", "click here", "read more", "details"))
        relevance = any(word in (label + " " + path) for word in (
            "notice", "result", "exam", "admission", "merit", "holiday", "calendar",
            "prospectus", "circular", "appointment", "sports", "scholarship", "placement"
        ))
        score = (100 if is_pdf else 0) + (25 if action_label else 0) + (15 if relevance else 0) + (5 if label else 0)
        ranked.append((score, candidate))
    return max(ranked, default=(0, ""))[1]


def pdf_from_landing_page(url: str) -> str:
    if not allowed_url(url):
        return ""
    if ".pdf" in urlparse(url).path.lower():
        return canonical_url(url)
    response = fetch(url)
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
    response = fetch(url)
    try:
        soup = BeautifulSoup(response.text, "html.parser")
        items = []
        rows = soup.select("table tr")
        for row in rows:
            cells = row.find_all(["td", "th"], recursive=False)
            if len(cells) < 2:
                continue
            title_index = 1 if len(cells) > 2 and cells[0].get_text(" ", strip=True).strip().isdigit() else 0
            title = " ".join(cells[title_index].get_text(" ", strip=True).split())
            if not title or title.lower() in {"title", "sr. no.", "sr.no."}:
                continue
            linked = find_pdf_link(row, response.url)
            updated = " ".join(cells[-1].get_text(" ", strip=True).split())
            items.append({
                "title": title[:500],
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
        for anchor in soup.select("main a[href], article a[href], .view-content a[href], ul a[href], table a[href]"):
            candidate = urljoin(response.url, anchor["href"].strip())
            parsed_candidate = urlparse(candidate)
            if parsed_candidate.scheme != "https" or not parsed_candidate.hostname:
                continue
            label = " ".join(anchor.get_text(" ", strip=True).split())
            parent = anchor.find_parent(["tr", "li", "article"])
            context = " ".join(parent.get_text(" ", strip=True).split()) if parent else label
            title = (context or label).strip()[:500]
            if not title or not is_relevant_source(candidate, label + " " + title):
                continue
            if candidate.rstrip("/") == canonical_url(response.url).rstrip("/"):
                continue
            items.append({
                "title": title,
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


def existing_sources(api_url: str, service_key: str) -> dict[str, dict[str, str]]:
    response = SESSION.get(
        f"{api_url}/rest/v1/notices",
        headers=supabase_headers(service_key),
        params={
            "source_origin": "eq.HNBGU_AUTO",
            "select": "source_key,source_last_updated,attachment_url,source_hash,audience",
        },
        timeout=30,
    )
    response.raise_for_status()
    return {
        row["source_key"]: {
            "last_updated": row.get("source_last_updated", ""),
            "attachment_url": row.get("attachment_url", ""),
            "source_hash": row.get("source_hash", ""),
            "audience": row.get("audience") or {},
        }
        for row in response.json() if row.get("source_key")
    }

def download_pdf(url: str) -> bytes | None:
    response = fetch(url, timeout=60)
    try:
        content_type = response.headers.get("Content-Type", "").lower()
        if "pdf" not in content_type and ".pdf" not in urlparse(url).path.lower():
            return None
        chunks, total = [], 0
        for chunk in response.iter_content(64 * 1024):
            if not chunk:
                continue
            total += len(chunk)
            if total > MAX_PDF_BYTES:
                print(f"SKIP oversized PDF ({total} bytes): {url}")
                return None
            chunks.append(chunk)
        data = b"".join(chunks)
        return data if data.startswith(b"%PDF") else None
    finally:
        response.close()


def upload_pdf(api_url: str, service_key: str, data: bytes) -> str:
    digest = hashlib.sha256(data).hexdigest()
    path = f"official/{digest}.pdf"
    response = SESSION.post(
        f"{api_url}/storage/v1/object/{BUCKET}/{path}",
        headers={
            "apikey": service_key,
            "Authorization": f"Bearer {service_key}",
            "Content-Type": "application/pdf",
            "x-upsert": "true",
        },
        data=data,
        timeout=120,
    )
    response.raise_for_status()
    return f"{api_url}/storage/v1/object/authenticated/{BUCKET}/{path}", digest


def build_notice_payload(item: dict, source_key: str, attachment_url: str,
                         source_hash: str, created_at: int,
                         category: str, notify: bool,
                         audience: dict | None = None,
                         important: bool | None = None,
                         scope: str = "Entire HNBGU") -> dict:
    is_important = notify if important is None else important
    body = (
        f"Classification: {'Important' if is_important else 'Moderate'}\n"
        f"Audience: {scope}\n"
        f"Last updated: {item['source_last_updated'] or 'Not specified'}\n"
        f"Official source: {item['source_link'] or item['source_page_url']}"
    )
    return {
        # Do not send an id: public.notices.id is UUID with a database default.
        "section_key": "global",
        "title": item["title"],
        "body": body,
        "category": category,
        # When no PDF copy is available, keep the newly discovered official
        # HTML/result page as a normal external link inside the app.
        "attachment_url": attachment_url or item.get("source_link", ""),
        "attachment_type": "PDF" if attachment_url else ("LINK" if item.get("source_link") else "NONE"),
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
    }


def publish_notice(api_url: str, service_key: str, item: dict, source_key: str,
                   attachment_url: str, source_hash: str, created_at: int,
                   classification: dict) -> None:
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
    )
    response = SESSION.post(
        f"{api_url}/rest/v1/notices",
        params={"on_conflict": "source_key"},
        headers={**supabase_headers(service_key), "Prefer": "resolution=merge-duplicates,return=minimal"},
        json=payload,
        timeout=45,
    )
    response.raise_for_status()



def existing_academic_scans(api_url: str, service_key: str) -> dict[str, str] | None:
    """Return scanned PDF hashes; None means the migration is not installed."""
    response = SESSION.get(
        f"{api_url}/rest/v1/academic_document_scans",
        headers=supabase_headers(service_key),
        params={"select": "source_key,source_hash"},
        timeout=30,
    )
    if response.status_code in (400, 404):
        print("INFO academic document pipeline is waiting for its Supabase migration")
        return None
    response.raise_for_status()
    return {row["source_key"]: row.get("source_hash", "") for row in response.json() if row.get("source_key")}


def publish_academic_events(
    api_url: str, service_key: str, source_document_key: str, events: list[dict]
) -> int:
    """Atomically replace every event extracted from one official source PDF."""
    response = SESSION.post(
        f"{api_url}/rest/v1/rpc/campusone_replace_academic_document_events",
        headers=supabase_headers(service_key),
        json={"p_source_document_key": source_document_key, "p_events": events},
        timeout=60,
    )
    response.raise_for_status()
    return int(response.json() or 0)


def record_academic_scan(api_url: str, service_key: str, source_key: str,
                         source_hash: str, source_url: str, event_count: int, status: str) -> None:
    payload = {
        "source_key": source_key, "source_hash": source_hash, "source_url": source_url,
        "event_count": event_count, "status": status,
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


def is_recent_source_item(value: str, now: datetime | None = None) -> bool:
    """Only notify for newly published/updated records with a verifiable recent date."""
    value = " ".join((value or "").split())
    parsed = None
    for fmt in ("%d/%m/%Y", "%d-%m-%Y", "%d.%m.%Y", "%d %B %Y", "%d %b %Y", "%Y-%m-%d"):
        try:
            parsed = datetime.strptime(value, fmt).replace(tzinfo=timezone.utc)
            break
        except ValueError:
            continue
    if parsed is None:
        return False
    current = now or datetime.now(timezone.utc)
    age = (current - parsed).total_seconds()
    return -86400 <= age <= 48 * 3600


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
    """Retry server-side push deliveries; queue rows are idempotent across monitor runs."""
    response = SESSION.get(
        f"{api_url}/rest/v1/hnbgu_notification_outbox",
        headers=supabase_headers(service_key),
        params={"select": "id,payload,attempts", "status": "eq.PENDING", "order": "created_at.asc", "limit": "50"},
        timeout=30,
    )
    response.raise_for_status()
    sent = failed = 0
    for row in response.json():
        queue_id = row["id"]
        try:
            push = SESSION.post(
                f"{api_url}/functions/v1/send-notification",
                headers={**supabase_headers(service_key), "Authorization": f"Bearer {service_key}"},
                json=row["payload"],
                timeout=90,
            )
            if not push.ok:
                raise RuntimeError(f"push function returned HTTP {push.status_code}: {push.text[:500]}")
            result = push.json()
            if result.get("ok") is not True:
                raise RuntimeError(str(result.get("error", "push delivery was not accepted"))[:500])
            update = SESSION.patch(
                f"{api_url}/rest/v1/hnbgu_notification_outbox",
                params={"id": f"eq.{queue_id}"},
                headers={**supabase_headers(service_key), "Prefer": "return=minimal"},
                json={
                    "status": "SENT",
                    "attempts": int(row.get("attempts") or 0) + 1,
                    "last_error": "",
                    "sent_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                    "updated_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                },
                timeout=30,
            )
            update.raise_for_status()
            sent += 1
        except Exception as exc:
            attempts = int(row.get("attempts") or 0) + 1
            SESSION.patch(
                f"{api_url}/rest/v1/hnbgu_notification_outbox",
                params={"id": f"eq.{queue_id}"},
                headers={**supabase_headers(service_key), "Prefer": "return=minimal"},
                json={
                    "attempts": attempts,
                    "last_error": str(exc)[:1000],
                    "updated_at": int(datetime.now(timezone.utc).timestamp() * 1000),
                    "status": "FAILED" if attempts >= 10 else "PENDING",
                },
                timeout=30,
            ).raise_for_status()
            failed += 1
            print(f"WARNING push queue {queue_id} will retry (attempt {attempts}): {exc}")
    return sent, failed


def run() -> int:
    api_url = os.environ.get("SUPABASE_URL", "").rstrip("/")
    service_key = os.environ.get("SUPABASE_SERVICE_ROLE_KEY", "")
    if not api_url or not service_key:
        raise RuntimeError("SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY GitHub secrets are required")

    known = existing_sources(api_url, service_key)
    try:
        scanned_documents = existing_academic_scans(api_url, service_key)
    except Exception as exc:
        scanned_documents = None
        print(f"WARNING academic document scan index unavailable: {exc}")
    academic_scans = academic_events = 0
    digest_buckets: dict[tuple[str, str], dict] = {}
    processed, skipped, errors = 0, 0, 0
    pages_ok, pages_failed, discovered = 0, 0, 0

    # Fixed high-value listings remain guaranteed; new sections discovered in
    # the HNBGU sitemap/homepage are added without editing a static URL list.
    source_pages = list(SOURCES)
    try:
        source_pages.extend(discover_source_pages())
    except Exception as exc:
        errors += 1
        print(f"ERROR dynamic source discovery failed: {exc}")
    source_pages = list(dict.fromkeys(source_pages))
    print(f"Monitoring {len(source_pages)} official HNBGU source pages")

    for source_page in source_pages:
        try:
            is_fixed_source = source_page in SOURCES
            items = parse_source_page(source_page, allow_anchor_fallback=not is_fixed_source)
            pages_ok += 1
            discovered += len(items)
            print(f"{source_page}: discovered {len(items)} records")
        except Exception as exc:
            pages_failed += 1
            errors += 1
            print(f"ERROR reading {source_page} after retries: {exc}")
            continue

        for item in items:
            try:
                linked = ""
                if item["source_link"]:
                    try:
                        linked = pdf_from_landing_page(item["source_link"])
                    except Exception as exc:
                        # Keep the record and its newly discovered official URL visible.
                        print(f"WARNING resolving document for {item['title']}: {exc}")

                # A stable source URL is the identity. A changed title/date/PDF becomes
                # an update to this row; a newly generated URL naturally becomes new content.
                identity = (
                    canonical_url(item["source_link"])
                    if item["source_link"]
                    else "\n".join((
                        canonical_url(item["source_page_url"]),
                        item["title"].casefold(),
                        item["source_last_updated"],
                    ))
                )
                source_key = hashlib.sha256(identity.encode("utf-8")).hexdigest()
                previous = known.get(source_key, {})
                has_published_date = bool(item["source_last_updated"].strip())
                same_version = previous.get("last_updated") == item["source_last_updated"]
                needs_document_retry = bool(linked and not previous.get("attachment_url"))
                # Earlier monitor versions stored empty audience JSON. Reprocess those
                # records once so existing notices are routed to the right cohorts.
                needs_reclassification = bool(previous) and not previous.get("audience")
                needs_academic_scan = scanned_documents is not None and bool(linked) and (
                    source_key not in scanned_documents or scanned_documents.get(source_key) != previous.get("source_hash")
                )

                # Unknown-date landing pages are re-fingerprinted from their linked PDF,
                # when present, so a changed file behind a stable URL is not missed.
                attachment_url = previous.get("attachment_url", "") if same_version else ""
                data = None
                if linked and (not same_version or needs_document_retry or not has_published_date or needs_reclassification or needs_academic_scan):
                    try:
                        data = download_pdf(linked)
                    except Exception as exc:
                        errors += 1
                        print(f"WARNING PDF fetch failed for {item['title']}: {exc}")

                item_fingerprint = hashlib.sha256(
                    "\n".join((
                        item["title"],
                        item["source_last_updated"],
                        canonical_url(item["source_link"]) if item["source_link"] else "",
                    )).encode("utf-8")
                ).hexdigest()
                current_source_hash = hashlib.sha256(data).hexdigest() if data else item_fingerprint

                if has_published_date and same_version and not needs_document_retry and not needs_reclassification and not needs_academic_scan:
                    skipped += 1
                    continue
                if not has_published_date and previous.get("source_hash") == current_source_hash and not needs_document_retry and not needs_reclassification and not needs_academic_scan:
                    skipped += 1
                    continue

                content_hash = ""
                if data:
                    try:
                        attachment_url, content_hash = upload_pdf(api_url, service_key, data)
                    except Exception as exc:
                        errors += 1
                        print(f"WARNING PDF upload failed for {item['title']}; record retained without attachment: {exc}")
                source_hash = content_hash or current_source_hash
                pdf_text = extract_pdf_text(data) if data else ""
                classification = classify_content(
                    item["title"],
                    pdf_text + " " + item["source_page_url"] + " " + item["source_link"],
                )
                # Historical backfills and records without a verifiable publish date
                # remain silent. The feed still receives them normally.
                recent_for_push = is_recent_source_item(item["source_last_updated"])
                publish_classification = dict(classification)
                publish_classification["notify"] = bool(classification["notify"] and recent_for_push)
                _, created_at = parse_date(item["source_last_updated"])
                publish_notice(
                    api_url,
                    service_key,
                    item,
                    source_key,
                    attachment_url,
                    source_hash,
                    created_at,
                    publish_classification,
                )
                if recent_for_push:
                    bucket_kind = "urgent" if classification["notify"] else "digest"
                    audience_json = __import__("json").dumps(
                        classification["audience"], sort_keys=True, separators=(",", ":")
                    )
                    bucket = digest_buckets.setdefault(
                        (bucket_kind, audience_json),
                        {"audience": classification["audience"], "items": []},
                    )
                    bucket["items"].append({
                        "source_key": source_key,
                        "title": item["title"],
                        "category": classification["category"],
                        "source_url": item["source_link"] or item["source_page_url"],
                    })
                if scanned_documents is not None and data:
                    try:
                        official_source_url = item["source_link"] or item["source_page_url"]
                        extracted_events = extract_academic_events(
                            pdf_bytes=data,
                            document_title=item["title"],
                            source_document_key=source_key,
                            source_url=official_source_url,
                            source_page_url=item["source_page_url"],
                        )
                        if not extracted_events and any(os.environ.get(key, "").strip() for key in ("GROQ_API_KEY", "OPENROUTER_API_KEY", "CEREBRAS_API_KEY", "TOGETHER_API_KEY", "FIREWORKS_API_KEY", "MISTRAL_API_KEY")):
                            try:
                                extracted_events = extract_events_with_ai(
                                    pdf_bytes=data,
                                    document_title=item["title"],
                                    source_document_key=source_key,
                                    source_url=official_source_url,
                                    source_page_url=item["source_page_url"],
                                    source_hash=source_hash,
                                )
                                if extracted_events:
                                    print(f"AI_CALENDAR_FALLBACK [{len(extracted_events)} validated events] {item['title']}")
                            except Exception as ai_exc:
                                print(f"WARNING Groq calendar fallback failed for {item['title']}: {ai_exc}")
                        inserted = publish_academic_events(
                            api_url, service_key, source_key, extracted_events
                        )
                        record_academic_scan(
                            api_url, service_key, source_key, source_hash,
                            official_source_url, inserted, "PARSED" if inserted else "NO_MATCH",
                        )
                        scanned_documents[source_key] = source_hash
                        academic_scans += 1
                        academic_events += inserted
                        print(f"ACADEMIC_SCAN [{inserted} events] {item['title']}")
                    except Exception as exc:
                        print(f"WARNING academic table extraction failed for {item['title']}: {exc}")
                known[source_key] = {
                    "last_updated": item["source_last_updated"],
                    "attachment_url": attachment_url,
                    "source_hash": source_hash,
                    "audience": classification["audience"],
                }
                processed += 1
                level = "IMPORTANT" if classification["important"] else "MODERATE"
                print(
                    f"UPSERTED [{classification['category']}/{level}] "
                    f"[{classification['scope']}] {item['title']}"
                )
                time.sleep(0.5)
            except Exception as exc:
                errors += 1
                print(f"ERROR processing {item.get('title', 'unknown')}: {exc}")

    # Group all new records from this scan by exact audience. Urgent exam/result/
    # deadline changes get one immediate alert per audience; routine updates get
    # one digest, never one push per notice. Queue keys make retries idempotent.
    import json
    for (kind, audience_json), bucket in digest_buckets.items():
        items_for_audience = bucket["items"]
        source_keys = sorted(item["source_key"] for item in items_for_audience)
        digest_key = hashlib.sha256(
            (kind + "|" + audience_json + "|" + "|".join(source_keys)).encode("utf-8")
        ).hexdigest()[:32]
        if kind == "urgent":
            title = f"HNBGU: {len(items_for_audience)} important update" + ("s" if len(items_for_audience) != 1 else "")
            category = "exam" if any(item["category"] == "EXAM" for item in items_for_audience) else "announcement"
            persist_inbox = False  # the notice insert trigger already creates the inbox rows
        else:
            title = f"HNBGU: {len(items_for_audience)} new updates"
            category = "announcement"
            persist_inbox = True
        names = [item["title"] for item in items_for_audience[:3]]
        body = " • ".join(names)
        if len(items_for_audience) > 3:
            body += f" • and {len(items_for_audience) - 3} more. Open CampusOne for details."
        payload = {
            "section_key": "global",
            "audience_target": bucket["audience"],
            "title": title[:120],
            "body": body[:1200],
            "category": category,
            "target_type": "NOTICE",
            "target_id": "",
            "persist_inbox": persist_inbox,
            "dedupe_key": digest_key,
        }
        try:
            enqueue_notification(api_url, service_key, f"hnbgu_{kind}_{digest_key}", payload)
        except Exception as exc:
            errors += 1
            print(f"ERROR queueing {kind} notification digest: {exc}")

    try:
        push_sent, push_failed = dispatch_pending_notifications(api_url, service_key)
        print(f"Push delivery: queued_sent={push_sent}, pending_or_failed={push_failed}")
    except Exception as exc:
        errors += 1
        print(f"ERROR dispatching notification outbox: {exc}")

    print(
        f"Finished: pages_ok={pages_ok}, pages_failed={pages_failed}, "
        f"discovered={discovered}, published/updated={processed}, "
        f"unchanged={skipped}, academic_scans={academic_scans}, "
        f"academic_events={academic_events}, errors={errors}"
    )
    # A partial source outage is visible as a failed run; the next scheduled run retries.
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
    source_pages = list(dict.fromkeys(source_pages))[:25]
    print(f"Validating {len(source_pages)} fixed/discovered source pages (bounded CI smoke test)")
    for source_page in source_pages:
        try:
            items = parse_source_page(source_page, allow_anchor_fallback=source_page not in SOURCES)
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
