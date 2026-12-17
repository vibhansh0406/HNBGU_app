"""AI-assisted HNBGU document understanding and strict academic content validation.

AI proposals are never trusted directly. Dates, programme scope, semester, unit
numbers and topic/subject evidence are checked against extracted official text.
Low-confidence or ambiguous proposals are returned for review, never published.
"""
from __future__ import annotations

import hashlib
import json
from datetime import date, datetime, timezone
from typing import Any

from hnbgu_ai_router import AIProviderError, chat_completion, has_configured_provider_key
from hnbgu_academic_documents import (
    audience_for, course_scope, dates_in_text, extract_pdf_text_with_ocr,
    normalize_cell, semester_from_text,
)

MAX_SOURCE_CHARS = 22000
MIN_CONFIDENCE = 0.90


def _stable_id(prefix: str, source_key: str, identity: str) -> str:
    digest = hashlib.sha256(f"{source_key}|{identity.casefold()}".encode()).hexdigest()[:32]
    return f"hnbgu_{prefix}_{digest}"


def _has_evidence(value: str, source: str, min_ratio: float = 0.5) -> bool:
    import re
    tokens = [t for t in re.findall(r"[a-z0-9]{3,}", value.casefold())
              if t not in {"assignment", "project", "submission", "exam", "examination",
                           "subject", "course", "semester", "unit", "topic", "paper"}]
    if not tokens:
        return False
    matched = sum(token in source.casefold() for token in tokens)
    return matched / len(tokens) >= min_ratio


def _date_epoch(value: str) -> int:
    parsed = date.fromisoformat(value)
    return int(datetime(parsed.year, parsed.month, parsed.day, tzinfo=timezone.utc).timestamp() * 1000)


def _validated_scope(item: dict, title: str, source: str):
    context = " ".join((title, normalize_cell(item.get("course")),
                        normalize_cell(item.get("semester")), normalize_cell(item.get("subject")),
                        normalize_cell(item.get("title")), normalize_cell(item.get("description"))))
    scope = course_scope(context)
    if scope is None:
        return None
    # A generic "B.Sc." label expands to many unrelated programmes; never
    # broadcast course work or syllabus to that catalogue-wide cohort.
    if scope[1] == "All B.Sc. programmes":
        return None
    semester = semester_from_text(context)
    # If the source is multi-semester, a document-level semester is not enough.
    source_semesters = set()
    import re
    roman = {"i":1,"ii":2,"iii":3,"iv":4,"v":5,"vi":6,"vii":7,"viii":8}
    for m in re.finditer(r"\b(?:semester|sem\.?)\s*(1[0-2]|[1-9]|i{1,3}|iv|v|vi|vii|viii)\b", source, re.I):
        raw=m.group(1).lower()
        source_semesters.add(int(raw) if raw.isdigit() else roman.get(raw,0))
    source_semesters.discard(0)
    if len(source_semesters) > 1 and semester is None:
        return None
    if semester is None and len(source_semesters) == 1:
        semester = next(iter(source_semesters))
    # Never publish cohort-specific work or curriculum without a verified semester.
    if semester is None:
        return None
    return scope, semester


def validate_academic_content(
    raw: Any, source_text: str, document_title: str, source_document_key: str,
    source_url: str, source_hash: str,
) -> dict[str, list[dict]]:
    """Return publishable records and a review queue payload, never broad guesses."""
    if not isinstance(raw, dict):
        return {"assignments": [], "exams": [], "syllabus_topics": [], "review": []}
    source = normalize_cell(source_text)
    source_dates = set(dates_in_text(source))
    output = {"assignments": [], "exams": [], "syllabus_topics": [], "review": []}

    def review(kind: str, row: dict, reason: str, confidence: float):
        identity = json.dumps(row, sort_keys=True, ensure_ascii=False)
        output["review"].append({
            "id": _stable_id("review", source_document_key, kind + identity + source_hash),
            "source_document_key": source_document_key, "source_url": source_url,
            "source_hash": source_hash, "proposed_category": kind,
            "confidence": confidence, "reason": reason[:500],
            "extracted_payload": row,
        })

    for kind, key in (("ASSIGNMENT","assignments"),("EXAM","exams"),("SYLLABUS","syllabus_topics")):
        rows = raw.get(key, [])
        if not isinstance(rows, list):
            continue
        for row in rows[:100 if kind != "SYLLABUS" else 400]:
            if not isinstance(row, dict):
                continue
            confidence = row.get("confidence", 0)
            try: confidence = float(confidence)
            except (TypeError, ValueError): confidence = 0.0
            title = normalize_cell(row.get("title") or row.get("exam_title") or row.get("topic_title"))
            subject = normalize_cell(row.get("subject") or row.get("subject_name"))
            description = normalize_cell(row.get("description"))
            scope = _validated_scope(row, document_title, source)
            if confidence < MIN_CONFIDENCE:
                review(kind, row, "Confidence below 0.90.", confidence); continue
            if scope is None:
                review(kind, row, "Course or semester could not be mapped safely to the verified HNBGU catalogue.", confidence); continue
            (course_ids, course_name), semester = scope
            audience = audience_for(course_ids, semester)
            if kind in {"ASSIGNMENT","EXAM"}:
                raw_date = normalize_cell(row.get("due_date") if kind == "ASSIGNMENT" else row.get("date"))
                try: parsed = date.fromisoformat(raw_date)
                except ValueError:
                    review(kind, row, "A valid explicit ISO date is required.", confidence); continue
                if raw_date not in source_dates:
                    review(kind, row, "Proposed date does not occur in extracted source text.", confidence); continue
                evidence = " ".join((title, subject, description))
                if not _has_evidence(evidence, source):
                    review(kind, row, "Title/subject lacks sufficient source-text evidence.", confidence); continue
                if kind == "ASSIGNMENT":
                    output[key].append({
                        "id": _stable_id("assignment", source_document_key, raw_date + "|" + title + "|" + course_name + "|" + str(semester)),
                        "subject_id": "", "subject_tag": subject[:80], "title": title[:240],
                        "description": description[:3000], "due_date_epoch_millis": _date_epoch(raw_date),
                        "due_date_formatted": parsed.strftime("%d %b %Y"), "audience": audience,
                        "source_document_key": source_document_key,
                        "source_item_key": _stable_id("assignment_key", source_document_key, raw_date + "|" + title + "|" + course_name + "|" + str(semester)),
                        "source_url": source_url, "source_hash": source_hash, "confidence": confidence,
                    })
                else:
                    output[key].append({
                        "id": _stable_id("exam", source_document_key, raw_date + "|" + title + "|" + course_name + "|" + str(semester)),
                        "subject_id": "", "subject_name": (subject or title)[:240],
                        "subject_code": normalize_cell(row.get("subject_code"))[:80],
                        "exam_title": title[:240], "exam_date_epoch_millis": _date_epoch(raw_date),
                        "exam_date_iso": raw_date, "exam_time_formatted": normalize_cell(row.get("time"))[:80],
                        "exam_date_formatted": parsed.strftime("%d %b %Y"),
                        "room_or_center": normalize_cell(row.get("venue"))[:240], "audience": audience,
                        "source_document_key": source_document_key,
                        "source_item_key": _stable_id("exam_key", source_document_key, raw_date + "|" + title + "|" + course_name + "|" + str(semester)),
                        "source_url": source_url, "source_hash": source_hash, "confidence": confidence,
                    })
            else:
                try: unit = int(row.get("unit_number"))
                except (TypeError, ValueError): unit = 0
                topic = normalize_cell(row.get("topic_title") or row.get("title"))
                if not 1 <= unit <= 20 or not subject or not topic or not _has_evidence(subject + " " + topic, source):
                    review(kind, row, "Unit, subject or topic is not sufficiently supported by the PDF text.", confidence); continue
                output[key].append({
                    "id": _stable_id("topic", source_document_key, subject + "|" + str(unit) + "|" + topic + "|" + course_name + "|" + str(semester)),
                    "subject_id": "", "subject_name": subject[:240], "unit_number": unit,
                    "topic_title": topic[:500], "audience": audience,
                    "source_document_key": source_document_key,
                    "source_item_key": _stable_id("topic_key", source_document_key, subject + "|" + str(unit) + "|" + topic + "|" + course_name + "|" + str(semester)),
                    "source_url": source_url, "source_hash": source_hash, "confidence": confidence,
                })
    return output


def extract_academic_content(
    pdf_bytes: bytes, document_title: str, source_document_key: str,
    source_url: str, source_hash: str, trace: dict | None = None,
) -> dict[str, list[dict]]:
    trace = trace if trace is not None else {}
    empty = {"assignments": [], "exams": [], "syllabus_topics": [], "review": []}
    if not has_configured_provider_key():
        trace.update({"status":"SKIPPED_NO_PROVIDER_KEY","reason":"No supported AI provider key configured."})
        return empty
    text = extract_pdf_text_with_ocr(pdf_bytes, max_pages=15, max_ocr_pages=8)[:MAX_SOURCE_CHARS]
    if len(text.strip()) < 100:
        trace.update({"status":"SKIPPED_NO_TEXT","reason":"Insufficient readable PDF text."})
        return empty
    system = (
        "You classify and extract structured content from official HNBGU university PDFs. "
        "Return one JSON object with arrays assignments, exams, syllabus_topics. "
        "Do not invent content, dates, course names, semesters, units or subjects. "
        "Each row includes confidence 0..1, course, semester (1..8), subject. "
        "Assignment row: title, description, due_date YYYY-MM-DD. "
        "Exam row: exam_title as title, date YYYY-MM-DD, time, subject_code, venue. "
        "Syllabus row: subject_name as subject, unit_number integer, topic_title. "
        "Dates must be copied exactly from the source; omit ambiguous rows. "
        "Only use ASSIGNMENT for work explicitly assigned to students, not notices about exams. "
        "Only use EXAM for examination schedules/date sheets. Only use SYLLABUS for course curriculum."
    )
    try:
        result = chat_completion(
            messages=[{"role":"system","content":system},
                      {"role":"user","content":f"DOCUMENT: {document_title}\\nSOURCE TEXT:\\n{text}"}],
            temperature=0.1, max_tokens=6000,
            response_format={"type":"json_object"}, timeout=75,
        )
        content = result["choices"][0]["message"]["content"]
        parsed = json.loads(content)
        validated = validate_academic_content(parsed, text, document_title, source_document_key, source_url, source_hash)
        trace.update({"status":"VALIDATED","provider":result.get("_campusone_ai_provider",""),
                      "model":result.get("_campusone_ai_model",""),
                      "attempts":result.get("_campusone_ai_attempts",[]),
                      "response":content[:6000],
                      "counts":{k:len(v) for k,v in validated.items()}})
        return validated
    except AIProviderError as exc:
        trace.update({"status":"FAILED","reason":str(exc)[:700],"attempts":getattr(exc,"attempts",[])})
        raise
    except Exception as exc:
        trace.update({"status":"FAILED","reason":str(exc)[:700]})
        raise
