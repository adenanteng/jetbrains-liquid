#!/usr/bin/env python3
"""Install JetBrains Liquid into the per-user plugin directory of every installed platform-263 IDE.

Only ~/.local/share/JetBrains/<Product><Version>/jetbrains-liquid is written. IDE install folders
(Toolbox apps) are read, never modified. Every installed copy is recorded so rollback.py can remove
exactly what was installed and refuse to touch anything edited since.

Usage: python3 install.py [--only pycharm,goland] [path/to/jetbrains-liquid-<version>.zip]
Environment overrides (used by check-install.py): JB_TOOLBOX_APPS, JB_DATA_HOME, LIQUID_STATE_DIR.
"""
import argparse
import hashlib
import json
import os
import re
import shutil
import sys
import tempfile
import zipfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
PLUGIN_DIR_NAME = "jetbrains-liquid"
JAR_REL = Path("lib") / "jetbrains-liquid.jar"
TARGET_BUILD_PREFIX = "263."


def env_path(name, default):
    return Path(os.environ.get(name, default)).expanduser()


APPS = env_path("JB_TOOLBOX_APPS", "~/.local/share/JetBrains/Toolbox/apps")
DATA = env_path("JB_DATA_HOME", "~/.local/share/JetBrains")
STATE_DIR = env_path("LIQUID_STATE_DIR", "~/.local/share/jetbrains-liquid")
STATE = STATE_DIR / "install-state.json"


def sha256(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def load_state():
    if STATE.exists():
        return json.loads(STATE.read_text())
    return {"installed": []}


def save_state(state):
    STATE_DIR.mkdir(parents=True, exist_ok=True)
    tmp = STATE.with_suffix(".tmp")
    tmp.write_text(json.dumps(state, indent=2) + "\n")
    tmp.replace(STATE)


def plugin_version():
    xml = (HERE / "plugin/resources/META-INF/plugin.xml").read_text()
    return re.search(r"<version>([^<]+)</version>", xml).group(1)


def find_ides(only):
    ides = []
    if not APPS.is_dir():
        return ides
    for app in sorted(APPS.iterdir()):
        info_file = app / "product-info.json"
        if not info_file.is_file() or (only and app.name not in only):
            continue
        info = json.loads(info_file.read_text())
        ides.append((app.name, info.get("name", app.name), info.get("buildNumber", "?"), info.get("dataDirectoryName")))
    return ides


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("zip", nargs="?", help="plugin zip (default: dist/jetbrains-liquid-<version>.zip)")
    ap.add_argument("--only", help="comma-separated Toolbox app names, e.g. pycharm,goland")
    args = ap.parse_args()

    zip_path = Path(args.zip) if args.zip else HERE / "dist" / f"jetbrains-liquid-{plugin_version()}.zip"
    if not zip_path.is_file():
        sys.exit(f"error: {zip_path} not found; run ./build.sh first")
    only = set(args.only.split(",")) if args.only else None

    state = load_state()
    ours = {e["target"]: e for e in state["installed"]}
    installed_any = False
    for app, name, build, data_dir in find_ides(only):
        if not build.startswith(TARGET_BUILD_PREFIX) or not data_dir:
            print(f"skip   {name} ({build}): this plugin targets platform {TARGET_BUILD_PREFIX}x")
            continue
        target = DATA / data_dir / PLUGIN_DIR_NAME
        jar = target / JAR_REL
        if target.exists():
            entry = ours.get(str(target))
            if entry is None:
                print(f"refuse {name}: {target} exists and was not installed by this script")
                continue
            if not jar.is_file() or sha256(jar) != entry["sha256"]:
                print(f"refuse {name}: {target} was changed after installation")
                continue
            shutil.rmtree(target)
        target.parent.mkdir(parents=True, exist_ok=True)
        with tempfile.TemporaryDirectory(dir=target.parent) as tmp:
            with zipfile.ZipFile(zip_path) as z:
                z.extractall(tmp)
            (Path(tmp) / PLUGIN_DIR_NAME).replace(target)
        entry = {"ide": app, "name": name, "build": build, "target": str(target), "sha256": sha256(jar)}
        ours[str(target)] = entry
        installed_any = True
        print(f"ok     {name} ({build}) -> {target}")

    state["installed"] = sorted(ours.values(), key=lambda e: e["target"])
    save_state(state)
    if installed_any:
        print("Restart each IDE (File | Exit, then start it again). Rollback: python3 rollback.py")


if __name__ == "__main__":
    main()
