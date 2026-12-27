#!/usr/bin/env bash
set -euo pipefail
adb install -r dist/ScrollBloom.apk
adb shell am start -W -n app.reelpause/.Home
sleep 12
adb exec-out screencap -p > build/launch.png
adb logcat -d -s AndroidRuntime chromium > build/log.txt
adb shell uiautomator dump /sdcard/rp.xml
adb pull /sdcard/rp.xml build/launch.xml
adb shell pidof app.reelpause
grep -Eiq 'Your daily balance|Start timer|Weekly activity' build/launch.xml

python tests/android_ui.py
