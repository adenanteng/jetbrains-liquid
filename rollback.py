#!/usr/bin/env python3
"""Remove every JetBrains Liquid copy recorded by install.py.

A copy whose jar no longer matches the recorded SHA-256 is left in place (it was edited or replaced
after installation). IDE install folders, settings and projects are never touched.
Usage: python3 rollback.py
"""
import shutil
import sys

from install import JAR_REL, STATE, load_state, save_state, sha256
from pathlib import Path


def main():
    state = load_state()
    kept = []
    for entry in state["installed"]:
        target = Path(entry["target"])
        jar = target / JAR_REL
        if not target.exists():
            print(f"gone   {target}")
        elif jar.is_file() and sha256(jar) == entry["sha256"]:
            shutil.rmtree(target)
            print(f"removed {target}")
        else:
            print(f"refuse {target}: changed after installation, remove it by hand if intended")
            kept.append(entry)
    if kept:
        state["installed"] = kept
        save_state(state)
        sys.exit(1)
    if STATE.exists():
        STATE.unlink()
    print("Rollback complete. Restart the IDEs to unload the plugin.")


if __name__ == "__main__":
    main()
