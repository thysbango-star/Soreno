#!/usr/bin/env bash
# Installs Soreno on the emulator, opens it, screenshots it and fails on a crash.
set -u
OUT=android-preview
mkdir -p $OUT
adb install -r Soreno.apk || exit 1
adb logcat -c
adb shell am start -W -n com.rovian.soreno/.MainActivity
sleep 12
adb exec-out screencap -p > $OUT/01-open.png
adb shell input swipe 540 1800 540 600 300
sleep 3
adb exec-out screencap -p > $OUT/02-scrolled.png
adb shell input keyevent KEYCODE_BACK
sleep 2
adb shell am start -W -n com.rovian.soreno/.MainActivity
sleep 5
adb exec-out screencap -p > $OUT/03-reopened.png
adb logcat -d > $OUT/logcat.txt
grep -E "FATAL EXCEPTION" -A 30 $OUT/logcat.txt > $OUT/crashes.txt || true
if grep -q "FATAL EXCEPTION: main" $OUT/logcat.txt && grep -q "Process: com.rovian.soreno" $OUT/logcat.txt; then echo "Soreno crashed"; head -80 $OUT/crashes.txt; exit 1; fi
echo "No crashes."
