#!/bin/bash
# Runs on the virtual phone GitHub starts for us.
adb reverse tcp:8099 tcp:8099
adb logcat -G 8M; adb logcat -c
cd android
adb install -r -g app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
P=io.github.tigerpann.wayfinder
adb shell cat /proc/meminfo | head -3 > ../out/memory.txt
ok=yes
for T in CarScreensTest CarMapTest CarCrashTest; do
  timeout 420 adb shell am instrument -w -r -e class $P.car.$T -e site "http://localhost:8099/?car=1" $P.test/androidx.test.runner.AndroidJUnitRunner | tee ../out/$T.txt
  grep -q "^OK (" ../out/$T.txt || ok=no
  adb shell cat /proc/meminfo | sed -n 3p >> ../out/memory.txt
done
# the first start of a new process is the hard one, so do that many times
for i in 1 2 3 4; do
  timeout 70 adb shell am instrument -w -e rounds 1 -e class $P.car.CarOpenTest -e site "http://localhost:8099/?car=1" $P.test/androidx.test.runner.AndroidJUnitRunner >> ../out/fresh.txt
done
grep -q 'Failures: [1-9]\|crashed' ../out/fresh.txt && ok=no
adb pull /sdcard/Android/data/$P/files ../out/car || true
# the phone app itself, with the live website
adb emu geo fix 34.7916 32.0726
adb shell settings put secure location_mode 3
adb shell am start -W -n $P/.MainActivity
sleep 35
adb exec-out screencap -p > ../out/phone.png
adb logcat -d | grep "CarOpenTest: voice" > ../out/voice.txt
adb logcat -d -b crash > ../out/crash.txt
adb logcat -d | grep -E "CarMapTest|CarOpenTest|AndroidRuntime|chromium|cr_|Capacitor|FATAL|DEBUG|Fatal signal|lowmemorykiller|lmkd|Killing|has died|gralloc|EGL" | grep -v InputMethod | tail -1200 > ../out/log.txt
[ $ok = yes ]
