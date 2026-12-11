#!/usr/bin/env python3
"""Accessibility checks decidable from source (references/accessibility.md).

  A11Y-08   a clickable chain sized below 48dp (24dp in desktop-only source
            sets, A11Y-11) without `minimumInteractiveComponentSize()`
  A11Y-10   `LocalMinimumInteractiveComponentSize provides` below 48.dp
  A11Y-13   `contentDescription = "literal"`; use a localized string resource
  A11Y-24   `focusable()` and `clickable` on the same element
  A11Y-29   text sized from dp (`.dp.toSp()`, `.toSp()` on a Dp)
  A11Y-31   `LocalDensity provides Density(..., fontScale = 1f)` pinning text size

    a11y.py [paths...]
"""

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import kt

CLICK = {"clickable", "combinedClickable", "toggleable", "selectable", "triStateToggleable", "onClick"}
SIZE = re.compile(r"^\s*(?:size\s*=\s*)?(\d+(?:\.\d+)?)\s*\.\s*dp\s*$")
SIZE2 = re.compile(r"^\s*(?:width\s*=\s*)?(\d+(?:\.\d+)?)\s*\.\s*dp\s*,\s*(?:height\s*=\s*)?(\d+(?:\.\d+)?)\s*\.\s*dp\s*$")
MIN_SIZE = re.compile(r"\bLocalMinimumInteractiveComponentSize\s+provides\s+(?:(\d+(?:\.\d+)?)\s*\.\s*dp|Dp\.Unspecified)")
LITERAL_CD = re.compile(r"\bcontentDescription\s*=\s*\"")
DP_TO_SP = re.compile(r"\.\s*dp\s*\.\s*toSp\s*\(")
PIN_SCALE = re.compile(r"\bLocalDensity\s+provides\s+Density\s*\(")
DESKTOP_ONLY = {"desktopMain", "jvmMain"}


def size_of(name, args):
    if name in ("size", "requiredSize"):
        m = SIZE.match(args)
        if m:
            return float(m.group(1))
        m = SIZE2.match(args)
        if m:
            return min(float(m.group(1)), float(m.group(2)))
    if name in ("width", "height", "requiredWidth", "requiredHeight"):
        m = SIZE.match(args.replace("width =", "").replace("height =", ""))
        if m:
            return float(m.group(1))
    return None


def scan(paths):
    report = kt.Report()
    for path in kt.kotlin_files(paths):
        if kt.is_test(path):
            continue
        raw = kt.read(path)
        text = kt.strip(raw)
        target = 24 if kt.source_set(path) in DESKTOP_ONLY else 48
        for start, links in kt.modifier_chains(text):
            names = [n for n, _, _ in links]
            if any(n in CLICK for n in names) and "minimumInteractiveComponentSize" not in names:
                sizes = [s for s in (size_of(n, a) for n, a, _ in links) if s is not None]
                if sizes and min(sizes) < target:
                    report.add(path, kt.line_of(text, start), "A11Y-11" if target == 24 else "A11Y-08",
                               f"clickable element is {min(sizes):g}dp; reserve {target}dp (minimumInteractiveComponentSize)")
            if "focusable" in names and any(n in ("clickable", "combinedClickable") for n in names):
                report.add(path, kt.line_of(text, start), "A11Y-24", "focusable() with clickable; clickable is already focusable")
        for m in MIN_SIZE.finditer(text):
            if m.group(1) is None or float(m.group(1)) < 48:
                report.add(path, kt.line_of(text, m.start()), "A11Y-10", "LocalMinimumInteractiveComponentSize below 48.dp")
        for m in LITERAL_CD.finditer(text):
            # strip() keeps the quote chars; an empty "" is still a literal
            report.add(path, kt.line_of(text, m.start()), "A11Y-13", "literal contentDescription; use a string resource")
        for m in DP_TO_SP.finditer(text):
            report.add(path, kt.line_of(text, m.start()), "A11Y-29", "text size from dp; size text in sp")
        for m in PIN_SCALE.finditer(text):
            inner, _ = kt.call_args(text, m.end() - 1)
            if re.search(r"fontScale\s*=\s*1(?:\.0)?f?\b", inner):
                report.add(path, kt.line_of(text, m.start()), "A11Y-31", "fontScale pinned to 1; let text follow the user's font scale")
    return report


def main(argv):
    return scan(kt.main_paths(argv)).emit()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
