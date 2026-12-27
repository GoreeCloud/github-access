#!/usr/bin/env bash
# The real debug app on an empty emulator: first start, an address without Identity, a wrong token, and no connection. Uses no real account.
# The token page blocks screenshots, so this reads the screen's words instead.
set -euo pipefail
app=com.goreecloud.githubaccess
words(){ adb shell uiautomator dump /sdcard/first.xml >/dev/null 2>&1 || true; { adb shell cat /sdcard/first.xml || true; } | sed 's/>/>\n/g'; }
expect(){
  local seen
  for _ in $(seq 20); do
    seen=$(words)
    if grep -qF "$1" <<<"$seen"; then echo "PASS shows: $1"; return; fi
    # Only the emulator's own home screen may be closed. If our app hangs, the test must fail.
    if grep -qF "Pixel Launcher isn't responding" <<<"$seen"; then tap 'text="Close app"'; fi
    sleep 2
  done
  echo "FAIL does not show: $1"; grep -oE 'text="[^"]+"' <<<"$seen" || true; exit 1
}
tap(){
  local x1 y1 x2 y2 seen; seen=$(words)
  read -r x1 y1 x2 y2 < <(grep -F "$1" <<<"$seen" | tail -1 | grep -oE 'bounds="[^"]+"' | grep -oE '[0-9]+' | tr '\n' ' ') || true
  adb shell input tap $(((x1 + x2) / 2)) $(((y1 + y2) / 2))
}
press(){ # the keyboard can cover the button, so scroll to it like a person would
  local button="text=\"${1:-Connect GitHub}\""
  for _ in 1 2 3 4; do
    if grep -qF "$button" <<<"$(words)"; then tap "$button"; return; fi
    adb shell input swipe 500 900 500 500 200; sleep 1
  done
  echo "FAIL cannot be reached: $button"; words | grep -oE 'text="[^"]+"'; exit 1
}
connect(){ tap 'class="android.widget.EditText"'; sleep 1; adb shell input text "$1"; sleep 2; press; }
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb install -r android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell settings put secure show_ime_with_hard_keyboard 0
adb shell settings put global hide_error_dialogs 1
adb logcat -c
adb shell am start -W -n "$app/.MainActivity" >/dev/null
expect 'text="Your code is waiting"'
if grep -qF 'Connect your GitHub' <<<"$(words)"; then echo "FAIL GitHub opens without a person"; exit 1; fi
tap 'class="android.widget.EditText"'; sleep 1; adb shell input text github.com; sleep 2; press 'Continue with Identity'
for _ in $(seq 20); do # as below: a fresh emulator can need a while for its network
  seen=$(words)
  if grep -qF 'There is no GoreeCloud Identity at this address.' <<<"$seen"; then break; fi
  if grep -qF 'No connection' <<<"$seen"; then sleep 4; press 'Continue with Identity'; fi
  sleep 2
done
expect 'There is no GoreeCloud Identity at this address.'
adb shell am start -n "$app/.SignInReturnActivity" -d "$app:/signed-in?code=x\&state=y" >/dev/null; sleep 3
expect 'text="Your code is waiting"'
echo "PASS an answer that nobody asked for signs nobody in"
adb shell am force-stop "$app"
adb shell am instrument -w -e person made-up "$app.test/$app.SessionStoreInstrumentation" | grep 'PASS a made-up person is in place'
adb shell am start -W -n "$app/.MainActivity" >/dev/null
expect 'text="Signed in with Identity"'
expect 'text="Connect your GitHub"'
connect not-a-real-token
# A fresh emulator can need a while for its network. The typed token stays in the field, so only the button is needed again.
for _ in $(seq 20); do
  seen=$(words)
  if grep -qF 'GitHub did not accept this token' <<<"$seen"; then break; fi
  if grep -qF 'No connection' <<<"$seen"; then sleep 4; press; fi
  sleep 2
done
expect 'GitHub did not accept this token'
adb shell svc wifi disable; adb shell svc data disable; sleep 3
connect 2
expect 'No connection'
adb shell svc wifi enable; adb shell svc data enable
adb shell am force-stop "$app"
adb shell am start -W -n "$app/.MainActivity" >/dev/null
expect 'text="Connect your GitHub"'
log=$(adb logcat -d)
if grep -E "FATAL EXCEPTION|not-a-real-token" <<<"$log"; then echo "FAIL crash or token in the log"; exit 1; fi
echo "PASS no crash, and no token in the log"
