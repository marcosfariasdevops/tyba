#!/usr/bin/env python3
"""WCAG contrast of Material 3 colour-role pairs in Compose colour schemes.

Finds `lightColorScheme(...)` / `darkColorScheme(...)` calls (and their
Expressive/`ColorScheme(...)` forms), resolves each role to a hex colour
(inline `Color(0xAARRGGBB)` or a `val X = Color(...)` defined anywhere in the
scanned files), and checks every on-colour/colour pair. Roles left out of a
call fall back to the library default, which is not checked.

    contrast.py [paths...]          scan Kotlin sources (default: .)
    contrast.py --pair FG BG [MIN]  check two hex colours (#RRGGBB)
"""

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import kt

TEXT, NON_TEXT = 4.5, 3.0

# The role pairs live in references/foundations.md, `## Color role pairs`.
# Text on its container (`on…`) needs 4.5:1 (WCAG 1.4.3); a role used as a
# component or boundary colour on a surface needs 3:1 (WCAG 1.4.11).
FOUNDATIONS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "references", "foundations.md")


def load_pairs(path=FOUNDATIONS):
    text = kt.read(path)
    section = text.split("## Color role pairs", 1)[1]
    pairs = []
    for fg, bg in re.findall(r"^- (\w+) on (\w+)\s*$", section, re.M):
        text_role = fg.startswith("on") or fg.startswith("inverseOn")
        pairs.append((fg, bg, TEXT if text_role else NON_TEXT))
    return pairs


PAIRS = load_pairs()

SCHEME = re.compile(r"\b(lightColorScheme|darkColorScheme|expressiveLightColorScheme|ColorScheme|dynamic\w*ColorScheme)\s*\(")
COLOR = re.compile(r"\bColor\s*\(\s*0x([0-9A-Fa-f]{6,8})(?:[uUlL]*)\s*\)")
HEXSTR = re.compile(r"^#?([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
VAL = re.compile(r"\bval\s+(\w+)\s*(?::\s*Color\s*)?=\s*Color\s*\(\s*0x([0-9A-Fa-f]{6,8})[uUlL]*\s*\)")
NAMED = {"Color.White": "FFFFFF", "Color.Black": "000000"}


def rgb(hexstr):
    h = hexstr[-6:]
    alpha = int(hexstr[:2], 16) if len(hexstr) == 8 else 255
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)), alpha


def luminance(c):
    def ch(v):
        v /= 255
        return v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4
    r, g, b = (ch(v) for v in c)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def ratio(fg, bg):
    a, b = sorted((luminance(fg), luminance(bg)), reverse=True)
    return (a + 0.05) / (b + 0.05)


def resolve(expr, vals):
    expr = expr.strip()
    m = COLOR.fullmatch(expr)
    if m:
        return m.group(1)
    if expr in NAMED:
        return NAMED[expr]
    name = expr.split(".")[-1]
    return vals.get(name)


def scan(paths):
    report = kt.Report()
    sources = {p: kt.strip(kt.read(p)) for p in kt.kotlin_files(paths)}
    vals = {}
    for text in sources.values():
        for m in VAL.finditer(text):
            vals[m.group(1)] = m.group(2)
    for path, text in sources.items():
        if kt.is_test(path):
            continue
        for m in SCHEME.finditer(text):
            if m.group(1).startswith("dynamic"):
                continue  # colours come from the wallpaper at run time
            inner, _ = kt.call_args(text, m.end() - 1)
            roles = {}
            for _, arg in kt.split_args(inner):
                if "=" in arg:
                    k, v = arg.split("=", 1)
                    c = resolve(v, vals)
                    if c:
                        roles[k.strip()] = c
            line = kt.line_of(text, m.start())
            for fg, bg, minimum in PAIRS:
                if fg not in roles or bg not in roles:
                    continue
                (f, fa), (b, ba) = rgb(roles[fg]), rgb(roles[bg])
                r = ratio(f, b)
                note = " (alpha ignored)" if fa < 255 or ba < 255 else ""
                if r < minimum:
                    report.add(path, line, "A11Y-01" if minimum == TEXT else "A11Y-03", f"{m.group(1)}: {fg} on {bg} is {r:.2f}:1, needs {minimum}:1{note}")
    return report


def main(argv):
    if argv[:1] == ["--pair"]:
        fg, bg = (HEXSTR.match(x) for x in argv[1:3])
        if not (fg and bg):
            print("usage: contrast.py --pair RRGGBB RRGGBB [min]", file=sys.stderr)
            return 2
        minimum = float(argv[3]) if len(argv) > 3 else TEXT
        r = ratio(rgb(fg.group(1))[0], rgb(bg.group(1))[0])
        print(f"{r:.2f}:1 {'ok' if r >= minimum else 'fails'} (needs {minimum}:1)")
        return 0 if r >= minimum else 1
    return scan(kt.main_paths(argv)).emit()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
