import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

OUT = pathlib.Path("app/build/reports/entry")
OUT.mkdir(parents=True, exist_ok=True)


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=45)


def sh(*args):
    return adb("shell", *args).decode("utf-8", "replace").strip()


def dump(name):
    sh("uiautomator", "dump", "/sdcard/p.xml")
    xml = adb("exec-out", "cat", "/sdcard/p.xml").decode("utf-8", "replace").strip()
    (OUT / f"{name}.xml").write_text(xml, encoding="utf-8")
    img = adb("exec-out", "screencap", "-p")
    (OUT / f"{name}.png").write_bytes(img)
    return ET.fromstring(xml)


def tap_bounds(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
    sh("input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    return (x1 + x2) // 2, (y1 + y2) // 2


def tap_id(tree, tid):
    for n in tree.iter("node"):
        if n.get("resource-id", "").split("/")[-1] == tid:
            return tap_bounds(n)
    return None


def get_name(tree):
    for n in tree.iter("node"):
        if n.get("resource-id", "").split("/")[-1] == "registration_name":
            return n.get("text", ""), n.get("focused", "")
    return None, None


def test_settings():
    print("=== CONTROL: Android Settings search ===")
    sh("am", "start", "-W", "-a", "android.settings.SETTINGS")
    time.sleep(2)
    t = dump("settings-home")
    found = None
    for n in t.iter("node"):
        if "Search settings" in n.get("text", ""):
            found = n
            break
    if found is None:
        print("Settings search node not found")
        return
    print("Tapping Settings search:", tap_bounds(found))
    time.sleep(1.5)
    t = dump("settings-focused")
    print("Settings IME:", [l.strip() for l in sh("dumpsys", "input_method").splitlines()
                            if any(k in l for k in ("mInputShown=", "mServedView=", "mCurMethodId="))][:5])
    sh("input", "text", "Campus%sTest")
    time.sleep(1)
    t2 = dump("settings-after-inputtext")
    texts = [n.get("text", "") for n in t2.iter("node") if "Campus" in n.get("text", "") or "Test" in n.get("text", "")]
    print("Settings after input text Campus%sTest:", texts)
    sh("input", "keyevent", "KEYCODE_A")
    time.sleep(0.5)
    t3 = dump("settings-after-keya")
    texts3 = [n.get("text", "") for n in t3.iter("node") if "Campus" in n.get("text", "") or "a" in n.get("text", "")]
    print("Settings after KEYCODE_A:", texts3[:5])


def test_apk(label, apk_path):
    print(f"=== APK: {label} ({apk_path}) ===")
    subprocess.run(["adb", "uninstall", "in.campusone.app"], check=False)
    adb("install", apk_path)
    sh("am", "start", "-W", "-n", "in.campusone.app/.MainActivity")
    time.sleep(3)
    t = dump(f"{label}-welcome")
    print(f"{label} tap entry_setup:", tap_id(t, "entry_setup"))
    time.sleep(1.5)
    t = dump(f"{label}-name-before")
    print(f"{label} tap registration_name:", tap_id(t, "registration_name"))
    time.sleep(1.5)
    t = dump(f"{label}-name-focused")
    print(f"{label} focused IME:", [l.strip() for l in sh("dumpsys", "input_method").splitlines()
                                    if any(k in l for k in ("mInputShown=", "mImeWindowVis=", "mServedView="))][:5])
    print(f"{label} before typing:", get_name(t))
    # Tap middle of keyboard row ('g'/'h' around y=960, x=360 on 720x1280)
    sh("input", "tap", "360", "960")
    time.sleep(0.6)
    print(f"{label} after softtap(360,960):", get_name(dump(f"{label}-after-softtap")))
    sh("input", "text", "Campus%sTest")
    time.sleep(0.8)
    print(f"{label} after input text:", get_name(dump(f"{label}-after-inputtext")))
    sh("input", "keyevent", "KEYCODE_A")
    time.sleep(0.5)
    print(f"{label} after KEYCODE_A:", get_name(dump(f"{label}-after-keya")))
    # Also test pressing Back and seeing where we land
    sh("logcat", "-d", "-t", "50")


if __name__ == "__main__":
    sh("cmd", "connectivity", "airplane-mode", "enable")
    sh("input", "keyevent", "KEYCODE_WAKEUP")
    sh("wm", "dismiss-keyguard")
    sh("wm", "size", "720x1280")
    sh("wm", "density", "320")
    test_settings()
    test_apk("new-tfvalue", "app/build/outputs/apk/release/app-release.apk")
    import os
    old_apk = os.path.join(os.environ["RUNNER_TEMP"], "app-old-string-tf.apk")
    test_apk("old-string", old_apk)
    print("=== INPUT DEVICES ===")
    print("\n".join(l for l in sh("dumpsys", "input").splitlines()
                    if any(k in l for k in ("Name:", "Classes:", "KeyboardType:")))[:1200])
    print("=== SOFT KEYBOARD APPS ===")
    print(sh("ime", "list", "-a")[:1200])
