#!/usr/bin/env python3
"""Phase 5.3: move the hard-coded English in FlagshipAttendanceScreen into string resources (en + hi).

Replacements are exact-text and limited to the body of FlagshipAttendanceScreen. Each one is reported;
anything not found is listed (not fatal) so a human can finish it. Run from CampusOne/.
"""
import argparse
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2] / "common"))
from ktscan import balanced, find_matching  # noqa: E402

SRC = "app/src/main/java/in/campusone/app/ui/screens/FlagshipDesignComponents.kt"
RES_EN = "app/src/main/res/values/strings.xml"
RES_HI = "app/src/main/res/values-hi/strings.xml"
HERE = pathlib.Path(__file__).resolve().parents[1] / "res"


def S(key, *args):
    inner = ", ".join([f"R.string.{key}"] + list(args))
    return f"stringResource({inner})"


# (old, new) exact substrings, applied in this order inside FlagshipAttendanceScreen
PAIRS = [
    ('(uiState.profile.courseName.ifBlank { "Your programme" }) + " · Semester " + uiState.profile.semester',
     S("attf_course_semester", 'uiState.profile.courseName.ifBlank { stringResource(R.string.attf_programme_fallback) }', "uiState.profile.semester")),
    ('uiState.profile.courseName + " · Semester " + uiState.profile.semester',
     S("attf_course_semester", "uiState.profile.courseName", "uiState.profile.semester")),
    ('"Safe zone"', S("attf_status_safe")),
    ('"Recovery needed"', S("attf_status_recovery")),
    ('"Tracking"', S("attf_status_tracking")),
    ('"Overall attendance"', S("attf_overall")),
    ('insight.attended.toString() + " of " + insight.totalConducted + " classes attended"',
     S("attf_classes_attended", "insight.attended", "insight.totalConducted")),
    ('"Required: " + target + "%"', S("attf_required", "target")),
    ('"You can miss " + insight.classesCanMissSafely + " classes"', S("attf_can_miss", "insight.classesCanMissSafely")),
    ('"Attendance recovery required"', S("attf_recovery_required")),
    ('"Attendance position is being calculated"', S("attf_calculating")),
    ('"Your attendance is above the " + target + "% requirement."', S("attf_above_requirement", "target")),
    ('"Attend " + insight.classesMustAttendToRecover + " consecutive classes to recover to the target."',
     S("attf_attend_to_recover", "insight.classesMustAttendToRecover")),
    ('"Attendance appears here as classes are recorded."', S("attf_appears_hint")),
    ('"Target attendance"', S("attf_target")),
    ('"Attendance simulator"', S("attf_simulator")),
    ('"Adjust upcoming classes to project your standing"', S("attf_simulator_hint")),
    ('"Projected standing"', S("attf_projected")),
    ('"No classes recorded"', S("attf_no_classes")),
    ('projection.attended.toString() + " of " + projection.totalConducted + " attended"',
     S("attf_attended_of", "projection.attended", "projection.totalConducted")),
    ('"Above target"', S("attf_above_target")),
    ('"Below target"', S("attf_below_target")),
    ('"4-week rhythm"', S("attf_rhythm")),
    ('"Recorded lecture consistency over the last 28 days"', S("attf_rhythm_hint")),
    ('"Present"', S("attf_present")),
    ('"Missed"', S("attf_missed")),
    ('"No record"', S("attf_no_record")),
    ('"Cancelled"', S("attf_cancelled")),
    ('FlagshipSectionTitle("Subjects",', "FlagshipSectionTitle(" + S("attf_subjects") + ","),
    ('"No attendance records yet"', S("attf_empty_title")),
    ('"Your subjects will appear here when your academic schedule is available."', S("attf_empty_hint")),
    ('summary.attendedCount.toString() + " of " + summary.totalClasses', S("attf_count_of", "summary.attendedCount", "summary.totalClasses")),
    ('"Can miss " + subject.insight.classesCanMissSafely + " more classes"', S("attf_subject_can_miss", "subject.insight.classesCanMissSafely")),
    ('"Attend " + subject.insight.classesMustAttendToRecover + " more classes to recover"',
     S("attf_subject_must_attend", "subject.insight.classesMustAttendToRecover")),
    ('"On target"', S("attf_on_target")),
    ('"Hide"', S("attf_hide")),
    ('"View all"', S("attf_view_all")),
    ('"No attendance activity has been recorded."', S("attf_no_activity")),
]


def append_resources(res_path, snippet_path, apply):
    if not res_path.exists():
        print(f"  (skip) {res_path} not found")
        return
    xml = res_path.read_text(encoding="utf-8")
    lines = [ln for ln in snippet_path.read_text(encoding="utf-8").splitlines() if ln.strip().startswith("<string")]
    new = []
    for ln in lines:
        name = re.search(r'name="([^"]+)"', ln).group(1)
        if f'name="{name}"' not in xml:
            new.append(ln)
    if not new:
        print(f"  {res_path.name}: nothing to add")
        return
    block = "\n".join(new) + "\n"
    out = xml.replace("</resources>", block + "</resources>")
    print(f"  {res_path.parent.name}/{res_path.name}: +{len(new)} strings")
    if apply:
        res_path.write_text(out, encoding="utf-8")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    root = pathlib.Path(a.root)
    src = root / SRC
    text = src.read_text(encoding="utf-8")
    m = re.search(r"fun FlagshipAttendanceScreen\(", text)
    if not m:
        sys.exit("FlagshipAttendanceScreen not found")
    b_open = text.index("{", find_matching(text, m.end() - 1))
    b_close = find_matching(text, b_open)
    region = text[b_open : b_close + 1]

    # the page title is a two-argument call; handle it with a regex first
    title = re.compile(r'(FlagshipPageTitle\(\s*)"Attendance",\s*')
    region, n_title = title.subn(lambda mm: mm.group(1) + S("attf_title") + ",\n                    ", region)
    done, missing = [], []
    if n_title:
        done.append("page title")
    else:
        missing.append('FlagshipPageTitle("Attendance", ...)')
    for old, new in PAIRS:
        if old in region:
            region = region.replace(old, new)
            done.append(old[:60])
        else:
            missing.append(old[:80])
    out = text[:b_open] + region + text[b_close + 1 :]
    for imp in ("import androidx.compose.ui.res.stringResource", "import `in`.campusone.app.R"):
        if imp not in out:
            out = re.sub(r"(\nimport [^\n]+)", "\n" + imp + r"\1", out, count=1)
    if not balanced(out):
        sys.exit("result not balanced; nothing written")
    print(f"replaced {len(done)} strings; {len(missing)} not found")
    for mmm in missing:
        print(f"  NOT FOUND (do by hand): {mmm}")
    append_resources(root / RES_EN, HERE / "strings_attendance_en.xml", not a.dry_run)
    append_resources(root / RES_HI, HERE / "strings_attendance_hi.xml", not a.dry_run)
    if not a.dry_run:
        src.write_text(out, encoding="utf-8")
    else:
        print("(dry run: nothing written)")
    print("Build next. If a string sits inside a non-composable lambda (remember { }, derivedStateOf), hoist the stringResource call above it.")


if __name__ == "__main__":
    main()
