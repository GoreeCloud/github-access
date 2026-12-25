#!/usr/bin/env bash
# The real debug app on an empty emulator: first start, a wrong token, and no connection. Uses no real account.
# The token page blocks screenshots, so this reads the screen's words instead.
set -euo pipefail
app=com.goreecloud.githubaccess
words(){ adb shell uiautomator dump /sdcard/first.xml >/dev/null 2>&1 || true; adb shell cat /sdcard/first.xml | tr '>' '>\n'; }
expect(){ for _ in $(seq 15); do words | grep -qF "$1" && { echo "PASS shows: $1"; return; }; sleep 2; done; echo "FAIL does not show: $1"; words | grep -oE 'text="[^"]+"' || true; exit 1; }
tap(){ local b; b=$(words | grep -F "$1" | grep -oE 'bounds="\[[0-9]+,[0-9]+\]\[[0-9]+,[0-9]+\]"' | tail -1 | grep -oE '[0-9]+' | tr '\n' ' '); read -r x1 y1 x2 y2 <<<"$b"; adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2)); }
connect(){ tap 'class="android.widget.EditText"'; sleep 1; adb shell input text "$1"; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1; tap 'text="Connect GitHub"'; }
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell am start -W -n "$app/.MainActivity" >/dev/null
expect 'text="Connect your GitHub"'
connect not-a-real-token
expect 'GitHub did not accept this token'
adb shell svc wifi disable; adb shell svc data disable; sleep 3
connect 2
expect 'No connection'
adb shell svc wifi enable; adb shell svc data enable
adb shell am force-stop "$app"
adb shell am start -W -n "$app/.MainActivity" >/dev/null
expect 'text="Connect your GitHub"'
if adb logcat -d | grep -E "FATAL EXCEPTION|not-a-real-token"; then echo "FAIL crash or token in the log"; exit 1; fi
echo "PASS no crash, and no token in the log"
