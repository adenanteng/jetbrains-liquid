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
U=$(echo "$BIN" | tr a-z A-Z)
env "${U}_VM_OPTIONS=$VMO" setsid "$HOME/.local/share/JetBrains/Toolbox/apps/$IDE/bin/$BIN.sh" "$DEMO" >"$TRIAL/stdout.log" 2>&1 &
echo "trial IDE pid $! (config $TRIAL/config)"
