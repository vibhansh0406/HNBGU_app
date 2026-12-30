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


def check_local_draft(edition):
    # This is a fresh, offline disposable emulator. No Google sign-in, no
    # profile creation, and no real personal details are used.
    shell("pm", "clear", APP)
    shell("wm", "size", "720x1280")
    shell("settings", "put", "system", "font_scale", "1.0")
    shell("cmd", "locale", "set-app-locales", APP, "--locales", "en-IN")
    shell("am", "start", "-W", "-n", APP + "/.MainActivity")
    tap_tag("entry_setup")
    wait_for_caption(label("en", "registration_name_title"))
    capture(f"{edition}-registration-name", "720x1280")
    tap_tag("registration_name")
    shell("input", "text", "Campus%sTest")
    if "mInputShown=true" in shell("dumpsys", "input_method"):
        shell("input", "keyevent", "KEYCODE_BACK")  # close IME if shown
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
    tap_tag("registration_campus_0")
    tap_tag("registration_continue")
    wait_for_caption(label("en", "registration_course_title"))
    tap_tag("registration_course_bsc_cs")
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
    wait_for_caption(label("en", "registration_review_title"))
    wait_for_caption(label("en", "sign_in_google"))
    capture(f"{edition}-registration-review", "720x1280")
    print(f"PASS {edition} offline draft, restart, back, year/semester choices and Google review")
    # Keep the next edition's welcome checks independent and leave the
    # process running for the workflow's post-smoke liveness assertion.
    shell("pm", "clear", APP)
    shell("am", "start", "-W", "-n", APP + "/.MainActivity")


def check(edition):
    if os.getenv("GITHUB_ACTIONS") != "true" or not adb("get-serialno").startswith(b"emulator-"):
        raise RuntimeError("Only run on the disposable CI emulator")
    OUT.mkdir(parents=True, exist_ok=True)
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
            # Only report class names from the fresh emulator, never arbitrary logcat.
            crashes = shell("logcat", "-b", "crash", "-d", "-t", "60")
            print("Crash classes", re.findall(r"[\w.$]+(?:Exception|Error)\b", crashes)[-10:])
            focus = next((line for line in shell("dumpsys", "window", "windows").splitlines()
                          if "mCurrentFocus=" in line), "")
            print("CampusOne in foreground", APP in focus)
            # The disposable device contains no accounts or personal information.
            # Android 15 may omit mCurrentFocus, so preserve the screen even then.
            capture(f"diagnostic-{edition}-{name}", size)
    if failed:
        raise AssertionError(f"{edition} failed: {failed}")
    check_local_draft(edition)


if __name__ == "__main__":
    check(sys.argv[1])
