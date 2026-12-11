"""Shared helpers for the m3-compliance checks: find Kotlin files, strip
comments and strings, split call arguments, print findings."""

import os
import re
import sys

SKIP_DIRS = {"build", ".gradle", ".git", ".idea", "node_modules", ".kotlin"}


def kotlin_files(paths):
    for root in paths:
        if os.path.isfile(root):
            if root.endswith(".kt"):
                yield root
            continue
        for d, dirs, files in os.walk(root):
            dirs[:] = sorted(x for x in dirs if x not in SKIP_DIRS and not x.startswith("."))
            for f in sorted(files):
                if f.endswith(".kt"):
                    yield os.path.join(d, f)


def read(path):
    with open(path, encoding="utf-8", errors="replace") as f:
        return f.read()


def is_test(path):
    p = path.replace(os.sep, "/")
    return bool(re.search(r"/(test|androidTest|commonTest|jvmTest|desktopTest|androidUnitTest|androidInstrumentedTest|iosTest)/", p))


def source_set(path):
    """`commonMain`, `androidMain`, ... from a path, or None."""
    m = re.search(r"/src/([A-Za-z]+(?:Main|Test))/", "/" + path.replace(os.sep, "/"))
    return m.group(1) if m else None


def strip(text, keep_strings=False):
    """Blank out comments (and string contents unless keep_strings), keeping
    offsets and line numbers so findings point at the real line."""
    out = []
    i, n = 0, len(text)
    while i < n:
        c = text[i]
        if text.startswith("//", i):
            j = text.find("\n", i)
            j = n if j < 0 else j
            out.append(" " * (j - i))
            i = j
        elif text.startswith("/*", i):
            j = text.find("*/", i + 2)
            j = n if j < 0 else j + 2
            out.append(re.sub(r"[^\n]", " ", text[i:j]))
            i = j
        elif text.startswith('"""', i):
            j = text.find('"""', i + 3)
            j = n if j < 0 else j + 3
            seg = text[i:j]
            out.append(seg if keep_strings else '"""' + re.sub(r"[^\n]", " ", seg[3:-3]) + '"""')
            i = j
        elif c == '"' or c == "'":
            j = i + 1
            while j < n and text[j] != c and text[j] != "\n":
                j += 2 if text[j] == "\\" else 1
            j = min(j + 1, n)
            seg = text[i:j]
            out.append(seg if keep_strings else c + " " * max(len(seg) - 2, 0) + (c if len(seg) > 1 else ""))
            i = j
        else:
            out.append(c)
            i += 1
    return "".join(out)


def line_of(text, offset):
    return text.count("\n", 0, offset) + 1


def call_args(text, open_paren):
    """Given the index of `(`, return (inner_text, index_after_close)."""
    depth = 0
    for j in range(open_paren, len(text)):
        if text[j] in "([{":
            depth += 1
        elif text[j] in ")]}":
            depth -= 1
            if depth == 0:
                return text[open_paren + 1:j], j + 1
    return text[open_paren + 1:], len(text)


def split_args(inner):
    """Split top-level comma-separated arguments; yields (start, arg)."""
    depth, start = 0, 0
    for j, c in enumerate(inner + ","):
        if c in "([{":
            depth += 1
        elif c in ")]}":
            depth -= 1
        elif c == "," and depth == 0:
            arg = inner[start:j]
            if arg.strip():
                yield start + (len(arg) - len(arg.lstrip())), arg.strip()
            start = j + 1


class Report:
    def __init__(self):
        self.findings = []

    def add(self, path, line, rule, message):
        """`path` "" is a finding about the project as a whole (no file, no line)."""
        self.findings.append((path, line, rule, message))

    def emit(self, out=None):
        out = out or sys.stdout
        for path, line, rule, message in sorted(self.findings):
            where = f"{path}:{line}" if path else "(project)"
            print(f"{where}: {rule} {message}", file=out)
        return 1 if self.findings else 0


def main_paths(argv):
    return argv or ["."]


MOD_START = re.compile(r"\b(?:Modifier|modifier)\b")
LINK = re.compile(r"\s*\.\s*(\w+)\s*")


def modifier_chains(text):
    """Yield (start, [(name, args_text, offset), ...]) for every chain that
    starts at `Modifier` or `modifier`, e.g. `Modifier.size(8.dp).clickable {}`."""
    for m in MOD_START.finditer(text):
        if m.start() > 0 and text[m.start() - 1] == ".":
            continue
        links, i = [], m.end()
        while True:
            lm = LINK.match(text, i)
            if not lm:
                break
            j = lm.end()
            args = ""
            if j < len(text) and text[j] in "({":
                args, j = call_args(text, j)
                # trailing lambda after (...)
                k = j
                while k < len(text) and text[k] in " \t":
                    k += 1
                if k < len(text) and text[k] == "{":
                    more, j = call_args(text, k)
                    args += more
            links.append((lm.group(1), args, lm.start()))
            i = j
        if links:
            yield m.start(), links


def call_spans(text, names, members=False):
    """Yield (name, start, end, args) for calls to any of `names`, the span
    covering `(...)` and a trailing lambda (or a bare lambda call)."""
    pattern = re.compile(r"\b(" + "|".join(names) + r")\s*(?=[({])")
    for m in pattern.finditer(text):
        if (not members and m.start() > 0 and text[m.start() - 1] == ".") or re.search(r"\bfun\s+(?:[\w.<>]+\.)?$", text[max(0, m.start() - 80):m.start()]):
            continue  # a member access or the function's own declaration
        i = m.end()
        args, j = call_args(text, i)
        if text[i] == "(":
            k = j
            while k < len(text) and text[k] in " \t":
                k += 1
            if k < len(text) and text[k] == "{":
                more, j = call_args(text, k)
                args += "\n" + more
        yield m.group(1), m.start(), j, args
