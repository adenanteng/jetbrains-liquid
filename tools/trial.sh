#!/usr/bin/env bash
# Launch a Toolbox IDE against a throwaway config/system/plugins/log dir (never the user's own).
# Usage: tools/trial.sh <toolbox-app-dir> <launcher> [-Dextra=...]   e.g. tools/trial.sh pycharm pycharm
# The plugin zip and (optionally) the dev probe must already be unpacked into $TRIAL/plugins.
set -euo pipefail
IDE=$1; BIN=$2; shift 2
TRIAL=${LIQUID_TRIAL:-/tmp/jetbrains-liquid-trial}
DEMO=${LIQUID_DEMO:-$TRIAL/demo}
mkdir -p "$TRIAL"/{config,system,log,plugins} "$DEMO"
[ -f "$DEMO/long.py" ] || python3 -c "
import sys; open(sys.argv[1] + '/long.py', 'w').write('\n'.join(f'def f{i}(x):\n    return x * {i} + {i % 97}  # line {i}\n' for i in range(400)))" "$DEMO"
VMO=$TRIAL/trial.vmoptions
{ echo "-Didea.config.path=$TRIAL/config"; echo "-Didea.system.path=$TRIAL/system"; echo "-Didea.plugins.path=$TRIAL/plugins"
  echo "-Didea.log.path=$TRIAL/log"; echo "-Didea.trust.all.projects=true"; echo "-Dliquid.probe.dir=$TRIAL"; for a in "$@"; do echo "$a"; done; } > "$VMO"
LAUNCHER="$HOME/.local/share/JetBrains/Toolbox/apps/$IDE/bin/$BIN.sh"
# The env var name is product-specific (WebStorm reads WEBIDE_VM_OPTIONS, not WEBSTORM_...). Take it from the
# launcher itself; without it the IDE would start on the owner's REAL profile.
VAR=$(grep -o -m1 '"\$[A-Z_]*_VM_OPTIONS"' "$LAUNCHER" | head -1 | tr -d '"$')
[ -n "$VAR" ] || { echo "refusing: no *_VM_OPTIONS variable found in $LAUNCHER" >&2; exit 1; }
env "$VAR=$VMO" setsid "$LAUNCHER" "$DEMO" >"$TRIAL/stdout.log" 2>&1 &
echo "trial IDE launched via $VAR (config $TRIAL/config)"
# Verify the JVM really uses the trial config; warn loudly otherwise.
for _ in $(seq 20); do
  for p in $(pgrep -x java); do tr '\0' ' ' < /proc/$p/cmdline 2>/dev/null | grep -q -- "-Didea.config.path=$TRIAL/config" && { echo "verified trial JVM pid $p"; exit 0; }; done
  sleep 1
done
echo "WARNING: no JVM with the trial config path; the IDE may have opened on a real profile" >&2; exit 2
