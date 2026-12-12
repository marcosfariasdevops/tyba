#!/usr/bin/env python3
"""Print the readable text of a JavaScript-rendered page (m3.material.io)
through a headless Chromium, for keeping the rule catalogue up to date.

    m3page.py URL [--max N]

Finds a browser in $CHROME, the Playwright cache (~/.cache/ms-playwright),
/opt/pw-browsers, or chromium/google-chrome on PATH.
"""

import glob
import html
import os
import re
import shutil
import subprocess
import sys


def browser():
    if os.environ.get("CHROME"):
        return os.environ["CHROME"]
    for pattern in ("~/.cache/ms-playwright/chromium_headless_shell-*/*/chrome-headless-shell",
                    "~/.cache/ms-playwright/chromium-*/chrome-linux*/chrome",
                    "/opt/pw-browsers/chromium*/chrome-linux*/chrome"):
        found = sorted(glob.glob(os.path.expanduser(pattern)))
        if found:
            return found[-1]
    for name in ("chromium", "chromium-browser", "google-chrome", "chrome"):
        if shutil.which(name):
            return shutil.which(name)
    sys.exit("m3page: no Chromium found; set CHROME")


def text_of(dom):
    dom = re.sub(r"<(script|style|svg|noscript)\b[^>]*>.*?</\1>", " ", dom, flags=re.S | re.I)
    dom = re.sub(r"<(br|p|div|li|h[1-6]|tr|section)\b[^>]*>", "\n", dom, flags=re.I)
    t = html.unescape(re.sub(r"<[^>]+>", " ", dom))
    t = re.sub(r"[ \t]+", " ", t)
    lines = [x.strip() for x in t.splitlines()]
    lines = [x for x in lines if x and x not in ("link", "Copy link Link copied", "Link copied")]
    return "\n".join(lines)


def main(argv):
    if not argv:
        print(__doc__, file=sys.stderr)
        return 2
    limit = int(argv[argv.index("--max") + 1]) if "--max" in argv else 0
    url = argv[0]
    dom = subprocess.run([browser(), "--headless", "--no-sandbox", "--disable-gpu",
                          "--virtual-time-budget=15000", "--dump-dom", url],
                         capture_output=True, text=True, timeout=90).stdout
    out = text_of(dom)
    print(out[:limit] if limit else out)
    return 0 if out else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
