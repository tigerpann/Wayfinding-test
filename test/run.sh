#!/bin/bash
# Runs on the virtual phone GitHub starts for us.
adb reverse tcp:8099 tcp:8099
adb logcat -c
cd android
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
P=io.github.tigerpann.wayfinder
timeout 780 adb shell am instrument -w -r -e site "http://localhost:8099/?car=1" $P.test/androidx.test.runner.AndroidJUnitRunner | tee ../out/tests.txt
adb pull /sdcard/Android/data/$P/files ../out/car || true
# the phone app itself, with the live website
adb emu geo fix 34.7916 32.0726
adb shell settings put secure location_mode 3
adb shell am start -W -n $P/.MainActivity
sleep 35
adb exec-out screencap -p > ../out/phone.png
adb logcat -d | grep -E "CarMapTest|CarOpenTest|AndroidRuntime|chromium|Capacitor|FATAL" | tail -600 > ../out/log.txt
grep -q "^OK (" ../out/tests.txt
