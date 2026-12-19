#!/usr/bin/env python3
"""Validates .agent-scopes.toml statically for the delegate skill.

Usage: python3 scripts/check/scopes.py [--cwd <repo>]
Exits 0 when .agent-scopes.toml is absent or valid, 1 on validation errors.
"""
from __future__ import annotations

import argparse
import re
import sys
import tomllib
from pathlib import Path

SCOPES_FILE = ".agent-scopes.toml"
LEDGER_DIR = ".agent-delegate"


def clean_scope_path(path: str) -> str:
    p = path.strip().replace("\\", "/")
    while p.startswith("./"):
        p = p[2:]
    for suffix in ("/**", "/*"):
        if p.endswith(suffix):
            p = p[: -len(suffix)]
    p = p.strip("/")
    if p in (".", "") or p.startswith("../") or "/../" in "/" + p + "/":
        return ""
    return p


def inside_scope(path: str, roots: list[str]) -> bool:
    return any(path == r or path.startswith(r + "/") for r in roots)


def validate_path(root: Path, name: str, field: str, raw: str) -> tuple[str | None, str | None]:
    text = raw.strip()
    if text.startswith(("/", "\\")) or re.match(r"^[A-Za-z]:", text):
        return None, f"{SCOPES_FILE}: scope {name!r} {field} path {raw!r} must be repository-relative"
    if ".." in re.split(r"[\\/]", text):
        return None, f"{SCOPES_FILE}: scope {name!r} {field} path {raw!r} must not contain '..'"
    cleaned = clean_scope_path(raw)
    if not cleaned:
        return None, f"{SCOPES_FILE}: scope {name!r} {field} path {raw!r} must stay inside the repository"
    if cleaned == ".git" or cleaned.startswith(".git/"):
        return None, f"{SCOPES_FILE}: scope {name!r} {field} path {raw!r} targets protected path .git"
    if cleaned == LEDGER_DIR or cleaned.startswith(LEDGER_DIR + "/"):
        return None, f"{SCOPES_FILE}: scope {name!r} {field} path {raw!r} targets protected path {LEDGER_DIR}"
    if not (root / cleaned).exists():
        return cleaned, f"{SCOPES_FILE}: scope {name!r} {field} path {raw!r} does not exist: {cleaned}"
    return cleaned, None


def validate(root: Path) -> list[str]:
    path = root / SCOPES_FILE
    if not path.is_file():
        return []
    try:
        data = tomllib.loads(path.read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, tomllib.TOMLDecodeError) as exc:
        return [f"{SCOPES_FILE}: {exc}"]
    errors: list[str] = []
    unknown_top = sorted(set(data) - {"scope"})
    if unknown_top:
        errors.append(f"{SCOPES_FILE}: unknown top-level keys {unknown_top}")
    if "scope" in data and not isinstance(data["scope"], dict):
        errors.append(f"{SCOPES_FILE}: 'scope' must be a table of named scopes")
        return errors
    for name, spec in data.get("scope", {}).items():
        if not isinstance(spec, dict):
            errors.append(f"{SCOPES_FILE}: scope {name!r} must be a table")
            continue
        unknown = sorted(set(spec) - {"write", "read", "check"})
        if unknown:
            errors.append(f"{SCOPES_FILE}: scope {name!r} has unknown keys {unknown}")
        paths: dict[str, list[str]] = {}
        for field in ("write", "read"):
            valid: list[str] = []
            if field in spec:
                value = spec[field]
                if not isinstance(value, list):
                    errors.append(f"{SCOPES_FILE}: scope {name!r} {field} must be a list of paths")
                else:
                    for item in value:
                        if not isinstance(item, str) or not item.strip():
                            errors.append(f"{SCOPES_FILE}: scope {name!r} {field} entries must be non-empty strings")
                        else:
                            valid.append(item)
            paths[field] = valid
        if "check" in spec:
            check = spec["check"]
            if not isinstance(check, str) or not check.strip():
                errors.append(f"{SCOPES_FILE}: scope {name!r} check must be a non-empty string")
        if not paths["write"] and not paths["read"]:
            errors.append(f"{SCOPES_FILE}: scope {name!r} must define at least one write or read path")
        seen: dict[str, set[str]] = {"write": set(), "read": set()}
        cleaned_writes: list[str] = []
        for field in ("write", "read"):
            for raw in paths[field]:
                cleaned, err = validate_path(root, name, field, raw)
                if err:
                    errors.append(err)
                if cleaned is None:
                    continue
                if cleaned in seen[field]:
                    errors.append(f"{SCOPES_FILE}: scope {name!r} has duplicate {field} path {raw!r} ({cleaned})")
                else:
                    seen[field].add(cleaned)
                    if field == "write":
                        cleaned_writes.append(cleaned)
                    elif inside_scope(cleaned, cleaned_writes):
                        errors.append(f"{SCOPES_FILE}: scope {name!r} read path {raw!r} is already covered by write")
    return errors


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--cwd", type=Path, default=Path(__file__).resolve().parents[2])
    args = parser.parse_args()
    errors = validate(args.cwd.resolve())
    for err in errors:
        print(err, file=sys.stderr)
    return 1 if errors else 0


if __name__ == "__main__":
    raise SystemExit(main())
