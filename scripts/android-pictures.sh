#!/usr/bin/env bash
# Pictures of every Android screen, made with the preview app on the device that adb is connected to.
set -euo pipefail
out=${1:-pictures}; app=com.goreecloud.githubaccess.preview
mkdir -p "$out"
adb install -r android/app/build/outputs/apk/preview/app-preview.apk
# The emulator's own home screen can hang on a slow machine. Its message must not cover our pictures.
adb shell settings put global hide_error_dialogs 1
adb shell am force-stop com.google.android.apps.nexuslauncher
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
shoot(){ # name screen mode
  adb shell am force-stop "$app"
  adb shell am start -W -n "$app/com.goreecloud.githubaccess.PreviewActivity" --es screen "$2" --es mode "$3" >/dev/null
  sleep 2; adb shell dumpsys window | grep -q "mCurrentFocus.*$app" || { echo "Another window covers $1"; adb shell dumpsys window | grep mCurrentFocus; exit 1; }
  adb exec-out screencap -p > "$out/$1.png"; test -s "$out/$1.png"
}
density=$(adb shell wm density | grep -oE '[0-9]+' | tail -1); problems=0
inspect(){ # names and sizes of the controls on the screen that is shown now
  adb shell uiautomator dump /sdcard/screen.xml >/dev/null 2>&1 || true
  adb shell cat /sdcard/screen.xml | python3 scripts/check-screen.py "$1" "$density" || problems=1
}
screens="opening home loading quiet partial repos repo checks files code activity inbox noaccess offline settings signin signin-address signin-error connect connect-error create delete repo-plain pull pull-conflict merge issue comment new-issue run token stage changes waiting"
for mode in light dark; do for s in $screens; do shoot "$mode-$s" "$s" "$mode"; if [ "$mode" = light ] && [ "$s" != opening ]; then inspect "$s"; fi; done; done
adb shell settings put system font_scale 1.8
for s in home repo settings signin connect quiet pull merge token stage; do shoot "large-$s" "$s" light; inspect "large-$s"; done
# The end of the longest page, so that every row of it has been checked in full.
shoot large-settings-end settings light
for _ in 1 2 3 4; do adb shell input swipe 500 1700 500 500 200; done
sleep 1; adb exec-out screencap -p > "$out/large-settings-end.png"; inspect large-settings-end
adb shell settings put system font_scale 1.0
exit "$problems"
