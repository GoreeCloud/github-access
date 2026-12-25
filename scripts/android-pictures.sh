#!/usr/bin/env bash
# Pictures of every Android screen, made with the preview app on the device that adb is connected to.
set -euo pipefail
out=${1:-pictures}; app=com.goreecloud.githubaccess.preview
mkdir -p "$out"
adb install -r android/app/build/outputs/apk/preview/app-preview.apk
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
shoot(){ # name screen mode
  adb shell am force-stop "$app"
  adb shell am start -W -n "$app/com.goreecloud.githubaccess.PreviewActivity" --es screen "$2" --es mode "$3" >/dev/null
  sleep 2; adb exec-out screencap -p > "$out/$1.png"; test -s "$out/$1.png"
}
screens="opening home loading quiet partial repos repo checks files code activity inbox noaccess offline settings connect connect-error create delete"
for mode in light dark; do for s in $screens; do shoot "$mode-$s" "$s" "$mode"; done; done
adb shell settings put system font_scale 1.8
for s in home repo settings connect quiet; do shoot "large-$s" "$s" light; done
adb shell settings put system font_scale 1.0
