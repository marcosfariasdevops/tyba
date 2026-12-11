#!/usr/bin/env python3
"""Run every m3-compliance check and print the findings grouped by rule,
each with its level and title from references/.

    check.py [paths...] [--only PREFIX,...] [--changed [BASE]] [--must]
    check.py --coverage

  paths      project roots or files (default: .)
  --only     keep rules whose ID starts with one of these (`A11Y,MENU-06`)
  --changed  keep findings in files changed against BASE (default: the
             merge base with origin/dev, else origin/main, else HEAD), plus
             staged and unstaged changes. The scan still reads the whole
             tree, so project-level rules stay correct; their findings
             (`(project)`) belong to an audit and are left out.
  --must     keep `must` rules only

Paths in the output are relative to the first path (the project root). A
finding about the project as a whole prints `(project)` in place of a file.

  --coverage print, per reference file, how many rules a script checks and
             which (the table in SKILL.md), then exit

Exit code 1 when any finding is left, 0 when clean, 2 on bad usage.
"""

import os
import re
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import a11y
import adaptive
import contrast
import conventions
import platform as components
import kt
import tokens

CHECKS = [contrast, tokens, adaptive, a11y, components, conventions]
REFS = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "references")


def catalogue():
    rules = {}
    for f in sorted(os.listdir(REFS)):
        if not f.endswith(".md") or f == "FORMAT.md":
            continue
        cur = None
        for line in kt.read(os.path.join(REFS, f)).splitlines():
            m = re.match(r"### ([A-Z0-9]+-\d+): (.*)", line)
            if m:
                cur = m.group(1)
                rules[cur] = {"title": m.group(2).strip(), "level": "?", "file": f, "check": "review"}
            if cur and re.match(r"- Check: `script`", line):
                rules[cur]["check"] = "script"
            m = re.match(r"- Level: `?(must|should)", line)
            if m and cur:
                rules[cur]["level"] = m.group(1)
    return rules


def coverage():
    """Markdown table rows: reference file, scripted of total, scripted IDs."""
    by_file = {}
    for rid, info in catalogue().items():
        by_file.setdefault(info["file"], []).append((rid, info["check"]))
    rows = []
    for f in sorted(by_file):
        scripted = [r for r, c in by_file[f] if c == "script"]
        rows.append(f"| `references/{f}` | {len(scripted)} of {len(by_file[f])} | {', '.join(scripted) or '-'} |")
    return rows


def git(*args, cwd):
    r = subprocess.run(["git", *args], cwd=cwd, capture_output=True, text=True)
    return r.stdout.strip() if r.returncode == 0 else None


def changed_files(root, base):
    root = git("rev-parse", "--show-toplevel", cwd=root)
    if not root:
        sys.exit("check.py: --changed needs a git repository")
    if not base:
        for ref in ("origin/dev", "origin/main", "origin/master"):
            base = git("merge-base", "HEAD", ref, cwd=root)
            if base:
                break
    names = set()
    for args in (["diff", "--name-only", base or "HEAD"], ["diff", "--name-only", "--cached"], ["ls-files", "--others", "--exclude-standard"]):
        out = git(*args, cwd=root) or ""
        names |= {os.path.realpath(os.path.join(root, n)) for n in out.splitlines() if n}
    return names


def main(argv):
    only, changed, must, paths, base = [], False, False, [], None
    i = 0
    while i < len(argv):
        a = argv[i]
        if a == "--only" and i + 1 < len(argv):
            only = [x.strip() for x in argv[i + 1].split(",") if x.strip()]
            i += 1
        elif a == "--changed":
            changed = True
            if i + 1 < len(argv) and not argv[i + 1].startswith("-") and not os.path.exists(argv[i + 1]):
                base = argv[i + 1]
                i += 1
        elif a == "--coverage":
            print("\n".join(coverage()))
            return 0
        elif a == "--must":
            must = True
        elif a.startswith("-"):
            print(__doc__, file=sys.stderr)
            return 2
        else:
            paths.append(a)
        i += 1
    paths = paths or ["."]
    rules = catalogue()
    findings = []
    for check in CHECKS:
        findings += check.scan(paths).findings
    root = paths[0] if os.path.isdir(paths[0]) else os.path.dirname(paths[0]) or "."
    keep = changed_files(root, base) if changed else None
    by_rule = {}
    for path, line, rule, msg in sorted(set(findings)):
        if only and not any(rule.startswith(p) for p in only):
            continue
        if must and rules.get(rule, {}).get("level") != "must":
            continue
        if keep is not None and (not path or os.path.realpath(path) not in keep):
            continue
        by_rule.setdefault(rule, []).append((path, line, msg))
    order = sorted(by_rule, key=lambda r: (rules.get(r, {}).get("level") != "must", r))
    total = 0
    for rule in order:
        info = rules.get(rule, {"title": "(not in the catalogue)", "level": "?", "file": "?"})
        items = by_rule[rule]
        total += len(items)
        print(f"{rule} [{info['level']}] {info['title']}  ({len(items)}, references/{info['file']})")
        for path, line, msg in items:
            where = f"{os.path.relpath(path, root)}:{line}" if path else "(project)"
            print(f"  {where}: {msg}")
    print(f"{total} finding(s) in {len(order)} rule(s)" if total else "no findings")
    return 1 if total else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
