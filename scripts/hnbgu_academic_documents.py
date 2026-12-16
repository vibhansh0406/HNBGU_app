"""Deterministic extraction of date-based academic events from official HNBGU PDFs."""
from __future__ import annotations

import hashlib
import io
import re
from datetime import date
from typing import Any

BSC_COURSES = [
    "bsc_cs", "bsc_life", "bsc_phy", "bsc_chem", "bsc_math", "bsc_bot",
    "bsc_zoo", "bsc_micro", "bsc_biochem", "bsc_biotech", "bsc_geology",
    "bsc_stats", "bsc_geog", "bsc_anthro", "bsc_econ", "bsc_defence",
    "bsc_yogic", "bsc_forestry", "bsc_horti",
]
BTECH_BRANCH_RULES = (
    (re.compile(r"\b(?:CSE\s*/\s*IT|IT\s*/\s*CSE)\b", re.I), ["btech_cse", "btech_it"], "B.Tech. CSE/IT"),
    (re.compile(r"\b(?:ECE\s*/\s*IE|IE\s*/\s*ECE)\b", re.I), ["btech_ece", "btech_ie"], "B.Tech. ECE/IE"),
    (re.compile(r"\(\s*ME\s*\)", re.I), ["btech_me"], "B.Tech. Mechanical Engineering"),
    (re.compile(r"\(\s*ECE\s*\)", re.I), ["btech_ece"], "B.Tech. ECE"),
    (re.compile(r"\(\s*IE\s*\)", re.I), ["btech_ie"], "B.Tech. Instrumentation Engineering"),
    (re.compile(r"\(\s*CSE\s*\)", re.I), ["btech_cse"], "B.Tech. Computer Science"),
    (re.compile(r"\(\s*IT\s*\)", re.I), ["btech_it"], "B.Tech. Information Technology"),
)
COURSE_RULES = (
    # Engineering/professional course patterns must precede generic subject names;
    # otherwise "B.Tech Computer Science" could be mistaken for B.Sc. CS.
    (re.compile(r"\b(b\.?\s*tech\.?\s*(?:computer\s*science|cse)|computer\s*science\s*engineering)\b", re.I), ["btech_cse"], "B.Tech. Computer Science"),
    (re.compile(r"\b(b\.?\s*tech\.?\s*ece|electronics\s*(and|&)\s*communication)\b", re.I), ["btech_ece"], "B.Tech. ECE"),
    (re.compile(r"\b(b\.?\s*tech\.?\s*it|information\s*technology)\b", re.I), ["btech_it"], "B.Tech. Information Technology"),
    (re.compile(r"\b(b\.?\s*tech\.?\s*me|mechanical\s*engineering)\b", re.I), ["btech_me"], "B.Tech. Mechanical Engineering"),
    (re.compile(r"\b(b\.?\s*tech\.?\s*ie|instrumentation\s*engineering)\b", re.I), ["btech_ie"], "B.Tech. Instrumentation Engineering"),
    (re.compile(r"\b(?:b\.?\s*tech\.?|bachelor\s+of\s+technology)(?=\s|$|[.,;:])", re.I), ["btech_cse", "btech_ece", "btech_it", "btech_me", "btech_ie"], "All B.Tech. programmes"),
    (re.compile(r"\b(b\.?\s*pharm(?:acy)?|pharmacy)\b", re.I), ["bpharm"], "B.Pharm."),
    (re.compile(r"\b(b\.?\s*h\.?\s*m\.?|hotel\s*management)\b", re.I), ["bhm"], "BHM"),
    (re.compile(r"\b(b\.?\s*p\.?\s*ed\.?|physical\s*education)\b", re.I), ["bped"], "B.P.Ed."),
    (re.compile(r"\b(b\.?\s*lib\.?|library\s*science)\b", re.I), ["blib"], "B.Lib."),
    (re.compile(r"\b(b\.?\s*sc\.?\s*life\s*sciences?|life\s*sciences?)\b", re.I), ["bsc_life"], "B.Sc. Life Sciences"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*(computer\s*science|cs)|computer\s*science)\b", re.I), ["bsc_cs"], "B.Sc. Computer Science"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*physics|physics)\b", re.I), ["bsc_phy"], "B.Sc. Physics"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*chemistry|chemistry)\b", re.I), ["bsc_chem"], "B.Sc. Chemistry"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*maths?|mathematics?)\b", re.I), ["bsc_math"], "B.Sc. Mathematics"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*botany|botany)\b", re.I), ["bsc_bot"], "B.Sc. Botany"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*zoology|zoology)\b", re.I), ["bsc_zoo"], "B.Sc. Zoology"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*microbiology|microbiology)\b", re.I), ["bsc_micro"], "B.Sc. Microbiology"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*biochemistry|biochemistry)\b", re.I), ["bsc_biochem"], "B.Sc. Biochemistry"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*biotechnology|biotechnology)\b", re.I), ["bsc_biotech"], "B.Sc. Biotechnology"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*geology|geology)\b", re.I), ["bsc_geology"], "B.Sc. Geology"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*statistics?|statistics?)\b", re.I), ["bsc_stats"], "B.Sc. Statistics"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*geography|geography)\b", re.I), ["bsc_geog"], "B.Sc. Geography"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*anthropology|anthropology)\b", re.I), ["bsc_anthro"], "B.Sc. Anthropology"),
    (re.compile(r"\b(b\.?\s*sc\.?\s*economics?|economics?)\b", re.I), ["bsc_econ"], "B.Sc. Economics"),
    (re.compile(r"\b(defence\s*studies|defense\s*studies)\b", re.I), ["bsc_defence"], "B.Sc. Defence Studies"),
    (re.compile(r"\b(yogic\s*science|yoga\s*science)\b", re.I), ["bsc_yogic"], "B.Sc. Yogic Science"),
    (re.compile(r"\b(forestry)\b", re.I), ["bsc_forestry"], "B.Sc. Forestry"),
    (re.compile(r"\b(horticulture)\b", re.I), ["bsc_horti"], "B.Sc. Horticulture"),
    (re.compile(r"\b(b\.?\s*com\.?|bachelor\s*of\s*commerce)\b", re.I), ["bcom"], "B.Com."),
    (re.compile(r"\b(b\.?\s*b\.?\s*a\.?|business\s*administration)\b", re.I), ["bba"], "BBA"),
    (re.compile(r"\b(b\.?\s*ed\.?|bachelor\s*of\s*education)\b", re.I), ["bed"], "B.Ed."),
    (re.compile(r"\b(b\.?\s*a\.?\s*jmc|journalism|mass\s*communication)\b", re.I), ["ba_jmc"], "B.A. Journalism and Mass Communication"),
    (re.compile(r"\b(b\.?\s*a\.?\s*(honours|hons)|bachelor\s*of\s*arts|\bB\.?\s*A\.?\b)", re.I), ["ba_hons"], "B.A."),
    (re.compile(r"\b(b\.?\s*sc\.?|bsc|bachelor\s*of\s*science)\b", re.I), BSC_COURSES, "All B.Sc. programmes"),
    (re.compile(r"\b(m\.?\s*tech\.?|master\s+of\s+technology)\b", re.I), ["mtech"], "M.Tech."),
    (re.compile(r"\b(m\.?\s*pharm\.?|master\s+of\s+pharmacy)\b", re.I), ["mpharm"], "M.Pharm."),
    (re.compile(r"\b(m\.?\s*p\.?\s*ed\.?|master\s+of\s+physical\s+education)\b", re.I), ["mped"], "M.P.Ed."),
    (re.compile(r"\b(m\.?\s*ed\.?|master\s+of\s+education)\b", re.I), ["med"], "M.Ed."),
    (re.compile(r"\b(ll\.?\s*m\.?|master\s+of\s+laws)\b", re.I), ["llm"], "LL.M."),
    (re.compile(r"\b(m\.?\s*com\.?|master\s+of\s+commerce)\b", re.I), ["mcom"], "M.Com."),
    (re.compile(r"\b(m\.?\s*c\.?\s*a\.?|master\s+of\s+computer\s+applications)\b", re.I), ["mca"], "MCA"),
    (re.compile(r"\b(m\.?\s*b\.?\s*a\.?|master\s+of\s+business\s+administration)\b", re.I), ["mba"], "MBA"),
    (re.compile(r"\b(m\.?\s*sc\.?|master\s+of\s+science)\b", re.I), ["msc"], "M.Sc."),
    (re.compile(r"\b(m\.?\s*a\.?|master\s+of\s+arts)\b", re.I), ["ma"], "M.A."),
)
DATE_PATTERNS = (
    re.compile(r"\b(\d{1,2})[./-](\d{1,2})[./-](\d{2,4})\b"),
    re.compile(r"\b(\d{1,2})\s+(January|February|March|April|May|June|July|August|September|October|November|December)\s+(\d{4})\b", re.I),
    re.compile(r"\b(January|February|March|April|May|June|July|August|September|October|November|December)\s+(\d{1,2}),?\s+(\d{4})\b", re.I),
)
MONTHS = {name.lower(): number for number, name in enumerate(
    ("January", "February", "March", "April", "May", "June",
     "July", "August", "September", "October", "November", "December"), 1
)}


def _ocr_pdf_pages(
    pdf_bytes: bytes,
    max_pages: int = 6,
    page_indices: list[int] | None = None,
) -> dict[int, str]:
    """OCR only selected pages and cap processing time per rendered page."""
    try:
        import fitz
        import pytesseract
        from PIL import Image
    except ImportError:
        return {}

    document = None
    extracted: dict[int, str] = {}
    try:
        document = fitz.open(stream=pdf_bytes, filetype="pdf")
        indices = page_indices if page_indices is not None else list(range(max_pages))
        for index in indices[:max_pages]:
            if index < 0 or index >= document.page_count:
                continue
            try:
                page = document.load_page(index)
                pixmap = page.get_pixmap(matrix=fitz.Matrix(2, 2), alpha=False)
                image = Image.open(io.BytesIO(pixmap.tobytes("png")))
                page_text = pytesseract.image_to_string(
                    image, lang="eng", config="--psm 6", timeout=12
                )
                if page_text and page_text.strip():
                    extracted[index] = page_text.strip()
            except Exception:
                continue
    except Exception:
        return {}
    finally:
        if document is not None:
            try:
                document.close()
            except Exception:
                pass
    return extracted


def extract_pdf_text_with_ocr(
    pdf_bytes: bytes,
    max_pages: int = 12,
    max_ocr_pages: int = 6,
    min_text_chars: int = 80,
) -> str:
    """Extract native text per page, OCRing sparse pages even when other pages have text."""
    if not pdf_bytes:
        return ""
    native_pages: list[str] = []
    try:
        import pdfplumber
        with pdfplumber.open(io.BytesIO(pdf_bytes)) as pdf:
            for page in pdf.pages[:max_pages]:
                try:
                    native_pages.append(page.extract_text(layout=True) or "")
                except Exception:
                    native_pages.append("")
    except Exception as exc:
        print(f"WARNING native PDF text extraction failed: {exc}")

    def meaningful(value: str) -> int:
        return len(re.sub(r"[^\w]", "", value or ""))

    sparse_pages = [
        index for index, page_text in enumerate(native_pages)
        if meaningful(page_text) < min_text_chars
    ][:max_ocr_pages]
    if not native_pages:
        sparse_pages = list(range(max_ocr_pages))

    if sparse_pages:
        ocr_pages = _ocr_pdf_pages(
            pdf_bytes, max_pages=max_ocr_pages, page_indices=sparse_pages
        )
        for index, page_text in ocr_pages.items():
            if index < len(native_pages) and meaningful(page_text) > meaningful(native_pages[index]):
                native_pages[index] = page_text
            elif index >= len(native_pages):
                native_pages.append(page_text)

    return "\n".join(native_pages).strip()[:24000]


def normalize_cell(value: Any) -> str:
    return re.sub(r"\s+", " ", str(value or "").replace("\xa0", " ")).strip()


def dates_in_text(value: str) -> list[str]:
    text = normalize_cell(value)
    found: list[str] = []
    for match in DATE_PATTERNS[0].finditer(text):
        day, month, year = map(int, match.groups())
        year = year + 2000 if year < 100 else year
        try:
            found.append(date(year, month, day).isoformat())
        except ValueError:
            pass
    for match in DATE_PATTERNS[1].finditer(text):
        day, month_name, year = match.groups()
        try:
            found.append(date(int(year), MONTHS[month_name.lower()], int(day)).isoformat())
        except ValueError:
            pass
    for match in DATE_PATTERNS[2].finditer(text):
        month_name, day, year = match.groups()
        try:
            found.append(date(int(year), MONTHS[month_name.lower()], int(day)).isoformat())
        except ValueError:
            pass
    return list(dict.fromkeys(found))


PG_MIXED_GROUP_NAME = "M.Sc./LL.M./M.Com./M.Ed./M.P.Ed."
PG_MIXED_GROUP_IDS = ["msc", "llm", "mcom", "med", "mped"]
PG_COURSE_RULES = (
    (re.compile(r"\b(m\.?\s*tech\.?|master\s+of\s+technology)\b", re.I), ["mtech"], "M.Tech."),
    (re.compile(r"\b(m\.?\s*pharm\.?|master\s+of\s+pharmacy)\b", re.I), ["mpharm"], "M.Pharm."),
    (re.compile(r"\b(m\.?\s*p\.?\s*ed\.?|master\s+of\s+physical\s+education)\b", re.I), ["mped"], "M.P.Ed."),
    (re.compile(r"\b(m\.?\s*ed\.?|master\s+of\s+education)\b", re.I), ["med"], "M.Ed."),
    (re.compile(r"\b(ll\.?\s*m\.?|master\s+of\s*laws)\b", re.I), ["llm"], "LL.M."),
    (re.compile(r"\b(m\.?\s*com\.?|master\s+of\s+commerce)\b", re.I), ["mcom"], "M.Com."),
    (re.compile(r"\b(m\.?\s*c\.?\s*a\.?|master\s+of\s+computer\s+applications)\b", re.I), ["mca"], "MCA"),
    (re.compile(r"\b(m\.?\s*b\.?\s*a\.?|master\s+of\s+business\s+administration)\b", re.I), ["mba"], "MBA"),
    (re.compile(r"\b(m\.?\s*sc\.?|master\s+of\s*science)\b", re.I), ["msc"], "M.Sc."),
    (re.compile(r"\b(m\.?\s*a\.?|master\s+of\s*arts)\b", re.I), ["ma"], "M.A."),
)


def _is_mixed_pg_heading(value: str) -> bool:
    text = normalize_cell(value)
    patterns = (
        r"\bM\.?\s*Sc\.?",
        r"\bLL\.?\s*M\.?",
        r"\bM\.?\s*Com\.?",
        r"\bM\.?\s*Ed\.?",
        r"\bM\.?\s*P\.?\s*Ed\.?",
    )
    return all(re.search(pattern, text, re.I) for pattern in patterns)


def course_scope(value: str, context: str = "") -> tuple[list[str], str] | None:
    text = normalize_cell(value)
    table_context = normalize_cell(context)

    # Anthropology is explicitly shared by the M.Sc. and M.A. cohort.
    if re.search(r"\banthropology\b", text, re.I) and re.search(
        r"(?:m\.?\s*sc\.?\s*/\s*m\.?\s*a\.?|msc\s*/\s*ma|m\.?\s*a\.?\s*/\s*m\.?\s*sc\.?)",
        text,
        re.I,
    ):
        return ["msc", "ma"], "M.Sc./M.A. Anthropology"

    if _is_mixed_pg_heading(text):
        return PG_MIXED_GROUP_IDS.copy(), PG_MIXED_GROUP_NAME

    if _is_mixed_pg_heading(table_context):
        # Explicit programme labels in the row are the strongest evidence.
        for pattern, ids, name in PG_COURSE_RULES:
            if pattern.search(text):
                return list(ids), name
        # Verified M.Sc. subject names used by the official mixed PG table.
        if re.search(
            r"\b(?:biotechnology|botany|chemistry|computer\s*science|geology|"
            r"mathematics?|microbiology|physics|statistics?|zoology|biochemistry|"
            r"forestry|horticulture|remote\s*sensing|seed\s*science|environmental\s*science|"
            r"agriculture\s*extension|yogic\s*science)\b",
            text,
            re.I,
        ):
            return ["msc"], "M.Sc."
        if re.search(r"\b(?:accounting|commerce|business\s*law|financial\s*management)\b", text, re.I):
            return ["mcom"], "M.Com."
        if re.search(r"\b(?:constitutional\s*law|criminal\s*law|jurisprudence)\b", text, re.I):
            return ["llm"], "LL.M."
        if re.search(r"\b(?:teacher\s*education|education\s*research|pedagogy)\b", text, re.I):
            return ["med"], "M.Ed."
        if re.search(r"\b(?:physical\s*education|sports\s*science|sports\s*training)\b", text, re.I):
            return ["mped"], "M.P.Ed."
        return None

    # Unsupported postgraduate programmes remain fail-closed before subject
    # names such as Botany or Microbiology can match an undergraduate rule.
    if re.search(
        r"\b(?:ba\s*llb|b\.?\s*a\.?\s*ll\.?\s*b\.?|b\.?\s*d\.?\s*s\.?|m\.?\s*d\.?\s*s\.?|ph\.?d|postgraduate|pg)\b",
        text,
        re.I,
    ):
        return None

    for pattern, ids, name in PG_COURSE_RULES:
        if pattern.search(text):
            return list(ids), name

    # Subject rows inherit a single-programme page heading, such as "M.Sc.
    # Third Semester". Mixed-programme headings are deliberately handled above.
    if table_context:
        for pattern, ids, name in PG_COURSE_RULES:
            if pattern.search(table_context):
                return list(ids), name

    if re.search(r"\bB\.?\s*A\.?\s*[-/]?\s*B\.?\s*Ed\.?\b", text, re.I):
        return ["ba_bed"], "B.A.-B.Ed. Integrated"
    if re.search(r"\bB\.?\s*Sc\.?\s*[-/]?\s*B\.?\s*Ed\.?\b", text, re.I):
        return ["bsc_bed"], "B.Sc.-B.Ed. Integrated"
    if re.search(r"\bB\.?\s*Com\.?\s*[-/]?\s*B\.?\s*Ed\.?\b", text, re.I):
        return ["bcom_bed"], "B.Com.-B.Ed. Integrated"

    # Only interpret branch abbreviations as B.Tech. when the programme itself
    # is explicitly named. Bare "(CSE/IT)" also appears in BCA/B.Sc. IT sheets.
    if re.search(r"\b(?:b\.?\s*tech\.?|bachelor\s+of\s+technology)\b", text, re.I):
        for pattern, ids, name in BTECH_BRANCH_RULES:
            if pattern.search(text):
                return list(ids), name
    # A shared BBA / Integrated MBA paper includes BBA students; Integrated MBA
    # is not a CampusOne course, so route only the supported BBA cohort.
    if re.search(r"\bB\.?\s*B\.?\s*A\.?\s*/\s*Integrated\s+M\.?\s*B\.?\s*A\.?\b", text, re.I):
        return ["bba"], "BBA (shared BBA / Integrated MBA paper)"
    # B.Sc. CS and B.Sc. IT share some papers, but B.Sc. IT is not in the
    # verified CampusOne catalogue. Do not silently send those rows to B.Sc. CS.
    if re.search(r"\bB\.?\s*Sc\.?\s*\(?\s*CS\s*\)?\s*/\s*B\.?\s*Sc\.?\s*\(?\s*IT\s*\)?\b", text, re.I):
        return None
    has_generic_btech = re.search(
        r"\b(?:b\.?\s*tech\.?|bachelor\s+of\s+technology)(?=\s|$|[.,;:])",
        text, re.I,
    )
    has_other_undergraduate_programme = re.search(
        r"\b(?:b\.?\s*(?:sc|a|com|ed|pharm|h\.?m|p\.?ed|lib|ca)\.?|b\.?\s*b\.?\s*a\.?|m\.?\s*ed\.?)\b",
        text, re.I,
    )
    if has_generic_btech and has_other_undergraduate_programme:
        return None
    for pattern, ids, name in COURSE_RULES:
        if pattern.search(text):
            return list(ids), name
    if re.search(r"\b(b\.?\s*sc\.?|bsc|bachelor\s+of\s+science)\b", text, re.I):
        return BSC_COURSES.copy(), "All B.Sc. programmes"
    if re.search(r"\b(b\.?\s*a\.?|ba|bachelor\s+of\s*arts)\b", text, re.I):
        return ["ba_hons"], "B.A."
    return None


def semester_from_text(value: str) -> int | None:
    roman = {"i": 1, "ii": 2, "iii": 3, "iv": 4, "v": 5, "vi": 6, "vii": 7, "viii": 8}
    ordinals = {
        "first": 1, "1st": 1, "second": 2, "2nd": 2, "third": 3, "3rd": 3,
        "fourth": 4, "4th": 4, "fifth": 5, "5th": 5, "sixth": 6, "6th": 6,
        "seventh": 7, "7th": 7, "eighth": 8, "8th": 8,
    }
    # Both "Semester III" and university PDF labels such as "BA-III Sem"
    # are common. Support the value before or after the word Sem/Semester.
    patterns = (
        r"\b(?:semester|sem\.?)\s*(1[0-2]|[1-9]|i{1,3}|iv|v|vi|vii|viii|first|second|third|fourth|fifth|sixth|seventh|eighth|1st|2nd|3rd|4th|5th|6th|7th|8th)\b",
        r"\b(1[0-2]|[1-9]|i{1,3}|iv|v|vi|vii|viii|first|second|third|fourth|fifth|sixth|seventh|eighth|1st|2nd|3rd|4th|5th|6th|7th|8th)\s*(?:semester|sem\.?)\b",
    )
    for pattern in patterns:
        match = re.search(pattern, value, re.I)
        if match:
            raw = match.group(1).lower()
            if raw.isdigit():
                return int(raw)
            if raw in roman:
                return roman[raw]
            return ordinals.get(raw)
    return None


def audience_for(course_ids: list[str] | None, semester: int | None, all_courses: bool = False) -> dict:
    if all_courses:
        return {
            "isEntireUniversity": False, "allCampuses": True, "campuses": [],
            "allCourses": True, "courseIds": [],
            "allSemesters": semester is None, "semesters": [] if semester is None else [semester],
            "allSections": True, "sections": [],
        }
    if not course_ids:
        return {"isEntireUniversity": True}
    return {
        "isEntireUniversity": False, "allCampuses": True, "campuses": [],
        "allCourses": False, "courseIds": course_ids,
        "allSemesters": semester is None, "semesters": [] if semester is None else [semester],
        "allSections": True, "sections": [],
    }


def event_type_for(document_title: str, row_text: str) -> str:
    source = (document_title + " " + row_text).lower()
    if any(word in source for word in (
        "holiday", "university closed", "gazetted holiday", "public holiday",
        "winter break", "summer break", "semester break", "vacation",
    )):
        return "HOLIDAY"
    if any(word in source for word in ("date sheet", "datesheet", "examination schedule", "exam schedule", "main examination")):
        return "EXAM"
    if any(word in source for word in ("last date", "deadline", "submission", "registration", "admission")):
        return "DEADLINE"
    return "ACADEMIC_ACTIVITY"


def _event_payload(source_document_key, source_url, source_page_url, source_hash,
                   event_date, title, description, event_type, course_ids, course_name, semester,
                   all_courses: bool = False, supersedes_date: str | None = None):
    title = normalize_cell(title)
    description = normalize_cell(description)
    if not title or title in {"-", "—", "–", "NA", "N/A"}:
        return None
    if event_type == "EXAM" and not course_ids and not all_courses:
        return None
    ids = course_ids or []
    identity = "|".join((source_document_key, event_date, event_type, title.casefold(), ",".join(ids), str(semester or ""), str(all_courses)))
    return {
        "source_key": hashlib.sha256(identity.encode("utf-8")).hexdigest(),
        "source_document_key": source_document_key,
        "title": title[:240],
        "description": description[:3000],
        "event_date": event_date,
        # Present only on revised timetables that explicitly label a prior date.
        # The SQL publish RPC uses this to remove the superseded exam event atomically.
        "supersedes_date": supersedes_date,
        "event_type": event_type,
        "audience": audience_for(ids or None, semester, all_courses=all_courses),
        "course_code": ids[0] if len(ids) == 1 else "",
        "course_name": course_name,
        "semester": semester,
        "source_url": source_url,
        "source_page_url": source_page_url,
        "source_hash": source_hash,
        "confidence": 0.92 if ids or all_courses or event_type == "HOLIDAY" else 0.82,
        "is_official": True,
    }


def btech_branch_scope(value: str) -> tuple[list[str], str] | None:
    text = normalize_cell(value)
    for pattern, ids, name in BTECH_BRANCH_RULES:
        if pattern.search(text):
            return list(ids), name
    return None


def _is_day_label(value: str) -> bool:
    return bool(re.fullmatch(
        r"(?:Monday|Tuesday|Wednesday|Thursday|Friday|Saturday|Sunday)",
        normalize_cell(value), re.I,
    ))


def parse_tables_to_events(tables, document_title, source_document_key, source_url,
                           source_page_url, source_hash, page_text="", table_contexts=None) -> list[dict]:
    events: list[dict] = []
    # Do not derive a single course from an entire mixed-programme PDF page.
    document_scope = course_scope(document_title)
    document_semester = semester_from_text(document_title)
    # A stray mention of "holiday" in a date-sheet footer must not turn exam rows
    # into holiday events. Use only the document title/source URL as document type evidence.
    holiday_document = "holiday" in document_title.lower() or "holiday" in str(source_url).lower()

    for table_index, table in enumerate(tables):
        if not table:
            continue
        table_context = normalize_cell(
            table_contexts[table_index]
            if table_contexts is not None and table_index < len(table_contexts)
            else ""
        )
        table_scope = course_scope(table_context)
        table_semester = semester_from_text(table_context)
        table_has_unmapped_postgraduate_programme = bool(re.search(
            r"\b(m\.?\s*(?:sc|a|com|tech|ca|pharm)|mba|mca|ph\.?d|postgraduate|pg)\b",
            table_context, re.I,
        )) and table_scope is None

        rows = [[normalize_cell(cell) for cell in (row or [])] for row in table]
        # Revised HNBGU schedules explicitly label the old date column. Keep it
        # as supersession metadata, never as a second exam date.
        previous_date_columns = {
            index
            for header_row in rows[:5]
            for index, cell in enumerate(header_row)
            if re.search(r"\bprevious\s+date\b", cell, re.I)
        }
        column_scopes = {}
        column_contexts = {}
        for header_row in rows[:5]:
            candidates = {
                i: course_scope(cell)
                for i, cell in enumerate(header_row)
                if cell and course_scope(cell)
            }
            if candidates:
                column_scopes = {i: scope for i, scope in candidates.items() if scope is not None}
                column_contexts = {
                    i: cell for i, cell in enumerate(header_row) if i in column_scopes
                }
                break

        current_date = None
        for row in rows:
            date_cells = [
                (i, parsed)
                for i, cell in enumerate(row)
                for parsed in dates_in_text(cell)
            ]
            first_date = next((parsed for index, parsed in date_cells if index == 0), None)
            previous_date = next(
                (parsed for index, parsed in date_cells if index in previous_date_columns),
                None,
            )
            if first_date:
                current_date = first_date
                effective_date = first_date
            elif not date_cells and current_date and any(row):
                # PDF tables frequently merge the date cell across multiple paper rows.
                effective_date = current_date
            else:
                effective_date = None

            if effective_date:
                row_text = normalize_cell(" ".join(row))
                all_courses = bool(re.search(r"\ball\s+courses\b", row_text, re.I))
                kind = event_type_for(document_title, row_text)
                for col, cell in enumerate(row):
                    if col == 0 or not cell or _is_day_label(cell):
                        continue
                    header_scope = column_scopes.get(col)
                    cell_scope = course_scope(cell, table_context or (header_scope[1] if header_scope else ""))
                    base_scope = table_scope or document_scope
                    if base_scope and base_scope[1] == "All B.Tech. programmes":
                        scope = btech_branch_scope(cell) or base_scope
                    elif header_scope:
                        # Preserve the full B.Sc. cohort for shared/elective papers,
                        # but narrow combined PG columns to the programme identified
                        # by the paper row.
                        if header_scope[1] == PG_MIXED_GROUP_NAME and cell_scope:
                            scope = cell_scope
                        else:
                            scope = header_scope
                    else:
                        scope = cell_scope or table_scope or document_scope
                    course_ids, course_name = scope if scope else ([], "")
                    if all_courses:
                        course_ids, course_name = [], "All Courses"
                    if table_has_unmapped_postgraduate_programme and not scope and not all_courses and not holiday_document:
                        continue
                    mixed_pg = (
                        (header_scope is not None and header_scope[1] == PG_MIXED_GROUP_NAME)
                        or (table_scope is not None and table_scope[1] == PG_MIXED_GROUP_NAME)
                        or (document_scope is not None and document_scope[1] == PG_MIXED_GROUP_NAME)
                    )
                    if mixed_pg and not cell_scope:
                        continue
                    if holiday_document:
                        kind = "HOLIDAY"
                        holiday_scope = scope or document_scope
                        course_ids, course_name = holiday_scope if holiday_scope else ([], "HNBGU")
                        all_courses = False
                    if kind == "EXAM" and not course_ids and not all_courses:
                        continue
                    semester = (
                        semester_from_text(
                            table_context + " " + column_contexts.get(col, "") + " " + cell + " " + document_title
                        )
                        or table_semester
                        or document_semester
                    )
                    subjects = [
                        normalize_cell(part)
                        for part in re.split(r"[\n\r]+", str(cell or ""))
                        if normalize_cell(part)
                    ]
                    for subject in subjects:
                        if (
                            dates_in_text(subject)
                            or subject in {"-", "—", "–"}
                            or _is_day_label(subject)
                            or re.match(r"^(?:time|date|day|paper)\b", subject, re.I)
                            or subject.casefold() == "all courses"
                        ):
                            continue
                        title = f"Exam · {subject}" if kind == "EXAM" else subject
                        event = _event_payload(
                            source_document_key, source_url, source_page_url, source_hash,
                            effective_date, title,
                            f"{course_name or 'HNBGU'}{f' · Semester {semester}' if semester else ''}",
                            kind, course_ids, course_name, semester,
                            all_courses=all_courses, supersedes_date=previous_date,
                        )
                        if event:
                            events.append(event)
                continue

            # Alternate orientation: dates are column headers, paper names are row labels.
            if not date_cells:
                continue
            row_text = normalize_cell(" ".join(row))
            all_courses = bool(re.search(r"\ball\s+courses\b", row_text, re.I))
            row_scope = course_scope(
                row_text,
                table_context or " ".join(column_contexts.values()),
            )
            kind = event_type_for(document_title, row_text)
            for col, parsed_date in date_cells:
                header_scope = column_scopes.get(col)
                base_scope = table_scope or document_scope
                if base_scope and base_scope[1] == "All B.Tech. programmes":
                    scope = btech_branch_scope(row_text) or base_scope
                elif header_scope:
                    if (
                        len(header_scope[0]) > 1
                        and row_scope
                        and header_scope[1] == PG_MIXED_GROUP_NAME
                    ):
                        scope = row_scope
                    elif len(header_scope[0]) > 1 and row_scope and len(row_scope[0]) == 1:
                        scope = row_scope
                    else:
                        scope = header_scope
                else:
                    scope = row_scope or table_scope or document_scope
                course_ids, course_name = scope if scope else ([], "")
                if all_courses:
                    course_ids, course_name = [], "All Courses"
                if table_has_unmapped_postgraduate_programme and not scope and not all_courses and not holiday_document:
                    continue
                mixed_pg = (
                    (table_scope is not None and table_scope[1] == PG_MIXED_GROUP_NAME)
                    or (document_scope is not None and document_scope[1] == PG_MIXED_GROUP_NAME)
                    or (header_scope is not None and header_scope[1] == PG_MIXED_GROUP_NAME)
                )
                if mixed_pg and not row_scope:
                    continue
                if holiday_document:
                    kind = "HOLIDAY"
                    holiday_scope = scope or document_scope
                    course_ids, course_name = holiday_scope if holiday_scope else ([], "HNBGU")
                    all_courses = False
                if kind == "EXAM" and not course_ids and not all_courses:
                    continue
                labels = [
                    cell for i, cell in enumerate(row)
                    if i != col and cell and not dates_in_text(cell)
                    and cell not in {"-", "—", "–"} and not _is_day_label(cell)
                ]
                label = normalize_cell(" · ".join(labels))
                if not label:
                    continue
                semester = (
                    semester_from_text(table_context + " " + row_text)
                    or table_semester
                    or document_semester
                )
                range_dates = dates_in_text(row[col]) if col < len(row) else [parsed_date]
                range_index = range_dates.index(parsed_date) if parsed_date in range_dates else 0
                if len(range_dates) > 1:
                    label = f"{label} · {'starts' if range_index == 0 else 'ends'}"
                title = f"Exam · {label}" if kind == "EXAM" else label
                event = _event_payload(
                    source_document_key, source_url, source_page_url, source_hash,
                    parsed_date, title,
                    f"{course_name or 'HNBGU'}{f' · Semester {semester}' if semester else ''}",
                    kind, course_ids, course_name, semester,
                    all_courses=all_courses,
                )
                if event:
                    events.append(event)

    unique = {event["source_key"]: event for event in events}
    return list(unique.values())


def _table_section_context(page, table_top: float) -> str:
    """Find the nearest programme/semester heading immediately above a PDF table."""
    try:
        lines = page.extract_text_lines(layout=True)
    except Exception:
        return ""
    candidates = []
    for line in lines or []:
        text = normalize_cell(line.get("text", ""))
        if not text or semester_from_text(text) is None:
            continue
        try:
            bottom = float(line.get("bottom", line.get("top", 0)))
        except (TypeError, ValueError):
            continue
        if bottom <= table_top:
            candidates.append((bottom, text))
    return max(candidates, key=lambda item: item[0])[1] if candidates else ""


def extract_academic_events(pdf_bytes: bytes, document_title: str, source_document_key: str,
                            source_url: str, source_page_url: str, max_pages: int = 80) -> list[dict]:
    if not pdf_bytes:
        return []
    try:
        import pdfplumber
    except ImportError as exc:
        raise RuntimeError("pdfplumber is required for official PDF table extraction") from exc
    digest = hashlib.sha256(pdf_bytes).hexdigest()
    tables, table_contexts, page_texts = [], [], []
    with pdfplumber.open(io.BytesIO(pdf_bytes)) as pdf:
        for page in pdf.pages[:max_pages]:
            try:
                page_texts.append(page.extract_text(layout=True) or "")
            except Exception:
                page_texts.append("")
            page_tables = []
            page_contexts = []
            try:
                table_objects = page.find_tables()
                for table_object in table_objects:
                    try:
                        table = table_object.extract()
                    except Exception:
                        continue
                    if table:
                        page_tables.append(table)
                        page_contexts.append(_table_section_context(page, table_object.bbox[1]))
            except Exception:
                page_tables = []
                page_contexts = []
            if not page_tables:
                try:
                    page_tables = [table for table in (page.extract_tables() or []) if table]
                    page_contexts = [""] * len(page_tables)
                except Exception:
                    page_tables = []
                    page_contexts = []
            tables.extend(page_tables)
            table_contexts.extend(page_contexts)
    return parse_tables_to_events(
        tables, document_title, source_document_key, source_url, source_page_url,
        digest, "\n".join(page_texts), table_contexts=table_contexts,
    )
