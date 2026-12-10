#!/usr/bin/env python3
"""Check the iPhone/iPad screenshots `ios-ci` publishes, then copy them into this folder.

The Codemagic artifact holds `app-ios-NN-<step>.png` files. This checks that every picture the
guide points at is there, that none is a stub, and only then copies them beside the Android ones.
Missing or empty files are named, and nothing is copied in that case, so the guide never gains a
broken image link.

Usage: import-ios-screenshots.py <artifact-folder-or-zip> [output-dir]
"""

import os
import shutil
import sys
import tempfile
import zipfile

EXPECTED = [
    "app-ios-01-icon",
    "app-ios-02-five-tabs",
    "app-ios-03-players",
    "app-ios-04-add-player",
    "app-ios-05-team",
    "app-ios-06-sessions",
    "app-ios-07-add-award",
    "app-ios-08-owed-row",
    "app-ios-09-fulfill",
    "app-ios-10-gear",
    "app-ios-11-reporting-empty",
    "app-ios-12-reporting-filled",
    "app-ios-13-sync",
    "app-ios-14-export",
    "app-ios-15-restore",
]
# A picture narrower than this is a placeholder or a broken export, not a screen.
MIN_WIDTH = 600
HERE = os.path.dirname(os.path.abspath(__file__))


def find_pngs(root):
    """Every `app-ios-*.png` under `root`, keyed by file name without `.png`."""
    found = {}
    for base, _, files in os.walk(root):
        for name in files:
            if name.startswith("app-ios-") and name.endswith(".png"):
                found.setdefault(name[: -len(".png")], os.path.join(base, name))
    return found


def main(source, out_dir):
    if not os.path.exists(source):
        print("No such file or folder: %s" % source)
        return 2

    temp = None
    if zipfile.is_zipfile(source):
        temp = tempfile.mkdtemp(prefix="patch-tracker-ios-shots-")
        with zipfile.ZipFile(source) as archive:
            archive.extractall(temp)
        source = temp

    try:
        found = find_pngs(source)
        missing = [name for name in EXPECTED if name not in found]
        if missing:
            print("Not importing: %d of %d pictures are missing." % (len(missing), len(EXPECTED)))
            for name in missing:
                print("  missing: " + name + ".png")
            print("Everything else was found in %s, so nothing was copied." % source)
            return 1

        # Check the size before copying anything, so a half-written export is caught too.
        from PIL import Image

        too_small = []
        for name in EXPECTED:
            with Image.open(found[name]) as image:
                if image.width < MIN_WIDTH:
                    too_small.append("%s (%dpx wide)" % (name, image.width))
        if too_small:
            print("Not importing: these pictures look like stubs, not screens.")
            for entry in too_small:
                print("  " + entry)
            return 1

        os.makedirs(out_dir, exist_ok=True)
        for name in EXPECTED:
            shutil.copyfile(found[name], os.path.join(out_dir, name + ".png"))
        print("Copied %d pictures to %s" % (len(EXPECTED), out_dir))
        for name in EXPECTED:
            print("  " + name + ".png")
        print("\nNext: replace the iPhone placeholders in docs/getting-started.md with image links.")
        return 0
    finally:
        if temp:
            shutil.rmtree(temp, ignore_errors=True)


if __name__ == "__main__":
    if len(sys.argv) not in (2, 3):
        print(__doc__)
        sys.exit(2)
    sys.exit(main(sys.argv[1], sys.argv[2] if len(sys.argv) == 3 else HERE))
