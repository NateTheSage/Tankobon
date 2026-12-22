"""Tankobon : F-Droid's own checks, as its build server runs them.

    python3 .github/scripts/fdroid_check.py lint
    python3 .github/scripts/fdroid_check.py source <clean checkout with submodules>
    python3 .github/scripts/fdroid_check.py apk <release APK>

The metadata is docs/tankobon/fdroid/<package ID>.yml. The source scan uses its recipe
(scandelete / scanignore of the first build), so the recipe has one home. scandelete
deletes files in the checkout it scans: give it a throwaway one.
Exits non-zero when a check finds problems.
"""
import glob
import logging
import os
import shutil
import subprocess
import sys
import tempfile

import yaml
from fdroidserver import common, metadata, scanner

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
[META] = glob.glob(os.path.join(REPO, "docs", "tankobon", "fdroid", "*.yml"))
APP_ID = os.path.basename(META)[:-4]


def setup():
    logging.basicConfig(level=logging.WARNING, format="%(levelname)s %(message)s")
    common.config = {}
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk:
        common.config["sdk_path"] = sdk
    common.options = type("O", (), {"verbose": False, "json": False, "exit_code": False})()


def lint():
    """fdroid lint and rewritemeta on the metadata, in a minimal fdroiddata layout"""
    with tempfile.TemporaryDirectory() as d:
        os.makedirs(os.path.join(d, "metadata"))
        os.makedirs(os.path.join(d, "config"))
        shutil.copy(META, os.path.join(d, "metadata"))
        with open(os.path.join(d, "config", "antiFeatures.yml"), "w") as f:
            f.write("NSFW:\n  name: NSFW\nNonFreeNet:\n  name: Non-Free Network Services\n")
        with open(os.path.join(d, "config", "categories.yml"), "w") as f:
            f.write("Reading:\n  name: Reading\n")
        rc = subprocess.call(["fdroid", "lint", APP_ID], cwd=d)
        before = open(META).read()
        rc |= subprocess.call(["fdroid", "rewritemeta", APP_ID], cwd=d)
        after = open(os.path.join(d, "metadata", APP_ID + ".yml")).read()
        if before != after:
            print("rewritemeta would reformat the metadata:")
            sys.stdout.writelines(__import__("difflib").unified_diff(
                before.splitlines(True), after.splitlines(True), "before", "after"))
            rc = 1
        return rc


def source(path):
    setup()
    with open(META) as f:
        first = yaml.safe_load(f)["Builds"][0]
    build = metadata.Build()
    build.scandelete = first.get("scandelete", [])
    build.scanignore = first.get("scanignore", [])
    # scan_source matches the recipe against paths built from this one: "." matches nothing
    problems = scanner.scan_source(os.path.abspath(path), build)
    print("Source scan problems:", problems)
    return 1 if problems else 0


def apk(path):
    setup()
    problems = scanner.scan_binary(path)
    print("APK scan problems:", problems)
    return 1 if problems else 0


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else ""
    if cmd == "lint":
        sys.exit(lint())
    if cmd in ("source", "apk") and len(sys.argv) == 3:
        sys.exit(source(sys.argv[2]) if cmd == "source" else apk(sys.argv[2]))
    sys.exit(__doc__)
