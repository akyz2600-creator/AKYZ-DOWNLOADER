#!/usr/bin/env bash
set -uo pipefail

report() {
  python3 -c 'import sys; print("::%s title=%s::%s" % (sys.argv[1], sys.argv[2], sys.argv[3][:60000].replace("%","%25").replace("\r","").replace("\n","%0A")))' "$1" "$2" "$3"
}

if ! ./gradlew connectedDebugAndroidTest > device.log 2>&1; then
  adb logcat -d > logcat.txt
  report error "pruebas API ${API:-}" "$(grep -E '^e: |FAILED|Exception|Tests on' -A4 device.log | head -60)
$(grep -E 'TestRunner|AndroidRuntime' logcat.txt | head -60)"
  exit 1
fi

# Instalación limpia del APK final y arranque, también compartiendo un enlace.
./gradlew assembleDebug > /dev/null
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb logcat -c
adb shell am start -W -n com.akyz.downloader/.MainActivity || exit 1
sleep 5
adb shell am start -W -a android.intent.action.SEND -t text/plain \
  --es android.intent.extra.TEXT "https://youtu.be/aqz-KE-bpKQ" -n com.akyz.downloader/.MainActivity || exit 1
sleep 8
adb logcat -d > logcat.txt
if ! adb shell pidof com.akyz.downloader > /dev/null || grep -q "FATAL EXCEPTION" logcat.txt; then
  report error "arranque" "$(grep -A30 'FATAL EXCEPTION' logcat.txt | head -60)"
  exit 1
fi
report notice "dispositivo" "Pruebas instrumentadas, instalación y arranque correctos."
