"""Optional multi-provider AI fallback for difficult HNBGU academic PDF tables.

Deterministic extraction always runs first. AI output is treated as untrusted:
dates must occur verbatim in extracted source text, course scope must map to
CampusOne's verified course catalogue, and uncertain/ambiguous rows are dropped.
"""
from __future__ import annotations

import hashlib
import json
import os
import re
from datetime import date
from typing import Any

from hnbgu_ai_router import AIProviderError, chat_completion, has_configured_provider_key

from hnbgu_academic_documents import (
    audience_for,
    course_scope,
    dates_in_text,
    extract_pdf_text_with_ocr,
    normalize_cell,
    semester_from_text,
)

MAX_SOURCE_CHARS = 18000


def _pdf_text(pdf_bytes: bytes, max_pages: int = 12) -> str:
    return extract_pdf_text_with_ocr(
        pdf_bytes, max_pages=max_pages, max_ocr_pages=min(max_pages, 8)
    )[:MAX_SOURCE_CHARS]


def _semester_values(value: str) -> set[int]:
    roman = {"i": 1, "ii": 2, "iii": 3, "iv": 4, "v": 5, "vi": 6, "vii": 7, "viii": 8}
    values: set[int] = set()
    pattern = re.compile(
        r"\b(?:semester|sem\.?)\s*(1[0-2]|[1-9]|i{1,3}|iv|v|vi|vii|viii)\b"
        r"|\b(1[0-2]|[1-9]|i{1,3}|iv|v|vi|vii|viii)\s*(?:semester|sem\.?)\b",
        re.I,
    )
    for match in pattern.finditer(value or ""):
        raw = (match.group(1) or match.group(2) or "").lower()
        if raw.isdigit():
            values.add(int(raw))
        elif raw in roman:
            values.add(roman[raw])
    return {number for number in values if 1 <= number <= 8}


def validate_ai_events(
    raw_events: Any,
    source_text: str,
    document_title: str,
    source_document_key: str,
    source_url: str,
    source_page_url: str,
    source_hash: str,
) -> list[dict]:
    """Validate AI proposals against source text and known HNBGU course IDs."""
    if not isinstance(raw_events, list):
        return []

    source_dates = set(dates_in_text(source_text))
    source_lower = (document_title + " " + source_text).lower()
    holiday_document = any(word in source_lower for word in (
        "holiday", "university closed", "gazetted holiday", "public holiday"
    ))
    events: dict[str, dict] = {}

    for item in raw_events[:120]:
        if not isinstance(item, dict):
            continue
        title = normalize_cell(item.get("title"))
        description = normalize_cell(item.get("description"))
        event_date = normalize_cell(item.get("date"))
        event_type = normalize_cell(item.get("event_type")).upper()
        confidence = item.get("confidence", 0)
        try:
            confidence = float(confidence)
        except (TypeError, ValueError):
            confidence = 0.0

        # AI is not allowed to invent a date or silently guess a calendar year.
        try:
            parsed_date = date.fromisoformat(event_date)
        except ValueError:
            continue
        if event_date not in source_dates:
            continue
        if not title or event_type not in {"EXAM", "HOLIDAY", "ACADEMIC_ACTIVITY", "DEADLINE"}:
            continue
        if confidence < 0.85:
            continue
        if event_type == "HOLIDAY" and not holiday_document:
            continue

        # The model must name a subject/title that is actually present in the
        # extracted PDF text. This blocks plausible-sounding invented subjects.
        meaningful_title_tokens = [
            token for token in re.findall(r"[a-z]{3,}", title.casefold())
            if token not in {
                "exam", "examination", "paper", "subject", "course", "semester",
                "date", "sheet", "scheduled", "test", "first", "second", "third",
                "fourth", "fifth", "sixth", "seventh", "eighth",
            }
        ]
        if meaningful_title_tokens:
            matched_tokens = sum(token in source_lower for token in meaningful_title_tokens)
            if matched_tokens / len(meaningful_title_tokens) < 0.5:
                continue
        elif not re.search(r"[\u0900-\u097f]", title) or title.casefold() not in source_lower:
            continue

        event_context = " ".join((
            normalize_cell(item.get("course")), title, description,
        )).casefold()
        has_masters_context = bool(re.search(
            r"\b(master\s+of\s+arts|m\.?\s*a\.?)\b", event_context
        ))
        explicit_course_scope = course_scope(normalize_cell(item.get("course")))
        if (
            explicit_course_scope
            and all(course_id.startswith("bsc_") for course_id in explicit_course_scope[0])
            and has_masters_context
        ):
            # The AI's explicit course field says B.Sc., but the row description
            # identifies an M.A. paper. Do not let the document-wide title's
            # mixed UG/PG text silently override this row-level contradiction.
            continue

        # Prefer the event row over a mixed document heading. A document may
        # contain B.Sc. and B.Tech tables (or several departments) on one page;
        # the first programme in the PDF title must never capture every row.
        ambiguous_overlap = (
            any(term in event_context for term in ("computer science", "information technology"))
            and not re.search(
                r"\\b(?:b\\.?\\s*sc\\.?|bachelor\\s+of\\s+science|"
                r"b\\.?\\s*tech\\.?|bachelor\\s+of\\s+technology|"
                r"computer\\s+science\\s+engineering)\\b",
                event_context,
                re.I,
            )
        )
        scope = None if ambiguous_overlap else course_scope(event_context)
        if scope is None:
            # A document heading is a safe fallback only when it identifies one
            # supported programme by itself. Mixed/ambiguous headings fail closed.
            scope = course_scope(normalize_cell(document_title))
        # The row's semester outranks the document title. The global fallback is
        # allowed only when the entire source contains a single semester.
        semester = semester_from_text(event_context)
        source_semesters = _semester_values(source_text)
        if semester is None:
            candidate = item.get("semester")
            try:
                candidate = int(candidate) if candidate is not None else None
            except (TypeError, ValueError):
                candidate = None
            if len(source_semesters) == 1:
                semester = next(iter(source_semesters))
            elif len(source_semesters) > 1:
                # When the PDF contains multiple semesters, require the event's
                # own source-backed row to name its semester. Do not trust an
                # unsupported model guess or a mixed document heading.
                semester = None
            elif candidate in source_semesters:
                semester = candidate
        if event_type == "EXAM" and len(source_semesters) > 1 and semester is None:
            continue
        if event_type == "EXAM" and scope is None:
            # Never broadcast an unclassified exam schedule to every department.
            continue
        if event_type != "HOLIDAY" and scope is None:
            # Course-scoped events require a positive mapping to the verified catalogue.
            continue

        course_ids, course_name = scope if scope else ([], "HNBGU")
        event_context = " ".join((
            normalize_cell(item.get("course")), title, description,
        )).casefold()
        has_masters_context = bool(re.search(
            r"\b(master\s+of\s+arts|m\.?\s*a\.?)\b", event_context
        ))
        if course_ids and all(course_id.startswith("bsc_") for course_id in course_ids):
            # Do not route a row to B.Sc. cohorts when its own text says M.A.
            # This is especially important in PDFs mixing UG and PG schedules.
            if has_masters_context:
                continue

        # An exam with no specific semester is unsafe to broadcast to every
        # semester of a course. The original notice remains visible; only the
        # structured calendar event is withheld for manual review.
        if event_type == "EXAM" and semester is None:
            continue

        audience = audience_for(course_ids or None, semester)
        identity = "|".join((
            source_document_key, event_date, event_type, title.casefold(),
            ",".join(course_ids), str(semester or ""),
        ))
        source_key = hashlib.sha256(identity.encode("utf-8")).hexdigest()
        events[source_key] = {
            "source_key": source_key,
            "source_document_key": source_document_key,
            "title": title[:240],
            "description": description[:3000] or f"{course_name} · AI-assisted extraction; verify original source.",
            "event_date": parsed_date.isoformat(),
            "event_type": event_type,
            "audience": audience,
            "course_code": course_ids[0] if len(course_ids) == 1 else "",
            "course_name": course_name,
            "semester": semester,
            "source_url": source_url,
            "source_page_url": source_page_url,
            "source_hash": source_hash,
            "confidence": min(confidence, 0.94),
            "is_official": True,
        }
    return list(events.values())


def extract_events_with_ai(
    pdf_bytes: bytes,
    document_title: str,
    source_document_key: str,
    source_url: str,
    source_page_url: str,
    source_hash: str,
    trace: dict | None = None,
) -> list[dict]:
    """Call the configured multi-provider AI router only as a deterministic-parser fallback.

    The optional trace records the selected model and bounded response for the
    owner-only monitor terminal. It never records provider credentials or prompts.
    """
    trace = trace if trace is not None else {}
    if not has_configured_provider_key():
        trace.update({"status": "SKIPPED_NO_PROVIDER_KEY", "reason": "No supported provider key is configured."})
        return []
    if not pdf_bytes:
        trace.update({"status": "SKIPPED_NO_PDF", "reason": "No PDF bytes were available."})
        return []

    source_text = _pdf_text(pdf_bytes)
    if len(source_text.strip()) < 80:
        # Never ask a model to infer dates from an unreadable document.
        trace.update({"status": "SKIPPED_NO_TEXT", "reason": "Native text and bounded OCR both returned too little readable text."})
        return []

    system_prompt = (
        "You extract academic calendar events from official university documents. "
        "Return only JSON with an events array. Never infer dates not printed in the source. "
        "Preserve department/course and semester scope. Do not turn a subject heading into "
        "a university-wide event. Use event_type EXAM, HOLIDAY, ACADEMIC_ACTIVITY, or DEADLINE. "
        "Each event needs date as YYYY-MM-DD, title, description, course (exact programme name "
        "or empty), semester (integer 1-8 or null), and confidence from 0 to 1. "
        "If the table is ambiguous, omit the row rather than guess."
    )
    user_prompt = (
        f"Document title: {document_title}\n"
        "Extract only dates and rows that are explicitly supported by this text.\n"
        "SOURCE TEXT START\n"
        f"{source_text}\n"
        "SOURCE TEXT END"
    )
    try:
        payload = chat_completion(
            messages=[
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_prompt},
            ],
            temperature=0.1,
            max_tokens=3500,
            response_format={"type": "json_object"},
            timeout=60,
        )
    except AIProviderError as exc:
        trace.update({
            "status": "FAILED",
            "reason": str(exc)[:700],
            "attempts": getattr(exc, "attempts", []),
        })
        raise
    content = payload["choices"][0]["message"]["content"]
    trace.update({
        "status": "RESPONDED",
        "provider": payload.get("_campusone_ai_provider", ""),
        "model": payload.get("_campusone_ai_model", ""),
        "attempts": payload.get("_campusone_ai_attempts", []),
        "response": str(content)[:6000],
    })
    parsed = json.loads(content)
    events = validate_ai_events(
        parsed.get("events", []),
        source_text,
        document_title,
        source_document_key,
        source_url,
        source_page_url,
        source_hash,
    )
    trace.update({"status": "VALIDATED", "validated_events": len(events)})
    return events
