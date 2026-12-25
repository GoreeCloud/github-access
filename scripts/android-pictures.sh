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
screens="opening home loading quiet partial repos repo checks files code activity inbox noaccess offline settings connect connect-error create delete"
for mode in light dark; do for s in $screens; do shoot "$mode-$s" "$s" "$mode"; done; done
adb shell settings put system font_scale 1.8
for s in home repo settings connect quiet; do shoot "large-$s" "$s" light; done
adb shell settings put system font_scale 1.0
