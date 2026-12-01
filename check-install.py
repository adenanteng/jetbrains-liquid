#!/usr/bin/env python3
"""Exercise install.py and rollback.py in a disposable directory (fake Toolbox apps + data home)."""
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent


def run(script, env, *args, ok=True):
    p = subprocess.run([sys.executable, str(HERE / script), *args], env=env, capture_output=True, text=True)
    if ok and p.returncode != 0:
        sys.exit(f"FAIL {script} {args}: {p.stdout}{p.stderr}")
    return p


def check(cond, what):
    if not cond:
        sys.exit(f"FAIL {what}")
    print(f"ok   {what}")


def main():
    zips = sorted((HERE / "dist").glob("jetbrains-liquid-*.zip"))
    if not zips:
        sys.exit("run ./build.sh first")
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        apps, data, state = tmp / "apps", tmp / "data", tmp / "state"
        for app, build, ddn in [("pycharm", "263.7307.351", "PyCharm2026.3"), ("goland", "263.7307.354", "GoLand2026.3"),
                                ("android-studio", "253.30387.90", "AndroidStudio2025.3")]:
            (apps / app).mkdir(parents=True)
            (apps / app / "product-info.json").write_text(json.dumps({"name": app, "buildNumber": build, "dataDirectoryName": ddn}))
        foreign = data / "GoLand2026.3" / "jetbrains-liquid"
        foreign.mkdir(parents=True)
        (foreign / "keep.txt").write_text("not ours")
        env = dict(os.environ, JB_TOOLBOX_APPS=str(apps), JB_DATA_HOME=str(data), LIQUID_STATE_DIR=str(state))

        out = run("install.py", env).stdout
        py_jar = data / "PyCharm2026.3/jetbrains-liquid/lib/jetbrains-liquid.jar"
        check(py_jar.is_file(), "installs into the 263 IDE's user plugin dir")
        check("refuse goland" in out and (foreign / "keep.txt").is_file(), "refuses a pre-existing plugin dir it did not install")
        check(not (data / "AndroidStudio2025.3").exists() and "skip   android-studio" in out, "skips other platform builds")
        check(len(json.loads((state / "install-state.json").read_text())["installed"]) == 1, "records exactly what it installed")

        out = run("install.py", env, "--only", "pycharm").stdout
        check("ok     pycharm" in out and py_jar.is_file(), "reinstall over its own copy is allowed")

        py_jar.write_bytes(py_jar.read_bytes() + b"x")
        p = run("rollback.py", env, ok=False)
        check(p.returncode != 0 and py_jar.is_file(), "rollback refuses an edited copy")
        out = run("install.py", env, "--only", "pycharm").stdout
        check("refuse pycharm" in out, "install refuses to overwrite an edited copy")

        py_jar.unlink()
        (data / "PyCharm2026.3/jetbrains-liquid").rename(tmp / "moved")
        run("install.py", env, "--only", "pycharm")
        run("rollback.py", env)
        check(not (data / "PyCharm2026.3/jetbrains-liquid").exists(), "rollback removes its copy")
        check(not (state / "install-state.json").exists(), "rollback clears the install state")
        check((foreign / "keep.txt").is_file(), "rollback leaves foreign plugin dirs alone")
    print("check-install: all passed")


if __name__ == "__main__":
    main()
