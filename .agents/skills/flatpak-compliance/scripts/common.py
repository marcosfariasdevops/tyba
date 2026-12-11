"""Shared helpers for the flatpak-compliance checks: find files, read them,
tell whether a line carries a `why:` comment, collect and print findings."""

import os
import re
import sys

SKIP_DIRS = {"build", "build-dir", "builddir", "_build", "target", "node_modules", "dist", "vendor", "third_party", "subprojects", "repo"}


def files(paths, exts):
    for root in paths:
        if os.path.isfile(root):
            if root.endswith(exts):
                yield root
            continue
        for d, dirs, names in os.walk(root):
            dirs[:] = sorted(x for x in dirs if x not in SKIP_DIRS and not x.startswith("."))
            for f in sorted(names):
                if f.endswith(exts):
                    yield os.path.join(d, f)


def is_test(path):
    p = "/" + path.replace(os.sep, "/")
    return bool(re.search(r"/(tests?|testsuite)/", p)) or os.path.basename(path).startswith("test_")


def read(path):
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


WHY = re.compile(r"(?://|/\*|<!--|#).*\bwhy:")
COMMENT = re.compile(r"\s*(?://|/\*|\*|<!--|#)")


def documented(lines, line):
    """True when line `line` (1-based), or the comment lines directly above it, say `why:`."""
    if 0 < line <= len(lines) and WHY.search(lines[line - 1]):
        return True
    n = line
    while n > 1 and COMMENT.match(lines[n - 2]):
        if WHY.search(lines[n - 2]):
            return True
        n -= 1
    return False


def line_of(lines, needle, start=1):
    """1-based number of the first line at or after `start` that holds `needle`
    as a whole token (not as part of a longer value); `start` when none does."""
    pat = re.compile(r"(?<![\w.~/-])" + re.escape(needle) + r"(?![\w.*/-]|:\S)")
    for n in range(max(start, 1), len(lines) + 1):
        if pat.search(lines[n - 1]):
            return n
    for n in range(1, len(lines) + 1):
        if pat.search(lines[n - 1]):
            return n
    return start


class Report:
    def __init__(self):
        self.findings = []

    def add(self, path, line, rule, message):
        """`path` "" is a finding about the project as a whole (no file, no line)."""
        self.findings.append((path, line, rule, message))

    def emit(self, out=None):
        out = out or sys.stdout
        for path, line, rule, message in sorted(set(self.findings)):
            where = f"{path}:{line}" if path else "(project)"
            print(f"{where}: {rule} {message}", file=out)
        return 1 if self.findings else 0


def main_paths(argv):
    return argv or ["."]
