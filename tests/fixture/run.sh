#!/usr/bin/env bash
# Only run against a fresh hosted CI emulator. No real accounts or applications.
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" = true && "${RUNNER_ENVIRONMENT:-}" = github-hosted ]]
[[ "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" == 1 ]]
[[ "$(adb get-serialno)" == emulator-* ]]
dir=build/strict-test
adb install "$dir/dist/ScrollBloom.apk"
adb install "$dir/Feed.apk"
adb shell am start -W app.reelpause/.Home
sleep 2
adb shell settings put secure enabled_accessibility_services app.reelpause/.ScrollService
adb shell settings put secure accessibility_enabled 1
sleep 4
adb shell am start -W app.scrollbloom.fixture/.Feed
sleep 3
# Swipes create genuine TYPE_VIEW_SCROLLED events in a local ScrollView.
for n in 1 2 3 4 5 6 7; do
 adb shell input swipe 300 800 300 250 450
 sleep 1
done
adb exec-out screencap -p > build/gate.png
adb shell uiautomator dump /sdcard/gate.xml
adb shell cat /sdcard/gate.xml > build/gate.xml
grep -q 'Cooldown' build/gate.xml || { cat build/gate.xml; adb logcat -d -s AndroidRuntime; exit 1; }
adb shell input keyevent KEYCODE_HOME
sleep 2
adb shell am start -W app.scrollbloom.fixture/.Feed
sleep 3
adb shell uiautomator dump /sdcard/again.xml
adb shell cat /sdcard/again.xml > build/again.xml
grep -q 'Cooldown' build/again.xml
echo 'The gate interrupted the feed and blocked immediate re-entry.'
