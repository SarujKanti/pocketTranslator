#!/bin/bash
# Installs the APK on the running emulator, opens the app, goes past the sign-in screen and lets
# monkey tap around. Fails if the app crashes or stops responding.
set -u
APK=$1
PKG=com.saruj.dictionary.preview
mkdir -p /tmp/smoke
adb install -r "$APK" || exit 1
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1
sleep 12
adb exec-out screencap -p > /tmp/smoke/1-after-splash.png
# Skip on the sign-in screen (Back does the same)
adb shell input keyevent KEYCODE_BACK
sleep 4
adb exec-out screencap -p > /tmp/smoke/2-home.png
adb shell pidof $PKG || { echo "app is not running after the splash"; adb logcat -d > /tmp/smoke/logcat.txt; exit 1; }
# Random taps, swipes and keys in the app only
adb shell monkey -p $PKG --throttle 250 --pct-syskeys 0 --pct-appswitch 0 --ignore-security-exceptions -s 7 -v 1500 > /tmp/smoke/monkey.txt 2>&1
code=$?
adb exec-out screencap -p > /tmp/smoke/3-after-monkey.png
adb logcat -d > /tmp/smoke/logcat.txt
tail -5 /tmp/smoke/monkey.txt
if grep -q "FATAL EXCEPTION" /tmp/smoke/logcat.txt || grep -q "// CRASH\|// NOT RESPONDING" /tmp/smoke/monkey.txt; then
  echo "THE APP CRASHED:"
  grep -A25 "FATAL EXCEPTION" /tmp/smoke/logcat.txt | head -60
  grep -A25 "// CRASH" /tmp/smoke/monkey.txt | head -40
  # A screen that stopped answering: show why, and what the app's main thread was doing
  grep -A30 "// NOT RESPONDING" /tmp/smoke/monkey.txt | head -60
  grep -A30 "ANR in $PKG" /tmp/smoke/logcat.txt | head -40
  adb shell "cat /data/anr/traces.txt 2>/dev/null; ls /data/anr" | grep -A40 '"main"' | head -60
  exit 1
fi
echo "monkey exit $code, no crash"
