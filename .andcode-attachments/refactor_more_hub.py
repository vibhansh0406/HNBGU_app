#!/usr/bin/env python3
"""Phase 4: turn the early-return `MoreHubScreen` chain into an animated navigation host.

Run from the CampusOne/ directory (the one containing app/):

    python3 refactor_more_hub.py --dry-run     # report only
    python3 refactor_more_hub.py               # apply

What it does (all or nothing; nothing is written if any check fails):
  1. In StudyAndCampusScreens.kt renames the original function to
         internal fun MoreHubBody(activeScreen: MoreSubScreen, navigateTo: (MoreSubScreen) -> Unit, ...)
     removes its local `activeScreen` state, the deepLink / focusPostId effects and the BackHandler,
     and rewrites every `activeScreen = X` into `navigateTo(X)`.
  2. Makes `screenParent` internal.
  3. Writes ui/screens/MoreHubHost.kt with the public MoreHubScreen(...) (ORIGINAL signature),
     which owns the navigation state, deep links, back handling and the AnimatedContent transition.
"""
import argparse
import difflib
import pathlib
import re
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[2] / "common"))
from ktscan import balanced, expr_end, find_matching  # noqa: E402

REL = "app/src/main/java/in/campusone/app/ui/screens"
REMOVED_PARAMS = ["deepLink", "onDeepLinkConsumed", "focusPostId", "onFocusPostConsumed"]


def fail(msg):
    print(f"ERROR: {msg}", file=sys.stderr)
    sys.exit(1)


def split_params(text):
    """Split a parameter list on top-level commas (angle brackets are not tracked; MoreHubScreen has none)."""
    from ktscan import skip_trivia

    parts, depth, cur, j = [], 0, [], 0
    while j < len(text):
        k = skip_trivia(text, j)
        if k != j:
            cur.append(text[j:k])
            j = k
            continue
        c = text[j]
        if c in "({[":
            depth += 1
        elif c in ")}]":
            depth -= 1
        if c == "," and depth == 0:
            parts.append("".join(cur))
            cur = []
        else:
            cur.append(c)
        j += 1
    if "".join(cur).strip():
        parts.append("".join(cur))
    return parts


def remove_block(text, start_regex, label):
    m = re.search(start_regex, text)
    if not m:
        fail(f"could not find {label}")
    brace = text.index("{", m.start())
    # the opening brace must be the one that ends the call header, not a lambda param default
    end = find_matching(text, brace) + 1
    # swallow the line's leading indent and one trailing newline
    s = m.start() + 1  # the regex starts with the preceding newline; keep it
    e = end
    if text[e : e + 1] == "\n":
        e += 1
    # also remove one following blank line to avoid double gaps
    if text[e : e + 1] == "\n":
        e += 1
    return text[:s] + text[e:]


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".", help="path to the CampusOne/ directory")
    ap.add_argument("--dry-run", action="store_true")
    args = ap.parse_args()

    screens = pathlib.Path(args.root) / REL
    src_path = screens / "StudyAndCampusScreens.kt"
    host_path = screens / "MoreHubHost.kt"
    if not src_path.exists():
        fail(f"{src_path} not found (run from CampusOne/ or pass --root)")
    if host_path.exists():
        fail("MoreHubHost.kt already exists; refactor appears to be done already")

    text = src_path.read_text(encoding="utf-8")
    if not balanced(text):
        fail("source file is not brace-balanced before refactor; fix that first")
    if "internal fun MoreHubBody" in text:
        fail("MoreHubBody already present")

    # ---- locate the function (with its annotations) ----------------------------------
    sig = re.search(r"((?:@[A-Za-z]+\([^\n]*\)\n|@Composable\n)+)fun MoreHubScreen\(", text)
    if not sig:
        fail("could not find `fun MoreHubScreen(` with its annotations")
    annotations = sig.group(1)
    fn_start = sig.start()
    paren_open = sig.end() - 1
    paren_close = find_matching(text, paren_open)
    params_text = text[paren_open + 1 : paren_close]
    body_open = text.index("{", paren_close)
    body_close = find_matching(text, body_open)
    fn_end = body_close + 1
    body = text[body_open : body_close + 1]

    # ---- parameters ----------------------------------------------------------------
    params = [p for p in split_params(params_text) if p.strip()]
    names = [p.strip().split(":")[0].strip() for p in params]
    for r in REMOVED_PARAMS:
        if r not in names:
            fail(f"expected parameter {r!r} not found; the file differs from what this script expects")
    kept = [p for p, n in zip(params, names) if n not in REMOVED_PARAMS]
    kept_names = [n for n in names if n not in REMOVED_PARAMS]

    # ---- rewrite the body ------------------------------------------------------------
    b = body
    decl = re.search(r"\n[ \t]*var activeScreen by rememberSaveable \{ mutableStateOf\(MoreSubScreen\.HUB\) \}", b)
    if not decl:
        fail("local `var activeScreen by rememberSaveable ...` not found")
    b = b[: decl.start()] + b[decl.end():]
    b = remove_block(b, r"\n[ \t]*LaunchedEffect\(deepLink\) \{", "LaunchedEffect(deepLink)")
    b = remove_block(b, r"\n[ \t]*LaunchedEffect\(focusPostId\) \{", "LaunchedEffect(focusPostId)")
    b = remove_block(
        b, r"\n[ \t]*BackHandler\(enabled = activeScreen != MoreSubScreen\.HUB\) \{", "BackHandler"
    )

    # activeScreen = EXPR  ->  navigateTo(EXPR)   (assignments only; == != <= >= are untouched)
    pat = re.compile(r"\bactiveScreen\s*=(?!=)")
    spans = []
    for m in pat.finditer(b):
        before = b[: m.start()].rstrip()
        if before.endswith(("(", ",")):
            fail(f"`activeScreen =` looks like a named argument near: {b[m.start()-40:m.end()+40]!r}")
        s = m.end()
        while b[s] in " \t":
            s += 1
        e = expr_end(b, s)
        spans.append((m.start(), s, e))
    if not spans:
        fail("no `activeScreen = ...` assignments found; unexpected")
    for start, s, e in reversed(spans):
        b = b[:start] + "navigateTo(" + b[s:e] + ")" + b[e:]

    for r in REMOVED_PARAMS:
        if re.search(rf"\b{r}\b", b):
            fail(f"{r!r} is still referenced inside the body; cannot drop it from MoreHubBody")
    if re.search(r"\bactiveScreen\s*=(?!=)", b):
        fail("an `activeScreen =` assignment survived")
    if not balanced(b):
        fail("rewritten body is not balanced")

    def fmt(plist):
        return ",\n".join("    " + p.strip() for p in plist)

    body_sig_params = (
        "    activeScreen: MoreSubScreen,\n"
        "    navigateTo: (MoreSubScreen) -> Unit,\n" + fmt(kept)
    )
    new_body_fn = f"{annotations}internal fun MoreHubBody(\n{body_sig_params}\n) {b}"
    new_text = text[:fn_start] + new_body_fn + text[fn_end:]

    # screenParent: private -> internal
    if "private val screenParent" in new_text:
        new_text = new_text.replace("private val screenParent", "internal val screenParent", 1)
    elif "internal val screenParent" not in new_text:
        fail("`screenParent` declaration not found")
    if not balanced(new_text):
        fail("patched StudyAndCampusScreens.kt is not balanced")

    # ---- host file -------------------------------------------------------------------
    imports = [ln for ln in text.splitlines() if ln.startswith("import ")]
    extra = [
        "import androidx.compose.animation.AnimatedContent",
        "import androidx.compose.runtime.LaunchedEffect",
        "import androidx.compose.runtime.saveable.rememberSaveable",
        "import androidx.compose.runtime.getValue",
        "import androidx.compose.runtime.mutableStateOf",
        "import androidx.compose.runtime.setValue",
        "import androidx.activity.compose.BackHandler",
        "import `in`.campusone.app.ui.motion.sharedAxisX",
    ]
    seen, merged = set(), []
    for ln in imports + extra:
        if ln not in seen:
            seen.add(ln)
            merged.append(ln)
    merged.sort()

    call_args = ",\n".join(
        [f"            {n} = {n}" for n in kept_names]
    )
    host = f'''package `in`.campusone.app.ui.screens

{chr(10).join(merged)}

/**
 * Navigation host for the "More" tab. GENERATED by phase4/tools/refactor_more_hub.py.
 *
 * It owns [activeScreen], deep links and back handling, and animates between sub-screens with a
 * shared-axis transition. The screens themselves live in [MoreHubBody] (StudyAndCampusScreens.kt),
 * which now receives the current screen and a `navigateTo` callback instead of owning the state.
 *
 * Direction rule: going to the hub, or to a screen's parent, is "back"; everything else is "forward".
 */
{annotations}fun MoreHubScreen(
{fmt(params)}
) {{
    var activeScreen by rememberSaveable {{ mutableStateOf(MoreSubScreen.HUB) }}

    LaunchedEffect(deepLink) {{
        if (deepLink != null) {{
            activeScreen = deepLink
            onDeepLinkConsumed()
        }}
    }}

    LaunchedEffect(focusPostId) {{
        if (focusPostId != null) {{
            activeScreen = MoreSubScreen.COMMUNITY
            communityViewModel.openPost(focusPostId)
            onFocusPostConsumed()
        }}
    }}

    // [BACK-HANDLER:start]
    BackHandler(enabled = activeScreen != MoreSubScreen.HUB) {{
        activeScreen = screenParent[activeScreen] ?: MoreSubScreen.HUB
    }}
    // [BACK-HANDLER:end]

    AnimatedContent(
        targetState = activeScreen,
        transitionSpec = sharedAxisX {{ from, to ->
            to != MoreSubScreen.HUB && screenParent[from] != to
        }},
        label = "moreHub"
    ) {{ screen ->
        MoreHubBody(
            activeScreen = screen,
            navigateTo = {{ activeScreen = it }},
{call_args}
        )
    }}
}}
'''
    if not balanced(host):
        fail("generated host is not balanced")

    # ---- report / write --------------------------------------------------------------
    print(f"assignments rewritten : {len(spans)}")
    print(f"params kept in body   : {len(kept_names)} (dropped {', '.join(REMOVED_PARAMS)})")
    print(f"host file             : {host_path.relative_to(args.root)}")
    if args.dry_run:
        diff = difflib.unified_diff(
            text.splitlines(), new_text.splitlines(), "a/StudyAndCampusScreens.kt", "b/StudyAndCampusScreens.kt", lineterm="", n=1
        )
        print("\n".join(list(diff)[:120]))
        print("\n(dry run: nothing written)")
        return
    src_path.write_text(new_text, encoding="utf-8")
    host_path.write_text(host, encoding="utf-8")
    print("done. Now build and run the Phase 4 test list in AGENT_GUIDE_P4-6.md")


if __name__ == "__main__":
    main()
