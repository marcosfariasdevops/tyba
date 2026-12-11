#!/usr/bin/env python3
"""Check that every quote in references/ appears on the page its Source line
names, so the catalogue does not drift from the Flatpak and Flathub docs.

    quotes.py [--cache DIR] [references/FILE.md ...]

Each `- Source: <URL>, "quote"` line is checked: the page is fetched with
fppage.py and the quote must appear in it, after both sides drop markup
(reST roles and literals, Markdown emphasis, backticks), fold typographic
quotes and apostrophes, and collapse whitespace. Prints each quote that is
missing or whose page cannot be fetched.

Exit 1 when a quote is missing or a page cannot be fetched, 0 when all match.
"""

import glob
import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import fppage

REFS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "references")
SOURCE = re.compile(r'^- Source: (\S+?),? "(.*)"\s*$')


def normalize(text):
    text = re.sub(r":(?:ref|doc|term|kbd|guilabel|menuselection|abbr):`([^`<]*?)\s*(?:<[^`>]*>)?`", r"\1", text)
    text = re.sub(r"`([^`<]+?)\s*<[^`>\s]+>`__?", r"\1", text)  # reST links
    text = re.sub(r"\[([^\]]+)\]\([^)\s]+\)", r"\1", text)  # Markdown links
    text = text.replace("\\", "")
    text = re.sub(r"[`*]", "", text)
    for a, b in (("“", '"'), ("”", '"'), ("‘", "'"), ("’", "'"), (" ", " "), ("​", "")):
        text = text.replace(a, b)
    text = re.sub(r"(?<=\w)_(?=\W|$)", "", text)  # reST `name`_ references
    return re.sub(r"\s+", " ", text).strip().lower()


def sources(files):
    for path in files:
        with open(path, encoding="utf-8") as f:
            for n, line in enumerate(f, 1):
                m = SOURCE.match(line.strip())
                if m:
                    yield path, n, m.group(1), m.group(2)


def main(argv):
    cache = None
    if len(argv) >= 2 and argv[0] == "--cache":
        cache, argv = argv[1], argv[2:]
    if any(a.startswith("-") for a in argv):
        print(__doc__, file=sys.stderr)
        return 2
    files = argv or sorted(f for f in glob.glob(os.path.join(REFS, "*.md")) if not f.endswith("FORMAT.md"))
    pages, bad, total = {}, 0, 0
    for path, n, url, quote in sources(files):
        total += 1
        if url not in pages:
            text = fppage.fetch(url, cache)
            pages[url] = normalize(text) if text is not None else None
        where = f"{os.path.basename(path)}:{n}"
        if pages[url] is None:
            bad += 1
            print(f"{where}: cannot fetch {url}")
        elif normalize(quote) not in pages[url]:
            bad += 1
            print(f"{where}: not on {url}: \"{quote}\"")
    print(f"{total - bad} of {total} quote(s) found")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
