"""Check first-run controls on the disposable, signed-out API 35 CI emulator."""
import os
import pathlib
import re
import struct
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "in.campusone.app"
OUT = pathlib.Path("app/build/reports/entry")
ROOT = pathlib.Path("app/src/main/res")


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=45)


def shell(*args):
    return adb("shell", *args).decode().strip()


def label(locale, key):
    folder = "values-hi" if locale.startswith("hi") else "values"
    file = "river.xml" if key.startswith("river_") else "strings.xml"
    return ET.parse(ROOT / folder / file).findtext(f"string[@name='{key}']")


def tree_snapshot():
    status = shell("uiautomator", "dump", "/sdcard/campusone-entry.xml")
    if "ERROR" in status:
        raise ValueError("UI not idle")
    xml = adb("exec-out", "cat", "/sdcard/campusone-entry.xml")
    return ET.fromstring(xml.strip())


def find_switch(locale, mode):
    switch = label(locale, f"river_{mode}_mode")
    sign_in = label(locale, "registration_existing_google")
    last = "no hierarchy"
    # Never sign in, dismiss consent or interact with another app.
    for attempt in range(9):
        time.sleep(1)
        try:
            tree = tree_snapshot()
        except (ET.ParseError, ValueError, subprocess.CalledProcessError) as error:
            last = type(error).__name__
            continue
        nodes = [item for item in tree.iter("node") if item.get("package") == APP]
        parent = {child: item for item in nodes for child in item}
        tags = {node.get("resource-id", "").split("/")[-1] for node in nodes}
        captions = " ".join(node.get(k, "") for node in nodes for k in ("text", "content-desc"))
        # Labels can sit on children of the clickable semantic node. Do not rely on
        # the platform combining them, or assume that all devices use the same script.
        has_google = "entry_google" in tags or sign_in in captions
        has_setup = "entry_setup" in tags or label(locale, "registration_start") in captions or label(locale, "registration_resume") in captions
        has_mode = f"entry_{mode}" in tags or switch in captions
        packages = {n.get("package", "") for n in tree.iter("node")}
        gate = label(locale, "update_required_title") in captions
        last = (f"{packages} nodes={len(nodes)} google={has_google} mode={has_mode} "
                f"setup={has_setup} stable_update_gate={gate} label={switch in captions}")
        if not nodes and attempt in (2, 5):
            # A cold emulator may lock while changing display density.
            shell("input", "keyevent", "KEYCODE_WAKEUP")
            shell("wm", "dismiss-keyguard")
            shell("am", "start", "-W", "-n", APP + "/.MainActivity")
        if not (has_google and has_mode and has_setup):
            continue
        if locale.startswith("hi") and not re.search(r"[\u0900-\u097f]", captions):
            last += " missing Hindi labels"
            continue
        for item in nodes:
            tag = item.get("resource-id", "").split("/")[-1]
            if tag != f"entry_{mode}" and switch not in item.get("content-desc", ""):
                continue
            while item.get("clickable") != "true" and item in parent:
                item = parent[item]
            if item.get("clickable") != "true" or item.get("enabled") != "true":
                continue
            bounds = tuple(map(int, re.findall(r"-?\d+", item.get("bounds", ""))))
            x1, y1, x2, y2 = bounds
            if min(x2 - x1, y2 - y1) < 95:
                raise AssertionError(f"Small theme control {bounds}")
            print(f"Found {locale} {mode} switch {bounds}, Google sign-in present")
            return str((x1 + x2) // 2), str((y1 + y2) // 2)
    raise AssertionError(f"Missing entry controls {locale} / {mode}, {last}")


def capture(name, size):
    image = adb("exec-out", "screencap", "-p")
    width, height = struct.unpack(">II", image[16:24])
    if image[:4] != b"\x89PNG" or size not in shell("wm", "size"):
        raise AssertionError(f"Unexpected display for {name} {width}x{height}")
    (OUT / f"{name}.png").write_bytes(image)
    print(f"PASS {name} {width}x{height}")


def tap_tag(tag):
    for _ in range(8):
        time.sleep(0.7)
        try:
            nodes = tree_snapshot().iter("node")
            for node in nodes:
                if node.get("package") != APP or node.get("resource-id", "").split("/")[-1] != tag:
                    continue
                if node.get("enabled") != "true":
                    continue
                x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds", "")))
                if x2 > x1 and y2 > y1:
                    shell("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
                    return
        except (ET.ParseError, ValueError, subprocess.CalledProcessError):
            pass
    raise AssertionError(f"Missing enabled control {tag}")


def wait_for_field(tag, value=None):
    for _ in range(8):
        time.sleep(0.4)
        try:
            for node in tree_snapshot().iter("node"):
                if (node.get("package") == APP
                        and node.get("resource-id", "").split("/")[-1] == tag
                        and node.get("focused") == "true"
                        and (value is None or node.get("text") == value)):
                    return
        except (ET.ParseError, ValueError, subprocess.CalledProcessError):
            pass
    raise AssertionError(f"Field {tag} did not accept input {value!r}")


def wait_for_caption(caption):
    for _ in range(8):
        time.sleep(0.7)
        try:
            tree = tree_snapshot()
            if any(caption in node.get("text", "") or caption in node.get("content-desc", "")
                   for node in tree.iter("node") if node.get("package") == APP):
                return
        except (ET.ParseError, ValueError, subprocess.CalledProcessError):
            pass
    raise AssertionError(f"Missing onboarding caption {caption}")


def dump_diagnostics(tag_name):
    safe = re.sub(r"[^a-zA-Z0-9._-]+", "-", tag_name).strip("-") or "failure"
    try:
        image = adb("exec-out", "screencap", "-p")
        if image[:4] == b"\x89PNG":
            (OUT / f"failure-{safe}.png").write_bytes(image)
    except Exception as error:
        print(f"WARN screencap failed for {safe}: {error}")
    xml_text = ""
    node_lines = []
    try:
        shell("uiautomator", "dump", "/sdcard/campusone-failure.xml")
        xml_bytes = adb("exec-out", "cat", "/sdcard/campusone-failure.xml")
        xml_text = xml_bytes.decode("utf-8", errors="replace").strip()
        (OUT / f"failure-{safe}.xml").write_text(xml_text, encoding="utf-8")
        tree = ET.fromstring(xml_text)
        for node in tree.iter("node"):
            pkg = node.get("package", "")
            rid = node.get("resource-id", "").split("/")[-1]
            txt = node.get("text", "")
            desc = node.get("content-desc", "")
            if pkg == APP or rid or txt or desc:
                node_lines.append(
                    f"pkg={pkg} id={rid} text={txt!r} desc={desc!r} "
                    f"enabled={node.get('enabled')} clickable={node.get('clickable')} "
                    f"focused={node.get('focused')} bounds={node.get('bounds')}"
                )
    except Exception as error:
        node_lines.append(f"xml_dump_error={error}")
    def safe_shell(*cmd):
        try:
            return shell(*cmd)
        except Exception as error:
            return f"error: {error}"
    activities = [
        line.strip() for line in safe_shell("dumpsys", "activity", "activities").splitlines()
        if any(k in line for k in ("topResumedActivity", "mResumedActivity", "ResumedActivity:"))
    ][:10]
    windows = [
        line.strip() for line in safe_shell("dumpsys", "window", "windows").splitlines()
        if any(k in line for k in ("mCurrentFocus=", "mFocusedApp="))
    ][:10]
    ime = [
        line.strip() for line in safe_shell("dumpsys", "input_method").splitlines()
        if any(k in line for k in ("mInputShown=", "mImeWindowVis=", "mCurFocusedWindow="))
    ][:10]
    crashes = safe_shell("logcat", "-b", "crash", "-d", "-t", "80")
    pid = safe_shell("pidof", APP)
    state_text = "\n".join([
        f"tag={safe}",
        f"pid={pid}",
        f"wm_size={safe_shell('wm', 'size')}",
        f"locales={safe_shell('cmd', 'locale', 'get-app-locales', APP)}",
        "--- activities ---",
        *activities,
        "--- windows ---",
        *windows,
        "--- ime ---",
        *ime,
        "--- app_and_labeled_nodes ---",
        *node_lines[:120],
        "--- crash_logcat ---",
        crashes,
    ])
    (OUT / f"failure-{safe}-state.txt").write_text(state_text, encoding="utf-8")
    print(f"DIAG {safe}: pid={pid} activities={activities} windows={windows} ime={ime}")
    print(f"DIAG {safe} nodes ({len(node_lines)}):")
    for line in node_lines[:40]:
        print("  " + line)
    crash_classes = re.findall(r"[\w.$]+(?:Exception|Error)\b", crashes)[-10:]
    if crash_classes:
        print(f"DIAG {safe} crash classes: {crash_classes}")


def crash_signature_count():
    try:
        out = shell("logcat", "-b", "crash", "-d")
    except Exception:
        return 0
    return out.count(APP)


def check_local_draft(edition):
    # This is a fresh, offline disposable emulator. No Google sign-in, no
    # profile creation, and no real personal details are used.
    base_crashes = crash_signature_count()
    try:
        shell("pm", "clear", APP)
        shell("wm", "size", "720x1280")
        shell("settings", "put", "system", "font_scale", "1.0")
        shell("cmd", "locale", "set-app-locales", APP, "--locales", "en-IN")
        shell("am", "start", "-W", "-n", APP + "/.MainActivity")
        tap_tag("entry_setup")
        wait_for_caption(label("en", "registration_name_title"))
        capture(f"{edition}-registration-name", "720x1280")
        def type_via_soft_keyboard(text):
            # Exact LatinIME key centers on 720x1280 density 320 (measured from API 35 CI emulator).
            # OnboardingScreen uses KeyboardCapitalization.Words, so the first letter and letter after space auto-capitalize.
            keys = {
                "q": (36, 792), "w": (108, 792), "e": (181, 792), "r": (253, 792), "t": (324, 792),
                "y": (397, 792), "u": (468, 792), "i": (540, 792), "o": (612, 792), "p": (685, 792),
                "a": (73, 904), "s": (144, 904), "d": (216, 904), "f": (289, 904), "g": (360, 904),
                "h": (432, 904), "j": (503, 904), "k": (578, 904), "l": (649, 904),
                "z": (144, 1008), "x": (216, 1008), "c": (289, 1008), "v": (361, 1008),
                "b": (432, 1008), "n": (504, 1008), "m": (576, 1008),
                " ": (360, 1120),
            }
            for ch in text:
                x, y = keys[ch.lower()]
                shell("input", "tap", str(x), str(y))
                time.sleep(0.18)

        tap_tag("registration_name")
        # Wait for LatinIME to attach and become visible before tapping soft keys.
        for _ in range(10):
            time.sleep(0.3)
            if "mInputShown=true" in shell("dumpsys", "input_method"):
                break
        time.sleep(0.5)
        type_via_soft_keyboard("Campus Test")
        time.sleep(0.4)
        wait_for_caption("Campus Test")
        if "mInputShown=true" in shell("dumpsys", "input_method"):
            shell("input", "keyevent", "KEYCODE_BACK")  # close IME if shown
        wait_for_caption("Campus Test")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "registration_campus_title"))
        capture(f"{edition}-registration-campus", "720x1280")
        shell("am", "force-stop", APP)
        shell("am", "start", "-W", "-n", APP + "/.MainActivity")
        wait_for_caption(label("en", "registration_campus_title"))
        shell("input", "keyevent", "KEYCODE_BACK")
        wait_for_caption("Campus Test")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "registration_campus_title"))
        tap_tag("registration_campus_1")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "registration_course_title"))
        tap_tag("registration_course_search")
        wait_for_field("registration_course_search")
        query = ""
        # Compose may restart the input connection when search results recompose.
        for character in "pharm":
            shell("input", "text", character)
            query += character
            wait_for_field("registration_course_search", query)
        if "mInputShown=true" in shell("dumpsys", "input_method"):
            shell("input", "keyevent", "KEYCODE_BACK")
        tap_tag("registration_course_PROG_UG_BPHARM")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "registration_year_title"))
        tap_tag("registration_year_2")
        capture(f"{edition}-registration-year", "720x1280")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "registration_semester_title"))
        tags = {n.get("resource-id", "").split("/")[-1] for n in tree_snapshot().iter("node")
                if n.get("package") == APP}
        semesters = {tag for tag in tags if re.fullmatch(r"registration_semester_\d+", tag)}
        if semesters != {"registration_semester_3", "registration_semester_4"}:
            raise AssertionError(f"Wrong options for year 2: {semesters}")
        capture(f"{edition}-registration-semester", "720x1280")
        tap_tag("registration_semester_3")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "registration_section_title"))
        tap_tag("registration_section_A")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "academic_setup_title"))
        tap_tag("academic_cohort")
        tap_tag("academic_option_COHORT_REGULATORY_STANDARD")
        tap_tag("academic_term")
        tap_tag("academic_option_2026_27_ODD")
        tap_tag("registration_continue")
        wait_for_caption(label("en", "registration_review_title"))
        for expected in ("Campus Test", "Chauras Campus", "B.Pharm", label("en", "sign_in_google")):
            wait_for_caption(expected)
        capture(f"{edition}-registration-review", "720x1280")
        # Review card scrolls on 720x1280; scroll to reveal Semester and Section below the fold.
        shell("input", "swipe", "360", "900", "360", "300", "300")
        time.sleep(0.5)
        for expected in ("Year 2", label("en", "onboarding_semester"), "3", label("en", "onboarding_section"), "A"):
            wait_for_caption(expected)
        capture(f"{edition}-registration-review-bottom", "720x1280")
        if crash_signature_count() > base_crashes:
            raise AssertionError("Detected crash log entries for in.campusone.app during registration smoke test")
        print(f"PASS {edition} offline draft, restart, back, year/semester choices and Google review")
    except Exception:
        dump_diagnostics(f"{edition}-draft")
        raise
    finally:
        # Always clear state so a failure never leaks into subsequent checks,
        # and leave the process running for the workflow's post-smoke liveness assertion.
        try:
            shell("pm", "clear", APP)
            shell("am", "start", "-W", "-n", APP + "/.MainActivity")
        except Exception as cleanup_error:
            print(f"WARN cleanup failed: {cleanup_error}")


def check(edition):
    if os.getenv("GITHUB_ACTIONS") != "true" or not adb("get-serialno").startswith(b"emulator-"):
        raise RuntimeError("Only run on the disposable CI emulator")
    OUT.mkdir(parents=True, exist_ok=True)
    shell("pm", "clear", APP)
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    shell("settings", "put", "system", "screen_off_timeout", "1200000")
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    shell("settings", "put", "system", "user_rotation", "0")
    shell("wm", "density", "320")
    cases = [("phone", "720x1280", "en-IN", "1.0")]
    if edition == "lite":
        cases += [("hindi", "720x1600", "hi-IN", "1.3"), ("tablet", "1600x2048", "en-IN", "1.0")]
    failed = []
    for name, size, locale, scale in cases:
        shell("am", "force-stop", APP)
        shell("wm", "size", size)
        shell("settings", "put", "system", "font_scale", scale)
        shell("cmd", "locale", "set-app-locales", APP, "--locales", locale)
        time.sleep(1)
        shell("am", "start", "-W", "-n", APP + "/.MainActivity")
        try:
            point = find_switch(locale, "dark")
            capture(f"{edition}-{name}-day", size)
            shell("input", "tap", *point)
            point = find_switch(locale, "light")
            capture(f"{edition}-{name}-night", size)
            shell("input", "tap", *point)
            find_switch(locale, "dark")
            print(f"PASS {edition} {locale} {scale}x light/dark/light")
        except Exception as error:
            failed.append(name)
            print(f"FAIL {edition} {name} {error}")
            dump_diagnostics(f"{edition}-{name}")
            capture(f"diagnostic-{edition}-{name}", size)
    if failed:
        raise AssertionError(f"{edition} failed: {failed}")
    check_local_draft(edition)


if __name__ == "__main__":
    check(sys.argv[1])
