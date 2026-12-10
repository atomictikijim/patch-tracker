#!/usr/bin/env python3
"""Build `docs/getting-started.pdf` from `docs/getting-started.md` and its pictures.

The guide stays the single source of truth: this reads the markdown, lays the pictures out two to a
row (Android left, iPhone right, each with the alt text as a caption), and prints the page with the
Chrome or Edge that is already installed. Nothing extra to install.

Usage: python docs/build-manual.py [--html-only]

The generated HTML lives beside the markdown, so the markdown's own `screenshots/...` paths resolve.
"""

import html
import os
import re
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
MD = os.path.join(HERE, "getting-started.md")
PDF = os.path.join(HERE, "getting-started.pdf")
HTML = os.path.join(HERE, "getting-started.manual.html")
PRINT_JS = os.path.join(HERE, "print-pdf.mjs")
BROWSERS = [
    r"C:/Program Files/Google/Chrome/Application/chrome.exe",
    r"C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
]

CSS = """
@page { size: A4; margin: 16mm 15mm 16mm; }
* { box-sizing: border-box; }
body { font: 10.5pt/1.5 "Segoe UI", system-ui, sans-serif; color: #16181d; margin: 0; }
h1, h2, h3 { color: #12305e; line-height: 1.25; }
h1 { font-size: 24pt; margin: 0 0 6mm; }
h2 { font-size: 15pt; margin: 9mm 0 3mm; padding-bottom: 1.5mm; border-bottom: 1px solid #d6dbe4;
     page-break-after: avoid; }
h3 { font-size: 12pt; margin: 6mm 0 2mm; }
p { margin: 0 0 2.4mm; }
code { font-family: Consolas, "Courier New", monospace; font-size: 9.5pt; background: #f1f3f7;
       padding: 0 1px; border-radius: 2px; }
a { color: #12305e; text-decoration: none; }
hr { border: 0; border-top: 1px solid #dfe3ea; margin: 6mm 0; }
table { border-collapse: collapse; width: 100%; margin: 2.5mm 0 4mm; font-size: 9.5pt;
        page-break-inside: avoid; }
th, td { border: 1px solid #d6dbe4; padding: 1.6mm 2mm; text-align: left; vertical-align: top; }
th { background: #eef1f7; }
blockquote { margin: 2mm 0 4mm; padding: 2mm 3mm; border-left: 3px solid #c8d2e4;
             background: #f7f8fb; color: #3a4356; }
.item { margin: 0 0 1.6mm; padding-left: 7mm; text-indent: -7mm; }
.item .marker { display: inline-block; width: 7mm; text-indent: 0; color: #12305e; }
.shots { display: flex; gap: 4mm; align-items: flex-start; margin: 3mm 0 4mm;
         page-break-inside: avoid; }
.shots figure { margin: 0; flex: 1 1 0; min-width: 0; }
.shots img { display: block; width: 100%; height: auto; max-height: 122mm; object-fit: contain;
             border: 1px solid #d6dbe4; border-radius: 2mm; }
.shots figcaption { font-size: 8.5pt; color: #5a6478; margin-top: 1.2mm; }
img { max-width: 100%; }
.cover { text-align: center; padding-top: 55mm; page-break-after: always; }
.cover h1 { font-size: 30pt; margin-bottom: 4mm; }
.cover .sub { font-size: 13pt; color: #3a4356; }
.cover .meta { margin-top: 38mm; font-size: 10pt; color: #5a6478; }
.cover .note { margin: 12mm 18mm 0; font-size: 9.5pt; color: #5a6478; text-align: left; }
"""

IMAGE = re.compile(r"!\[([^\]]*)\]\(([^)]+)\)")
LINK = re.compile(r"\[([^\]]+)\]\(([^)]+)\)")
STRONG = re.compile(r"\*\*([^*]+)\*\*")
BULLET = re.compile(r"^(\s*)[-*]\s+(.*)$")
NUMBERED = re.compile(r"^(\s*)(\d+)[.)]\s+(.*)$")
RULE = re.compile(r"^-{3,}$")


def inline(text):
    """The markdown's inline bits, as HTML. Code spans are handled first and kept verbatim."""
    pieces = re.split(r"(`[^`]+`)", text)
    out = []
    for piece in pieces:
        if piece.startswith("`") and piece.endswith("`") and len(piece) > 2:
            out.append("<code>%s</code>" % html.escape(piece[1:-1], quote=False))
            continue
        escaped = html.escape(piece, quote=False)
        escaped = IMAGE.sub(
            lambda m: '<img src="%s" alt="%s">' % (m.group(2), html.escape(m.group(1), True)),
            escaped,
        )
        escaped = LINK.sub(
            lambda m: '<a href="%s">%s</a>' % (m.group(2), m.group(1)), escaped
        )
        escaped = STRONG.sub(lambda m: "<strong>%s</strong>" % m.group(1), escaped)
        out.append(escaped)
    return "".join(out)


def shots(pictures):
    """One row of pictures: `<figure>` per picture, alt text as the caption."""
    figures = [
        '<figure><img src="%s"><figcaption>%s</figcaption></figure>'
        % (src, html.escape(alt, quote=False))
        for alt, src in pictures
    ]
    return '<div class="shots">%s</div>' % "".join(figures)


def item(marker, depth, text):
    """One bullet or numbered line, indented by depth. Flat markup, so it cannot nest wrong."""
    return '<div class="item" style="margin-left:%dmm"><span class="marker">%s</span>%s</div>' % (
        depth * 5,
        marker,
        inline(text),
    )


def convert(markdown):
    lines = markdown.splitlines()
    out, i = [], 0

    while i < len(lines):
        line = lines[i]
        stripped = line.strip()

        if not stripped:
            i += 1
            continue

        if stripped.startswith("```"):
            i += 1
            code = []
            while i < len(lines) and not lines[i].strip().startswith("```"):
                code.append(html.escape(lines[i], quote=False))
                i += 1
            i += 1
            out.append("<pre><code>%s</code></pre>" % "\n".join(code))
            continue

        if RULE.match(stripped):
            out.append("<hr>")
            i += 1
            continue

        if stripped.startswith("#"):
            level = len(stripped) - len(stripped.lstrip("#"))
            out.append("<h%d>%s</h%d>" % (level, inline(stripped[level:].strip()), level))
            i += 1
            continue

        if stripped.startswith(">"):
            quoted = []
            while i < len(lines) and lines[i].strip().startswith(">"):
                quoted.append(lines[i].strip().lstrip(">").strip())
                i += 1
            out.append("<blockquote><p>%s</p></blockquote>" % inline(" ".join(quoted)))
            continue

        if stripped.startswith("|"):
            rows = []
            while i < len(lines) and lines[i].strip().startswith("|"):
                rows.append([c.strip() for c in lines[i].strip().strip("|").split("|")])
                i += 1
            head, body = rows[0], [r for r in rows[2:] if r]
            table = ["<table><thead><tr>%s</tr></thead><tbody>"
                     % "".join("<th>%s</th>" % inline(c) for c in head)]
            for row in body:
                table.append("<tr>%s</tr>" % "".join("<td>%s</td>" % inline(c) for c in row))
            table.append("</tbody></table>")
            out.append("".join(table))
            continue

        # A run of picture-only lines becomes one row of pictures, Android beside iPhone. The
        # markdown puts a blank line between the two phones' pictures, so blanks are allowed as long
        # as another picture follows.
        pictures = []
        while i < len(lines):
            candidate = lines[i].strip()
            match = IMAGE.fullmatch(candidate)
            if not match:
                break
            pictures.append((match.group(1), match.group(2)))
            i += 1
            if len(pictures) == 2:      # one row is one step: Android beside iPhone
                break
            look = i
            while look < len(lines) and not lines[look].strip():
                look += 1
            if look < len(lines) and IMAGE.fullmatch(lines[look].strip()):
                i = look
        if pictures:
            out.append(shots(pictures))
            continue

        bullet = BULLET.match(line)
        if bullet:
            out.append(item("&bull;", len(bullet.group(1)) // 2, bullet.group(2)))
            i += 1
            continue

        numbered = NUMBERED.match(line)
        if numbered:
            out.append(item(numbered.group(2) + ".", len(numbered.group(1)) // 2,
                             numbered.group(3)))
            i += 1
            continue

        # Plain paragraph: join the wrapped lines, stop at the next block.
        paragraph = [stripped]
        i += 1
        while i < len(lines):
            nxt = lines[i].strip()
            if (not nxt or nxt.startswith(("#", ">", "|", "![", "```"))
                    or RULE.match(nxt) or BULLET.match(lines[i]) or NUMBERED.match(lines[i])):
                break
            paragraph.append(nxt)
            i += 1
        text = " ".join(paragraph)
        if IMAGE.fullmatch(text):
            match = IMAGE.fullmatch(text)
            out.append(shots([(match.group(1), match.group(2))]))
        else:
            out.append("<p>%s</p>" % inline(text))

    return "\n".join(out)


def build_html(markdown):
    title = "Patch Tracker"
    for line in markdown.splitlines():
        if line.startswith("# "):
            title = line[2:].strip()
            break

    body = convert(markdown)
    cover_heading = "<h1>%s</h1>" % inline(title)
    if body.startswith(cover_heading):          # the cover already gives the title
        body = body[len(cover_heading):]

    cover = (
        '<section class="cover"><h1>{title}</h1>'
        '<div class="sub">A step-by-step manual for league reps</div>'
        '<div class="meta">Android and iPhone &middot; 10 December 2026 &middot; version 0.1.18</div>'
        '<p class="note">Every player, team and session in the pictures is made up. No real token '
        "or report link appears anywhere in this manual.</p></section>"
    ).format(title=html.escape(title, quote=False))

    return (
        "<!doctype html><html><head><meta charset='utf-8'><title>{title}</title>"
        "<style>{css}</style></head><body>{cover}{body}</body></html>"
    ).format(title=html.escape(title, quote=False), css=CSS, cover=cover, body=body)


def find_browser():
    for path in BROWSERS:
        if os.path.exists(path):
            return path
    raise SystemExit("No Chrome or Edge found to print the PDF.")


def main():
    with open(MD, encoding="utf-8") as handle:
        markdown = handle.read()

    page = build_html(markdown)
    with open(HTML, "w", encoding="utf-8") as handle:
        handle.write(page)
    print("wrote", HTML)

    if "--html-only" in sys.argv:
        return 0

    print_pdf(find_browser())
    print("wrote %s (%.0f KB)" % (PDF, os.path.getsize(PDF) / 1024))
    return 0


def print_pdf(browser):
    """Print with page numbers. `print-pdf.mjs` drives Chrome's debugging port, because the command
    line cannot set a footer; without node it falls back to the plain print, with a warning."""
    if os.path.exists(PDF):
        os.remove(PDF)

    if shutil.which("node") and os.path.exists(PRINT_JS):
        result = subprocess.run(
            ["node", PRINT_JS, HTML, PDF, browser], capture_output=True, text=True
        )
        if os.path.exists(PDF):
            return
        print(result.stdout[-2000:])
        print(result.stderr[-2000:])
        raise SystemExit("Node could not print the PDF.")

    print("warning: node was not found, so this PDF has no page numbers")
    result = subprocess.run(
        [
            browser,
            "--headless=new",
            "--disable-gpu",
            "--no-sandbox",
            "--no-pdf-header-footer",
            "--virtual-time-budget=20000",
            "--print-to-pdf=" + PDF,
            "file:///" + HTML.replace("\\", "/"),
        ],
        capture_output=True,
        text=True,
    )
    if not os.path.exists(PDF):
        print(result.stdout[-2000:])
        print(result.stderr[-2000:])
        raise SystemExit("The browser did not write the PDF.")


if __name__ == "__main__":
    sys.exit(main())
