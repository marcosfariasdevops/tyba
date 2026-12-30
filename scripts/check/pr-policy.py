#!/usr/bin/env python3
"""Checks a pull request's branch name, target base and issue-closing link in CI.

Reads PR_HEAD_REF, PR_BASE_REF and PR_BODY from the environment, or --head/--base/--body-file.
"""
from __future__ import annotations

import argparse
import os
import re
import sys
from pathlib import Path

TYPES = "feat|fix|docs|chore|refactor|test|perf|build|ci|style|revert"
BRANCH = re.compile(rf"^({TYPES})/([0-9]+)-[a-z0-9][a-z0-9-]*$")
MILESTONE = re.compile(r"^milestone/([0-9]+)-[a-z0-9][a-z0-9-]*$")
CLOSE = re.compile(r"(?i)\b(close[sd]?|fix(e[sd])?|resolve[sd]?)\s+#([0-9]+)\b")


def fail(message: str) -> int:
    print(f"pr-policy: {message}", file=sys.stderr)
    return 1


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--head", default=os.environ.get("PR_HEAD_REF", ""))
    parser.add_argument("--base", default=os.environ.get("PR_BASE_REF", ""))
    parser.add_argument("--body-file", type=Path)
    args = parser.parse_args()
    body = args.body_file.read_text(encoding="utf-8") if args.body_file else os.environ.get("PR_BODY", "")

    head, base = args.head, args.base
    if not head or not base:
        return fail("head/base ref is empty")

    normal = BRANCH.match(head)
    milestone = MILESTONE.match(head)
    if normal:
        # why: a patch release cannot go through dev, which may hold work that is not released yet, so a fix may target master
        patch = normal.group(1) == "fix" and base == "master"
        if base != "dev" and not base.startswith("milestone/") and not patch:
            return fail(f"{head} must target dev or a milestone/* branch, not {base}")
        issue = normal.group(2)
        found = {m.group(3) for m in CLOSE.finditer(body)}
        if issue not in found:
            return fail(f"body must close #{issue} (for example Closes #{issue})")
    elif milestone:
        if base != "dev":
            return fail(f"{head} must target dev, not {base}")
    elif head == "dev" and (base.startswith("milestone/") or base == "master"):
        # why: dev -> milestone/* is a milestone sync PR; dev -> master is a release PR
        pass
    else:
        return fail(f"branch {head!r} does not follow <type>/<n>-<slug> or milestone/<m>-<slug>")

    print(f"pr-policy: ok ({head} -> {base})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
