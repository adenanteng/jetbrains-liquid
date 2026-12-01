#!/usr/bin/env bash
# Run the headless paint-rule checks and the install/rollback checks. Usage: ./check.sh [IDE_HOME]
set -euo pipefail
cd "$(dirname "$0")"
IDE_HOME=${1:-$HOME/.local/share/JetBrains/Toolbox/apps/pycharm}
./build.sh "$IDE_HOME" >/dev/null
CP=$(ls "$IDE_HOME"/lib/*.jar | tr '\n' :)
mkdir -p build/tests
"$IDE_HOME/jbr/bin/javac" --release 21 -Xlint:-options -cp "build/classes:$CP" -d build/tests $(find tests -name '*.java')
"$IDE_HOME/jbr/bin/java" -Djava.awt.headless=true -cp "build/tests:build/classes:$CP" io.github.adenanteng.jbliquid.CheckGlass
python3 check-install.py
