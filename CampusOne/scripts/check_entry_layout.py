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


def find_switch(locale, mode):
    switch = label(locale, f"river_{mode}_mode")
    sign_in = label(locale, "sign_in_google")
    # Capture only this clean emulator's signed-out CampusOne window.
    for _ in range(6):
        time.sleep(1)
        try:
            shell("uiautomator", "dump", "/sdcard/campusone-entry.xml")
            dump = adb("exec-out", "cat", "/sdcard/campusone-entry.xml")
            xml = dump[dump.index(b"<hierarchy"):dump.rindex(b"</hierarchy>") + len(b"</hierarchy>")]
            tree = ET.fromstring(xml)
        except (ET.ParseError, ValueError, subprocess.CalledProcessError):
            continue
        nodes = [item for item in tree.iter("node") if item.get("package") == APP]
        parent = {child: item for item in nodes for child in item}
        if not any(sign_in in (item.get("text", "") + " " + item.get("content-desc", "")) for item in nodes):
            continue
        for item in nodes:
            if switch in item.get("content-desc", "") and item.get("enabled") == "true":
                while item.get("clickable") != "true" and item in parent:
                    item = parent[item]
                bounds = tuple(map(int, re.findall(r"-?\d+", item.get("bounds", ""))))
                x1, y1, x2, y2 = bounds
                # At 320dpi a 48dp control spans 96 pixels.
                if min(x2 - x1, y2 - y1) < 95:
                    raise AssertionError(f"Small theme control {bounds}")
                return str((x1 + x2) // 2), str((y1 + y2) // 2)
    raise AssertionError(f"Check signed-out sign-in and theme control for {locale} / {mode}")


def capture(name, size):
    image = adb("exec-out", "screencap", "-p")
    width, height = struct.unpack(">II", image[16:24])
    if image[:4] != b"\x89PNG" or size not in shell("wm", "size"):
        raise AssertionError(f"Unexpected display for {name} {width}x{height}")
    (OUT / f"{name}.png").write_bytes(image)
    print(f"PASS {name} {width}x{height}")


def check(edition):
    if os.getenv("GITHUB_ACTIONS") != "true" or not adb("get-serialno").startswith(b"emulator-"):
        raise RuntimeError("Only run on the disposable CI emulator")
    OUT.mkdir(parents=True, exist_ok=True)
    shell("wm", "dismiss-keyguard")
    shell("settings", "put", "system", "accelerometer_rotation", "0")
    shell("settings", "put", "system", "user_rotation", "0")
    shell("wm", "density", "320")
    cases = [("phone", "720x1280", "en-IN", "1.0")]
    if edition == "lite":
        cases += [("hindi", "720x1600", "hi-IN", "1.3"), ("tablet", "1600x2048", "en-IN", "1.0")]
    for name, size, locale, scale in cases:
        shell("am", "force-stop", APP)
        shell("wm", "size", size)
        shell("settings", "put", "system", "font_scale", scale)
        shell("cmd", "locale", "set-app-locales", APP, "--locales", locale)
        time.sleep(1)
        shell("am", "start", "-W", "-n", APP + "/.MainActivity")
        point = find_switch(locale, "dark")
        capture(f"{edition}-{name}-day", size)
        shell("input", "tap", *point)
        point = find_switch(locale, "light")
        capture(f"{edition}-{name}-night", size)
        shell("input", "tap", *point)
        find_switch(locale, "dark")
        print(f"PASS {edition} {locale} {scale}x light/dark/light")


if __name__ == "__main__":
    check(sys.argv[1])
