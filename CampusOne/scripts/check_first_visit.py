"""Run only on a fresh, disposable Actions emulator with the sample app configuration."""
import os
from pathlib import Path
import subprocess

if os.environ.get("GITHUB_ACTIONS") != "true":
    raise SystemExit("This harness uses a disposable CI emulator only.")


def adb(*args):
    return subprocess.check_output(["adb", *args])


assert adb("get-serialno").strip().startswith(b"emulator-")
adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
adb("shell", "wm", "size", "720x1600")
adb("shell", "wm", "density", "320")
adb("install", "app/build/outputs/apk/debug/app-debug.apk")
adb("install", "app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk")
result = adb("shell", "am", "instrument", "-w", "-e", "captureFixture", "true", "-e", "class",
             "in.campusone.app.ui.screens.FirstVisitTest",
             "in.campusone.app.test/androidx.test.runner.AndroidJUnitRunner").decode(errors="replace")
print(result)
out = Path("app/build/reports/first-visit")
out.mkdir(parents=True, exist_ok=True)
for name in ("identity", "course", "class", "review", "guide"):
    filename = f"fixture-{name}.png"
    image = adb("exec-out", "run-as", "in.campusone.app", "cat", f"files/{filename}")
    if image.startswith(b"\x89PNG"):
        (out / filename).write_bytes(image)
if "OK (2 tests)" not in result or len(list(out.glob("fixture-*.png"))) != 5:
    raise SystemExit("Profile or tour fixture failed")
