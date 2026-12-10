#!/usr/bin/env python3
"""Rename the screenshot attachments `NewRepGuideScreenshots` produced.

`xcrun xcresulttool export attachments` writes each attachment under a generated file name and
describes it in `manifest.json`. This copies the ones the guide wants into a flat folder, using the
attachment's own name (`app-ios-02-five-tabs`), so the files can go straight into
`docs/screenshots/` without a rename by hand.

Usage: rename-screenshot-attachments.py <exported-dir> <output-dir>
"""

import json
import os
import re
import shutil
import sys

PREFIX = "app-ios-"
# Newer Xcode writes the attachment's UUID into the file name, even in the manifest:
# `app-ios-03-players_0_2B4187E4-2423-4596-827E-887097332843.png`.
UUID_SUFFIX = re.compile(r"_\d+_[0-9A-Fa-f-]{16,}$")


def attachment_name(file_name):
    """`app-ios-03-players_0_2B41….png` -> `app-ios-03-players.png`, so names stay exact."""
    stem = file_name[: -len(".png")]
    return UUID_SUFFIX.sub("", stem) + ".png"


def walk(node):
    """Yield every dict in a loaded JSON tree, however deeply the manifest nests it."""
    if isinstance(node, dict):
        yield node
        for value in node.values():
            yield from walk(value)
    elif isinstance(node, list):
        for value in node:
            yield from walk(value)


def main(raw_dir, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    renamed = 0

    manifest = os.path.join(raw_dir, "manifest.json")
    if os.path.exists(manifest):
        with open(manifest, encoding="utf-8") as handle:
            data = json.load(handle)
        for entry in walk(data):
            source = entry.get("exportedFileName")
            name = entry.get("suggestedHumanReadableName") or entry.get("name")
            if not source or not name or not str(name).startswith(PREFIX):
                continue
            path = os.path.join(raw_dir, source)
            if not os.path.exists(path):
                continue
            target = str(name)
            if not target.endswith(".png"):
                target += ".png"
            shutil.copyfile(path, os.path.join(out_dir, target))
            renamed += 1
    else:
        print("warning: no manifest.json in %s" % raw_dir)

    # Files already named properly — the home-screen shot taken with `simctl` — come along too,
    # and anything the manifest pass missed still loses its UUID suffix here.
    for entry in sorted(os.listdir(raw_dir)):
        if entry.startswith(PREFIX) and entry.endswith(".png"):
            shutil.copyfile(os.path.join(raw_dir, entry), os.path.join(out_dir, attachment_name(entry)))

    print("exported %d attachment(s) to %s" % (renamed, out_dir))
    for entry in sorted(os.listdir(out_dir)):
        print("  " + entry)


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(2)
    main(sys.argv[1], sys.argv[2])
