#!/usr/bin/env bash
# Dev-only helper: taps by design coordinate or cell index using the layout
# values the running app reports on logcat.
set -euo pipefail
# adb must be on PATH (Android platform-tools). If yours lives at the Windows
# WinGet path below, uncomment and adjust to your username:
# export PATH="$PATH:/c/Users/<you>/AppData/Local/Microsoft/WinGet/Packages/Google.PlatformTools_Microsoft.Winget.Source_8wekyb3d8bbwe/platform-tools"

cmd="${1:-sync}"
line="$(adb logcat -d -s NeonUi:D | grep 'NeonUi' | tail -1)"
s="$(sed -E 's/.*s=([0-9.]+).*/\1/' <<<"$line")"
ox="$(sed -E 's/.*ox=([-0-9.]+).*/\1/' <<<"$line")"
oy="$(sed -E 's/.*oy=([-0-9.]+).*/\1/' <<<"$line")"
screen="$(sed -E 's/.*screen=([A-Z_]+).*/\1/' <<<"$line")"

case "$cmd" in
  sync)
    echo "$line"
    ;;
  info)
    echo "screen=$screen s=$s ox=$ox oy=$oy"
    ;;
  tap)
    x="$2"; y="$3"
    px=$(awk -v ox="$ox" -v s="$s" -v x="$x" 'BEGIN{printf "%d", ox + x*s}')
    py=$(awk -v oy="$oy" -v s="$s" -v y="$y" 'BEGIN{printf "%d", oy + y*s}')
    adb shell input tap "$px" "$py"
    echo "tap design($x,$y) -> screen($px,$py) [$screen]"
    ;;
  cell)
    n="$2"
    cells="$(sed -E 's/.*cells=([0-9,|]+).*/\1/' <<<"$line")"
    idx=$((n + 1))
    pair="$(cut -d'|' -f"$idx" <<<"$cells")"
    px="${pair%,*}"
    py="${pair#*,}"
    adb shell input tap "$px" "$py"
    echo "tap cell $n -> screen($px,$py)"
    ;;
  back)
    adb shell input keyevent 4
    ;;
  *)
    echo "usage: ui.sh sync|info|tap X Y|cell N|back" >&2
    exit 2
    ;;
esac
