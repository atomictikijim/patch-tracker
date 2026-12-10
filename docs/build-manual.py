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
import tempfile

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
.item.toc { display: flex; align-items: baseline; padding-left: 0; text-indent: 0; }
.item.toc .marker { flex: 0 0 7mm; }
.item.toc .tocname { flex: 0 1 auto; }
.item.toc .dots { flex: 1 1 8mm; min-width: 5mm; margin: 0 2mm 1.3mm;
                  border-bottom: 1px dotted #9aa4b8; }
.item.toc .pageref { flex: 0 0 auto; color: #12305e; font-variant-numeric: tabular-nums; }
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
LINK = re.compile(r"(!?)\[([^\[\]]*)\]\(([^)]+)\)")
CONTENTS_LINK = re.compile(r"^\[([^\]]+)\]\(#[^)]+\)$")
STRONG = re.compile(r"\*\*([^*]+)\*\*")
BULLET = re.compile(r"^(\s*)[-*]\s+(.*)$")
NUMBERED = re.compile(r"^(\s*)(\d+)[.)]\s+(.*)$")
RULE = re.compile(r"^-{3,}$")


def emphasis(text):
    """Code spans, kept verbatim, and bold, in plain text."""
    out = []
    for piece in re.split(r"(`[^`]+`)", text):
        if piece.startswith("`") and piece.endswith("`") and len(piece) > 2:
            out.append("<code>%s</code>" % html.escape(piece[1:-1], quote=False))
        else:
            escaped = html.escape(piece, quote=False)
            out.append(STRONG.sub(lambda m: "<strong>%s</strong>" % m.group(1), escaped))
    return "".join(out)


def inline(text):
    """The markdown's inline bits, as HTML. Links and pictures are cut out first, because a link's
    text may itself be a code span (`[`file.md`](file.md)`); code and bold are done inside each
    piece, so the two cannot swallow each other's markers."""
    out, end = [], 0
    for match in LINK.finditer(text):
        out.append(emphasis(text[end:match.start()]))
        if match.group(1):                       # ![...](...): a picture inside the text
            out.append('<img src="%s" alt="%s">'
                       % (match.group(3), html.escape(match.group(2), True)))
        else:
            out.append('<a href="%s">%s</a>'
                       % (html.escape(match.group(3), True), emphasis(match.group(2))))
        end = match.end()
    out.append(emphasis(text[end:]))
    return "".join(out)


def shots(pictures):
    """One row of pictures: `<figure>` per picture, alt text as the caption."""
    figures = [
        '<figure><img src="%s"><figcaption>%s</figcaption></figure>'
        % (src, html.escape(alt, quote=False))
        for alt, src in pictures
    ]
    return '<div class="shots">%s</div>' % "".join(figures)


def strip_links(text):
    """Plain text of a label: no markdown links, no bold marks."""
    return LINK.sub(lambda m: m.group(2), text).replace("**", "").strip()


def toc_row(marker, text, label, pages):
    """One Contents line: the title, a dotted leader, then the page that part starts on. The
    outline names a heading with its number ("1. Open the app"), so the marker is part of the key."""
    pages = pages or {}
    name = strip_links(label)
    page = pages.get("%s %s" % (marker, name)) or pages.get(name)
    if pages and not page:
        raise SystemExit("no page number for the Contents entry %r" % name)
    return (
        '<div class="item toc"><span class="marker">%s</span><span class="tocname">%s</span>'
        '<span class="dots"></span><span class="pageref">%s</span></div>'
        % (marker, inline(text), page if page else "")
    )


def item(marker, depth, text):
    """One bullet or numbered line, indented by depth. Flat markup, so it cannot nest wrong."""
    return '<div class="item" style="margin-left:%dmm"><span class="marker">%s</span>%s</div>' % (
        depth * 5,
        marker,
        inline(text),
    )


def convert(markdown, pages=None):
    """The markdown as HTML. `pages` maps a heading to the page it starts on, for the Contents."""
    lines = markdown.splitlines()
    out, i = [], 0
    in_contents = False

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
            heading = stripped[level:].strip()
            in_contents = strip_links(heading).rstrip(".").lower() == "contents"
            out.append("<h%d>%s</h%d>" % (level, inline(heading), level))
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
            link = CONTENTS_LINK.match(numbered.group(3).strip())
            if in_contents and link:
                out.append(toc_row(numbered.group(2) + ".", numbered.group(3), link.group(1),
                                   pages))
            else:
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


def build_html(markdown, pages=None):
    title = "Patch Tracker"
    for line in markdown.splitlines():
        if line.startswith("# "):
            title = line[2:].strip()
            break

    body = convert(markdown, pages)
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


PDF_OBJECT = re.compile(rb"(\d+)\s+0\s+obj(.*?)endobj", re.S)
PDF_TITLE = re.compile(rb"/Title\s*(\((?:\\.|[^\\)])*\)|<[0-9A-Fa-f\s]*>)", re.S)
PDF_DEST = re.compile(rb"/Dest\s*\[\s*(?:(\d+)\s+0\s+R|(\d+))", re.S)
PDF_KIDS = re.compile(rb"/Kids\s*\[(.*?)\]", re.S)


def pdf_text(raw):
    """A PDF text string: hex UTF-16, or a literal with backslash escapes."""
    if raw.startswith(b"<"):
        digits = re.sub(rb"[^0-9A-Fa-f]", b"", raw[1:-1])
        data = bytes.fromhex(digits.decode("ascii"))
        if data.startswith(b"\xfe\xff"):
            return data[2:].decode("utf-16-be", "replace")
        return data.decode("latin-1")
    body, out, i = raw[1:-1], [], 0
    simple = {b"n": b"\n", b"r": b"\r", b"t": b"\t", b"b": b"\b", b"f": b"\f"}
    while i < len(body):
        char = body[i:i + 1]
        if char != b"\\":
            out.append(char)
            i += 1
            continue
        nxt = body[i + 1:i + 2]
        octal = re.match(rb"[0-7]{1,3}", body[i + 1:])
        if nxt in simple:
            out.append(simple[nxt])
            i += 2
        elif octal:
            out.append(bytes([int(octal.group(), 8) & 0xFF]))
            i += 1 + len(octal.group())
        else:
            out.append(nxt)
            i += 2
    return b"".join(out).decode("utf-8", "replace")


def page_numbers(objects):
    """Page object number -> 1-based page number, in the order the /Pages tree lists them."""
    order = {}
    roots = [n for n, body in objects.items()
             if re.search(rb"/Type\s*/Pages\b", body) and b"/Parent" not in body]

    def walk(number):
        body = objects.get(number, b"")
        kids = PDF_KIDS.search(body)
        if kids:
            for kid in re.findall(rb"(\d+)\s+0\s+R", kids.group(1)):
                walk(int(kid))
        elif re.search(rb"/Type\s*/Page\b", body):
            order[number] = len(order) + 1

    for root in roots[:1]:
        walk(root)
    return order


def tidy_title(title):
    """Chrome names a heading twice in the outline when it starts a page (parts 4 and 11 here);
    keep one copy, so the Contents can look it up."""
    title = title.strip()
    half = len(title) // 2
    if len(title) % 2 == 0 and half and title[:half] == title[half:]:
        return title[:half].strip()
    return title


def outline_pages(pdf_path):
    """Heading -> the page it starts on, read from the outline Chrome writes for the PDF."""
    if not os.path.exists(pdf_path):
        return {}
    with open(pdf_path, "rb") as handle:
        data = handle.read()

    objects = {int(number): body for number, body in PDF_OBJECT.findall(data)}
    numbers = page_numbers(objects)

    found = {}
    for body in objects.values():
        title, dest = PDF_TITLE.search(body), PDF_DEST.search(body)
        if not title or not dest:
            continue
        page = numbers.get(int(dest.group(1))) if dest.group(1) else int(dest.group(2)) + 1
        if not page:
            continue
        found.setdefault(tidy_title(pdf_text(title.group(1))), page)
    return found


def write_html(markdown, pages):
    page = build_html(markdown, pages)
    with open(HTML, "w", encoding="utf-8") as handle:
        handle.write(page)
    print("wrote", HTML)


def find_browser():
    for path in BROWSERS:
        if os.path.exists(path):
            return path
    raise SystemExit("No Chrome or Edge found to print the PDF.")


def main():
    with open(MD, encoding="utf-8") as handle:
        markdown = handle.read()

    if "--html-only" in sys.argv:
        write_html(markdown, {})
        return 0

    browser = find_browser()

    # Two prints: the first, without numbers, tells us the page each heading lands on (read from
    # the outline Chrome writes); the second puts those numbers in the Contents and is the manual.
    # The numbers are then checked against the finished PDF, so a number cannot point at the wrong
    # page; a third print happens only if adding a number somehow moved a heading.
    write_html(markdown, {})
    trial = os.path.join(tempfile.gettempdir(), "patch-tracker-manual-trial.pdf")
    print_pdf(browser, trial)
    pages = outline_pages(trial)
    if os.path.exists(trial):
        os.remove(trial)

    if not pages:
        print("warning: the page numbers could not be read, so the Contents list has none")
        print_pdf(browser)
        print("wrote %s (%.0f KB)" % (PDF, os.path.getsize(PDF) / 1024))
        return 0

    for _ in range(3):
        write_html(markdown, pages)
        print_pdf(browser)
        seen = outline_pages(PDF)
        if seen == pages:
            break
        pages = seen
    else:
        raise SystemExit("the page numbers did not settle: the Contents list moved its own pages")

    print("wrote %s (%.0f KB)" % (PDF, os.path.getsize(PDF) / 1024))
    for title, page in pages.items():
        print("  page %-3d %s" % (page, title))
    return 0


def print_pdf(browser, target=None):
    """Print with page numbers. `print-pdf.mjs` drives Chrome's debugging port, because the command
    line cannot set a footer; without node it falls back to the plain print, with a warning."""
    target = target or PDF
    if os.path.exists(target):
        os.remove(target)

    if shutil.which("node") and os.path.exists(PRINT_JS):
        result = subprocess.run(
            ["node", PRINT_JS, HTML, target, browser], capture_output=True, text=True
        )
        if os.path.exists(target):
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
            "--print-to-pdf=" + target,
            "file:///" + HTML.replace("\\", "/"),
        ],
        capture_output=True,
        text=True,
    )
    if not os.path.exists(target):
        print(result.stdout[-2000:])
        print(result.stderr[-2000:])
        raise SystemExit("The browser did not write the PDF.")


if __name__ == "__main__":
    sys.exit(main())
