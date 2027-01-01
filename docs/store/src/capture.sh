#!/usr/bin/env bash
# Phone and emulator screenshot helper for docs/images and the Play Store renders.
#   capture.sh start        gesture nav + clean demo-mode status bar (screen keeps its native size)
#   capture.sh shot <name>  save docs/images/<name>.png (fails unless it is 1080 wide and
#                           1.7 to 2.3 times as tall as it is wide, e.g. 1080x1920 or 1080x2400)
#   capture.sh end          leave demo mode and restore the device's previous settings
#                           (also runs wm size reset, for phones left in an old size override)
# ANDROID_SERIAL picks the device (default emulator-5554).
# start saves the active nav overlay and sysui_demo_allowed to $CAPTURE_STATE
# (default /tmp/walletatease_capture_state.<serial>); end restores them, falling back to
# three-button nav and sysui_demo_allowed 0 when no state was saved.
# If start fails or is interrupted, it runs end before exiting 1.
set -Eeuo pipefail

SERIAL="${ANDROID_SERIAL:-emulator-5554}"
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
OUT="$ROOT/docs/images"
STATE="${CAPTURE_STATE:-/tmp/walletatease_capture_state.$SERIAL}"
NAV_CATEGORY_PREFIX="com.android.internal.systemui.navbar."
DEFAULT_NAV="${NAV_CATEGORY_PREFIX}threebutton"
DEFAULT_DEMO_ALLOWED=0
adb_() { adb -s "$SERIAL" "$@"; }
demo() { adb_ shell am broadcast -a com.android.systemui.demo -e command "$@" >/dev/null; }

# Enabled navbar overlay package, e.g. com.android.internal.systemui.navbar.threebutton.
current_nav() {
  adb_ shell cmd overlay list | tr -d '\r' | awk -v p="$NAV_CATEGORY_PREFIX" '$1 == "[x]" && index($2, p) == 1 { print $2; exit }'
}

save_state() {
  local nav demo_allowed
  nav="$(current_nav)"
  demo_allowed="$(adb_ shell settings get global sysui_demo_allowed | tr -d '\r')"
  [[ "$demo_allowed" =~ ^[01]$ ]] || demo_allowed="$DEFAULT_DEMO_ALLOWED"
  printf 'NAV=%s\nDEMO_ALLOWED=%s\n' "${nav:-$DEFAULT_NAV}" "$demo_allowed" > "$STATE"
}

start() {
  # Keep the first saved state if start runs twice without an end in between.
  [[ -f "$STATE" ]] || save_state
  # Gesture nav keeps the 3-button bar from covering bottom content.
  adb_ shell cmd overlay enable-exclusive --category "${NAV_CATEGORY_PREFIX}gestural"
  adb_ shell settings put global sysui_demo_allowed 1
  demo enter
  demo clock -e hhmm 1200
  demo battery -e level 100 -e plugged false
  demo network -e wifi show -e level 4 -e fully true
  demo network -e mobile hide
  demo notifications -e visible false
  echo "capture mode on ($SERIAL)"
}

end() {
  local nav="$DEFAULT_NAV" demo_allowed="$DEFAULT_DEMO_ALLOWED" line
  if [[ -f "$STATE" ]]; then
    while IFS= read -r line; do
      case "$line" in
        NAV=?*) nav="${line#NAV=}" ;;
        DEMO_ALLOWED=[01]) demo_allowed="${line#DEMO_ALLOWED=}" ;;
      esac
    done < "$STATE"
  fi
  demo exit || true
  adb_ shell settings put global sysui_demo_allowed "$demo_allowed" || true
  adb_ shell wm size reset || true
  adb_ shell cmd overlay enable-exclusive --category "$nav" || true
  rm -f "$STATE"
  echo "capture mode off ($SERIAL, nav $nav, sysui_demo_allowed $demo_allowed)"
}

shot() {
  local name="${1:?usage: capture.sh shot <name>}" file w h
  file="$OUT/$name.png"
  mkdir -p "$OUT"
  adb_ exec-out screencap -p > "$file"
  read -r w h < <(sips -g pixelWidth -g pixelHeight "$file" | awk '/pixelWidth/ { w = $2 } /pixelHeight/ { h = $2 } END { print w + 0, h + 0 }')
  # Portrait, 1080 wide, height/width between 1.7 and 2.3 (integer math: 17w <= 10h <= 23w).
  if (( w != 1080 || h * 10 < w * 17 || h * 10 > w * 23 )); then
    rm -f "$file"
    echo "error: $file is ${w}x${h}, want 1080 wide and 1.7 to 2.3 times as tall (portrait, e.g. 1080x1920 or 1080x2400)" >&2
    exit 1
  fi
  echo "${w}x${h} -> docs/images/$name.png"
}

on_start_failure() {
  # -E hands the ERR trap to $(...) and pipeline subshells too; let only the main shell restore.
  if (( BASH_SUBSHELL > 0 )); then exit 1; fi
  trap - ERR INT TERM
  echo "start failed, restoring" >&2
  end || true
  exit 1
}

case "${1:-}" in
  start) trap on_start_failure ERR INT TERM; start; trap - ERR INT TERM ;;
  shot) shot "${2:-}" ;;
  end) end ;;
  *) echo "usage: capture.sh start | shot <name> | end" >&2; exit 2 ;;
esac
