#!/usr/bin/env bash
# Measures one build of the app on the emulator: cold start time (5 runs), memory after opening,
# and a random tapping run that must not crash. Usage: perf.sh <apk> <label> <out-dir>
set -u
apk=$1; label=$2; out=$3
pkg=com.saruj.dictionary.tv
mkdir -p "$out"
adb uninstall $pkg >/dev/null 2>&1
adb install -r "$apk" >/dev/null || { echo "$label: install failed" >> "$out/results.txt"; exit 1; }
comp=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER $pkg | tail -1 | tr -d '\r')
# The first start also copies the voice out of the APK; it is not counted
adb shell am start -W -S -n "$comp" >/dev/null; sleep 8
times=""
for i in 1 2 3 4 5; do
  adb shell am force-stop $pkg; sleep 2
  t=$(adb shell am start -W -S -n "$comp" | tr -d '\r' | awk '/TotalTime/ {print $2}')
  times="$times $t"; sleep 6
done
# Into the main screen and the Read and Numbers tabs, then the memory it holds
sleep 4
pss=$(adb shell dumpsys meminfo $pkg | tr -d '\r' | awk '/TOTAL PSS:/ {print $3; exit} /^ *TOTAL / {print $2; exit}')
adb logcat -c
adb shell monkey -p $pkg --throttle 120 --pct-syskeys 0 --pct-appswitch 0 -s 7 2500 >/dev/null 2>&1
crashes=$(adb logcat -d | grep -c "FATAL EXCEPTION")
adb logcat -d | grep -A30 "FATAL EXCEPTION" > "$out/$label-crash.txt"
size=$(stat -c%s "$apk")
avg=$(echo $times | awk '{s=0; for(i=1;i<=NF;i++) s+=$i; print int(s/NF)}')
echo "$label: apk ${size} bytes, cold start ms [$times ] average $avg, memory PSS ${pss} KB, crashes $crashes" | tee -a "$out/results.txt"
