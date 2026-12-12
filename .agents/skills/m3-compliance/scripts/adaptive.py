#!/usr/bin/env python3
"""Adaptive layout and navigation checks (references/adaptive.md).

  LAYOUT-01  a width compared with a dp literal, or `screenWidthDp`, used as a
             breakpoint instead of `WindowSizeClass`
  LAYOUT-02  the older `calculateWindowSizeClass(...)` instead of
             `currentWindowAdaptiveInfo().windowSizeClass`
  LAYOUT-06  layout branching on device type (`isTablet`, `isPhone`, ...)
  NAV-02     a project that switches `NavigationBar` and `NavigationRail` by
             hand and never uses `NavigationSuiteScaffold`
  NAV-05     a `NavigationBar` with fewer than 3 or more than 5 literal items
  NAV-06     a `NavigationRail` with more than 7 literal items

Item counts are only checked when the items are written out, not built in a
loop.

    adaptive.py [paths...]
"""

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import kt

WIDTH_DP = re.compile(r"\b(?:maxWidth|minWidth|width|widthDp|screenWidth\w*|windowWidth\w*)\s*(?:<|>|<=|>=)\s*\d+(?:\.\d+)?\s*\.\s*dp\b"
                      r"|\b\d+(?:\.\d+)?\s*\.\s*dp\s*(?:<|>|<=|>=)\s*(?:maxWidth|minWidth|width|screenWidth\w*|windowWidth\w*)\b")
SCREEN_WIDTH = re.compile(r"\bscreenWidthDp\b")
OLD_CLASS = re.compile(r"\bcalculateWindowSizeClass\s*\(")
DEVICE = re.compile(r"\b(?:if|when)\s*\(\s*!?\s*\w*\.?(is(?:Tablet|Phone|Desktop|LargeScreen|Foldable))\b")
BAR = re.compile(r"\bNavigationBar\s*[({]")
RAIL = re.compile(r"\bNavigationRail\s*[({]")
LOOP = re.compile(r"\b(?:forEach|forEachIndexed|for\s*\(|map\s*\{|repeat\s*\()")


def items(text, match, item):
    i = match.end() - 1
    inner, j = kt.call_args(text, i)
    if text[i] == "(":
        k = j
        while k < len(text) and text[k] in " \t\n":
            k += 1
        if k < len(text) and text[k] == "{":
            more, _ = kt.call_args(text, k)
            inner += more
    if LOOP.search(inner):
        return None
    return len(re.findall(r"\b" + item + r"\s*\(", inner))


def scan(paths):
    report = kt.Report()
    files = [p for p in kt.kotlin_files(paths) if not kt.is_test(p)]
    sources = {p: kt.strip(kt.read(p)) for p in files}
    suite = any("NavigationSuiteScaffold" in t for t in sources.values())
    bars, rails = [], []
    for path, text in sources.items():
        for m in WIDTH_DP.finditer(text):
            if re.search(r"\b0+(?:\.0+)?\s*\.\s*dp", m.group(0)):
                continue  # a zero-size guard, not a breakpoint
            report.add(path, kt.line_of(text, m.start()), "LAYOUT-01", f"hand-written width breakpoint `{m.group(0)}`; use WindowSizeClass")
        for m in SCREEN_WIDTH.finditer(text):
            report.add(path, kt.line_of(text, m.start()), "LAYOUT-01", "`screenWidthDp` breakpoint; use currentWindowAdaptiveInfo().windowSizeClass")
        for m in OLD_CLASS.finditer(text):
            report.add(path, kt.line_of(text, m.start()), "LAYOUT-02", "calculateWindowSizeClass; use currentWindowAdaptiveInfo().windowSizeClass")
        for m in DEVICE.finditer(text):
            report.add(path, kt.line_of(text, m.start()), "LAYOUT-06", f"layout branches on device type `{m.group(1)}`; branch on the window size class")
        for m in BAR.finditer(text):
            bars.append(path)
            n = items(text, m, "NavigationBarItem")
            if n and not 3 <= n <= 5:
                report.add(path, kt.line_of(text, m.start()), "NAV-05", f"NavigationBar has {n} destinations; use 3 to 5")
        for m in RAIL.finditer(text):
            rails.append(path)
            n = items(text, m, "NavigationRailItem")
            if n and n > 7:
                report.add(path, kt.line_of(text, m.start()), "NAV-06", f"NavigationRail has {n} destinations; use 3 to 7")
    if bars and rails and not suite:
        text = sources[bars[0]]
        m = BAR.search(text)
        report.add(bars[0], kt.line_of(text, m.start()), "NAV-02", "NavigationBar and NavigationRail switched by hand; use NavigationSuiteScaffold")
    return report


def main(argv):
    return scan(kt.main_paths(argv)).emit()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
