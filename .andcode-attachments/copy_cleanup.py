#!/usr/bin/env python3
"""Phase 5.2: remove tracked-out ALL-CAPS eyebrow copy (sentence case instead).

 - one-line `Text("SOME LABEL", ..., letterSpacing = X.sp)` -> sentence case, letterSpacing removed
 - the fixed literals in StudyAndCampusScreens.kt (module subtitles, UPCOMING pill)
 - strings.xml: next_class_badge / ongoing_class_badge

Anything it cannot fix safely is listed at the end for a manual pass.
"""
import argparse
import pathlib
import re
import sys

REL = "app/src/main/java/in/campusone/app/ui"
ACRONYMS = {"GPA", "CGPA", "PYQ", "HNBGU", "FAQ", "ID", "CR", "CUET"}

LITERALS = {
    '"ACADEMIC WORKSPACE"': '"Academic workspace"',
    '"ACCOUNT & PREFERENCES"': '"Account and preferences"',
    '"AUTHORIZED CAMPUS OPERATIONS"': '"Campus operations"',
    'FlagshipPill("UPCOMING"': 'FlagshipPill("Upcoming"',
}


def sentence(s):
    words = s.split()
    out = []
    for i, w in enumerate(words):
        if w in ACRONYMS:
            out.append(w)
        elif i == 0:
            out.append(w.capitalize())
        else:
            out.append(w.lower())
    return " ".join(out)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    root = pathlib.Path(a.root)
    ui = root / REL
    changed = []
    pat = re.compile(r'(Text\()"([A-Z][A-Z &]{4,})"([^\n]*?)(,\s*letterSpacing\s*=\s*[0-9.]+\.sp)')
    for f in sorted(ui.rglob("*.kt")):
        t = f.read_text(encoding="utf-8")
        o = t
        t = pat.sub(lambda m: f'{m.group(1)}"{sentence(m.group(2))}"{m.group(3)}', t)
        for old, new in LITERALS.items():
            t = t.replace(old, new)
        if t != o:
            changed.append(f)
            if not a.dry_run:
                f.write_text(t, encoding="utf-8")
            print(f"edited  {f.relative_to(ui)}")

    sx = root / "app/src/main/res/values/strings.xml"
    if sx.exists():
        s = sx.read_text(encoding="utf-8")
        o = s
        s = re.sub(r'(<string name="next_class_badge">)[^<]*(</string>)', r"\1Up next\2", s)
        s = re.sub(r'(<string name="ongoing_class_badge">)[^<]*(</string>)', r"\1Ongoing now\2", s)
        if s != o:
            print("edited  res/values/strings.xml (next_class_badge, ongoing_class_badge)")
            if not a.dry_run:
                sx.write_text(s, encoding="utf-8")

    print("\nManual pass (multi-line or computed, not auto-fixed):")
    for f in sorted(ui.rglob("*.kt")):
        if f.name == "C1DesignSystem.kt":
            continue
        for i, ln in enumerate(f.read_text(encoding="utf-8").splitlines(), 1):
            if "letterSpacing" in ln or ("uppercase()" in ln and ("eyebrow" in ln or "group.uppercase" in ln)):
                print(f"  {f.relative_to(ui)}:{i}: {ln.strip()[:110]}")
    print("\nFor each: drop `.uppercase()` and `letterSpacing`, use sentence-case text, keep labelSmall/labelMedium.")
    print("(Initials like userName.take(1).uppercase() and enum/category conversions are fine.)")


if __name__ == "__main__":
    main()
