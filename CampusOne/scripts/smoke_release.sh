#!/usr/bin/env bash
set -euo pipefail

adb shell cmd connectivity airplane-mode enable

if [ -n "${PREV_APK:-}" ] && [ -s "$PREV_APK" ]; then
  echo "Testing in-place upgrade from $PREV_APK to versionCode=$VERSION_CODE"
  adb uninstall in.campusone.app || true
  adb install "$PREV_APK"
  adb shell am start -W -n in.campusone.app/.MainActivity
  sleep 3
  adb shell pidof in.campusone.app
  adb install -r app/build/outputs/apk/release/app-release.apk
  adb shell dumpsys package in.campusone.app | grep -F "versionCode=$VERSION_CODE "
  adb shell am start -W -n in.campusone.app/.MainActivity
  sleep 3
  adb shell pidof in.campusone.app
  CRASHES=$(adb shell logcat -b crash -d | grep -c "in.campusone.app" || true)
  if [ "$CRASHES" -ne 0 ]; then
    echo "Upgrade crash count: $CRASHES"
    exit 1
  fi
  echo "PASS: in-place upgrade compatibility verified to versionCode=$VERSION_CODE"
fi

adb uninstall in.campusone.app || true
adb install app/build/outputs/apk/release/app-release.apk
adb shell pm path in.campusone.app
python3 scripts/check_entry_layout.py standard
adb shell pidof in.campusone.app

if [ "${INCLUDE_LITE:-false}" = "true" ]; then
  adb uninstall in.campusone.app || true
  adb install app/build/outputs/apk/lite/app-lite.apk
  adb shell pm path in.campusone.app
  python3 scripts/check_entry_layout.py lite
  adb shell pidof in.campusone.app
fi
