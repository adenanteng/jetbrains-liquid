#!/usr/bin/env bash
# Build the DEV-ONLY probe plugin into the trial plugins dir. Never install it into a real IDE profile.
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
IDE_HOME=${1:-$HOME/.local/share/JetBrains/Toolbox/apps/pycharm}
TRIAL=${LIQUID_TRIAL:-/tmp/jetbrains-liquid-trial}
OUT=$(mktemp -d); trap 'rm -rf "$OUT"' EXIT
"$IDE_HOME/jbr/bin/javac" --release 21 -nowarn -cp "$(ls "$IDE_HOME"/lib/*.jar | tr '\n' :)" -d "$OUT" $(find "$HERE/probe-plugin/src" -name '*.java')
cp -r "$HERE/probe-plugin/META-INF" "$OUT/"
mkdir -p "$TRIAL/plugins" && rm -f "$TRIAL/plugins/liquid-probe.jar" && (cd "$OUT" && zip -q -r "$TRIAL/plugins/liquid-probe.jar" .)
echo "built $TRIAL/plugins/liquid-probe.jar"
