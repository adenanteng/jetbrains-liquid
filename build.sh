#!/usr/bin/env bash
# Build the plugin against an installed IntelliJ-platform IDE (default: the Toolbox PyCharm).
# Usage: ./build.sh [IDE_HOME]
# Output: dist/jetbrains-liquid-<version>.zip  (Install Plugin from Disk, or ./install.sh)
set -euo pipefail
cd "$(dirname "$0")"
IDE_HOME=${1:-$HOME/.local/share/JetBrains/Toolbox/apps/pycharm}
EXPECTED_BUILD_PREFIX=263.
VERSION=$(sed -n 's:.*<version>\(.*\)</version>.*:\1:p' plugin/resources/META-INF/plugin.xml)

build=$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1]))["buildNumber"])' "$IDE_HOME/product-info.json")
case "$build" in
  "$EXPECTED_BUILD_PREFIX"*) ;;
  *) echo "error: $IDE_HOME is build $build; this plugin targets ${EXPECTED_BUILD_PREFIX}x" >&2; exit 1 ;;
esac

JAVAC="$IDE_HOME/jbr/bin/javac"
[ -x "$JAVAC" ] || JAVAC=javac
CP=$(ls "$IDE_HOME"/lib/*.jar | tr '\n' :)

rm -rf build dist && mkdir -p build/classes build/pkg/jetbrains-liquid/lib dist
"$JAVAC" --release 21 -Xlint:-options -cp "$CP" -d build/classes $(find plugin/src -name '*.java')
cp -r plugin/resources/META-INF build/classes/
(cd build/classes && zip -q -r -X ../pkg/jetbrains-liquid/lib/jetbrains-liquid.jar .)
(cd build/pkg && zip -q -r -X "../../dist/jetbrains-liquid-$VERSION.zip" jetbrains-liquid)
echo "built dist/jetbrains-liquid-$VERSION.zip against $build ($IDE_HOME)"
