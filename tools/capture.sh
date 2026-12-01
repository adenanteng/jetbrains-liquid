#!/usr/bin/env bash
# Put a backdrop window exactly behind the trial IDE (Hyprland Lua dispatchers) and capture the composited result.
# Usage: tools/capture.sh <out.png> [window-class] [stripes|black|white] [probe action before capture]
set -u
HERE=$(cd "$(dirname "$0")" && pwd)
OUT=$1; CLS=${2:-jetbrains-pycharm}; MODE=${3:-stripes}; ACT=${4:-}
JAVA=${JAVA:-$HOME/.local/share/JetBrains/Toolbox/apps/pycharm/jbr/bin/java}
X=${CAPTURE_X:-200}; Y=${CAPTURE_Y:-1150}   # global layout coordinates (monitor origin + offset)
( "$JAVA" -Dawt.toolkit.name=WLToolkit "$HERE/Backdrop.java" 12 "$MODE" >/dev/null 2>&1 & ); sleep 4
addr() { hyprctl clients -j | python3 -c "import json,sys;[print(c['address']) for c in json.load(sys.stdin) if c['$1']=='$2']" | head -1; }
place() { hyprctl dispatch "hl.dsp.window.resize({ x = 1400, y = 1000, window = \"address:$1\" })" >/dev/null
          hyprctl dispatch "hl.dsp.window.move({ x = $X, y = $Y, window = \"address:$1\" })" >/dev/null; }
B=$(addr title jbliquid-backdrop); I=$(addr class "$CLS")
place "$B"; place "$I"
hyprctl dispatch "hl.dsp.focus({ window = \"address:$I\" })" >/dev/null; hyprctl dispatch "hl.dsp.window.bring_to_top()" >/dev/null; sleep 1.5
[ -n "$ACT" ] && { "$HERE/act.sh" $ACT; sleep 1; }
grim -g "$X,$Y 1400x1000" "$OUT" && echo "captured $OUT"
