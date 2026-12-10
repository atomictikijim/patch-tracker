#!/usr/bin/env python3
"""Draw `app-android-11`, `-12` and `-15` from a screenshot of the Android Settings page.

Why this exists: the Settings page on the tablet that took the other Android pictures holds the
league owner's own report link, token, name, player number and divisions, and typing a made-up token
there would overwrite the real one (the sheet keeps only its hash, so it cannot be recovered). These
three pictures therefore keep the real screen's layout and colours and replace the text inside the
boxes with made-up values.

Requirement: the source must be a 1200x2000 screenshot of the **Settings** screen scrolled so the
**League Reporting** heading is at y≈534, as in the 2026-12-10 capture. Check the crops at the end
of this file against the output before using them.

Usage: render-android-settings.py <settings-screenshot.png> <output-dir>

Read the source once to confirm the field boxes below still line up; if the app's layout changed,
re-measure them. The output carries no value from the source except the screen's own static labels
and hints, which are the app's text, not the rep's.
"""

import os
import sys

from PIL import Image, ImageDraw, ImageFont

FONT = "C:/Windows/Fonts/segoeui.ttf"  # close to the app's Roboto at this size
SIZE = 34
# Each field's interior (left, top, right, bottom) and where its text starts.
FIELDS = {
    "url": ((56, 620, 1144, 700), (60, 648)),
    "token": ((56, 806, 1144, 876), (60, 806)),
    "number": ((56, 1052, 1144, 1120), (60, 1060)),
    "name": ((56, 1218, 1144, 1280), (60, 1224)),
    "divisions": ((56, 1376, 1144, 1446), (60, 1388)),
}
URL_FAKE = "https://script.google.com/macros/s/FAKE-not-a-real-id/exec"
URL_HINT = "https://script.google.com/macros/s/\u2026/exec"
TOKEN_MASK = "\u2022" * 40
VALUE_COLOUR = (233, 238, 246)      # the app's normal field text
HINT_COLOUR = (122, 133, 152)       # the app's hint text


def main(source, out_dir):
    os.makedirs(out_dir, exist_ok=True)
    img = Image.open(source).convert("RGB")
    fill = img.getpixel((1120, 680))  # an empty part of the URL box: its own fill colour
    font = ImageFont.truetype(FONT, SIZE)

    def cleared(*keys):
        out = img.copy()
        draw = ImageDraw.Draw(out)
        for key in keys:
            draw.rectangle(FIELDS[key][0], fill=fill)
        return out, draw

    def write(draw, key, text, colour):
        draw.text(FIELDS[key][1], text, font=font, fill=colour)

    def save(image, crop, name):
        image.crop(crop).save(os.path.join(out_dir, name))
        print(name)

    empty, draw = cleared("url", "token")
    write(draw, "url", URL_HINT, HINT_COLOUR)
    write(draw, "token", "", VALUE_COLOUR)
    save(empty, (0, 500, 1200, 1000), "app-android-11-reporting-empty.png")

    filled, draw = cleared("url", "token")
    write(draw, "url", URL_FAKE, VALUE_COLOUR)
    write(draw, "token", TOKEN_MASK, VALUE_COLOUR)
    save(filled, (0, 500, 1200, 1000), "app-android-12-reporting-filled.png")

    restore, draw = cleared("url", "token", "number", "name", "divisions")
    write(draw, "number", "12345", HINT_COLOUR)
    write(draw, "name", "Dana", HINT_COLOUR)
    write(draw, "divisions", "012, 034", HINT_COLOUR)
    save(restore, (0, 980, 1200, 1860), "app-android-15-restore.png")


if __name__ == "__main__":
    if len(sys.argv) != 3:
        print(__doc__)
        sys.exit(2)
    main(sys.argv[1], sys.argv[2])
