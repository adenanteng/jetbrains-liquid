#!/usr/bin/env bash
# Stop only the trial IDE: java processes whose command line carries the trial config path.
TRIAL=${LIQUID_TRIAL:-/tmp/jetbrains-liquid-trial}
find_pids() { for p in $(pgrep -x java); do tr '\0' ' ' < /proc/$p/cmdline 2>/dev/null | grep -q -- "-Didea.config.path=$TRIAL/config" && echo $p; done; }
pids=$(find_pids); [ -n "$pids" ] && kill $pids
for _ in $(seq 30); do [ -z "$(find_pids)" ] && { echo stopped; exit 0; }; sleep 1; done; echo "still running"; exit 1
