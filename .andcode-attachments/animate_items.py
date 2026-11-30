#!/usr/bin/env python3
"""Phase 5.1: placement/insert/remove motion for every LazyColumn data list.

Wraps the body of `items(list, key = { ... }) { x -> BODY }` in `Box(Modifier.animateItem()) { BODY }`
for lists that live directly inside a LazyColumn (chip rows in LazyRow/grids are skipped, and so are
lists without a stable `key`). Run from CampusOne/:

    python3 animate_items.py --dry-run
    python3 animate_items.py
"""
import argparse
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2] / "common"))
from ktscan import balanced, find_matching  # noqa: E402

REL = "app/src/main/java/in/campusone/app/ui"
CONTAINERS = r"\b(LazyColumn|LazyRow|LazyVerticalGrid|LazyHorizontalGrid|LazyVerticalStaggeredGrid)\("


def lazy_spans(text):
    spans = []
    for m in re.finditer(CONTAINERS, text):
        open_p = m.end() - 1
        close_p = find_matching(text, open_p)
        k = close_p + 1
        while k < len(text) and text[k] in " \t\r\n":
            k += 1
        if k < len(text) and text[k] == "{":
            spans.append((m.group(1), k, find_matching(text, k)))
    return spans


def process(path, apply):
    text = path.read_text(encoding="utf-8")
    if not balanced(text):
        return None, [("SKIP-FILE", 0, "file not balanced before edit")]
    spans = lazy_spans(text)
    edits, report = [], []
    for m in re.finditer(r"(?<![A-Za-z_.])items\(", text):
        pos = m.start()
        line = text.count("\n", 0, pos) + 1
        open_p = m.end() - 1
        close_p = find_matching(text, open_p)
        args = text[open_p + 1 : close_p]
        if not re.search(r"\bkey\s*=", args):
            report.append(("skip", line, "no key"))
            continue
        inner = [s for s in spans if s[1] < pos < s[2]]
        if not inner:
            report.append(("skip", line, "not inside a Lazy* container"))
            continue
        kind = max(inner, key=lambda s: s[1])[0]
        if kind != "LazyColumn":
            report.append(("skip", line, f"inside {kind}"))
            continue
        k = close_p + 1
        while text[k] in " \t\r\n":
            k += 1
        if text[k] != "{":
            report.append(("skip", line, "no trailing lambda"))
            continue
        lam_open, lam_close = k, find_matching(text, k)
        lam = text[lam_open + 1 : lam_close]
        if "animateItem" in lam:
            report.append(("skip", line, "already animated"))
            continue
        hdr = re.match(r"\s*([A-Za-z_][A-Za-z0-9_]*)\s*->", lam)
        body_start = lam_open + 1 + (hdr.end() if hdr else 0)
        edits.append((body_start, lam_close, line))
        report.append(("wrap", line, ""))
    if not edits:
        return text, report
    out = text
    lines = text.splitlines()
    for body_start, lam_close, line in sorted(edits, reverse=True):
        src_line = lines[line - 1]
        pad = " " * (len(src_line) - len(src_line.lstrip()) + 4)
        ws = lam_close
        while out[ws - 1] in " \t":
            ws -= 1
        if out[ws - 1] == "\n":
            out = out[:ws] + pad + "}\n" + out[ws:]
        else:
            out = out[:lam_close] + "\n" + pad + "}\n" + out[lam_close:]
        out = out[:body_start] + f"\n{pad}Box(Modifier.animateItem()) {{" + out[body_start:]
    if "import androidx.compose.foundation.layout.Box\n" not in out and "import androidx.compose.foundation.layout.*" not in out:
        out = re.sub(r"(\nimport [^\n]+)", r"\nimport androidx.compose.foundation.layout.Box\1", out, count=1)
    if not balanced(out):
        return None, [("SKIP-FILE", 0, "result not balanced; file left untouched")]
    if apply:
        path.write_text(out, encoding="utf-8")
    return out, report


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args()
    base = pathlib.Path(a.root) / REL
    if not base.exists():
        sys.exit(f"{base} not found")
    wrapped = skipped = 0
    for f in sorted(base.rglob("*.kt")):
        out, rep = process(f, apply=not a.dry_run)
        for kind, line, why in rep:
            if kind == "wrap":
                wrapped += 1
                print(f"wrap  {f.relative_to(base)}:{line}")
            elif kind == "SKIP-FILE":
                print(f"!!    {f.relative_to(base)}: {why}")
            else:
                skipped += 1
                if why in ("no key", "already animated"):
                    print(f"skip  {f.relative_to(base)}:{line} ({why})")
    print(f"\nwrapped {wrapped} lists, skipped {skipped}.", "(dry run)" if a.dry_run else "")
    print("Lists reported as 'no key' need a stable key (a database id) before they can animate correctly.")


if __name__ == "__main__":
    main()
