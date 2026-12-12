#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""File scope for a delegated unit: what it may write, what it may read, and the guard after it.

Shared by codex-delegate and claude-delegate; the two copies are kept identical by a test.
A scope is a list of write paths and a list of read paths, directories or files relative to
the repository root. Everything tracked outside both is denied when the read block is on.
"""
import hashlib
import os
import subprocess

try:
    import tomllib
except ModuleNotFoundError:  # Python < 3.11
    tomllib = None

SCOPES_FILE = ".agent-scopes.toml"
# why: the ledger is written by the delegate script itself, never by the agent, so the guard ignores it
LEDGER_DIR = ".agent-delegate"

# Build outputs each toolchain writes next to its manifest, found by the manifest file.
TOOLCHAINS = {
    "gradle": {"manifests": ("build.gradle.kts", "build.gradle", "settings.gradle.kts", "settings.gradle"),
               "outputs": ("build", ".gradle", ".kotlin")},
    "node": {"manifests": ("package.json",), "outputs": ("node_modules", "dist")},
    "cargo": {"manifests": ("Cargo.toml",), "outputs": ("target",)},
    "python": {"manifests": ("pyproject.toml", "setup.py"), "outputs": (".venv", "build", "dist")},
}


class Scope:
    def __init__(self, write=(), read=(), name=None, check=None):
        self.write = sorted({clean(p) for p in write if clean(p)})
        self.read = sorted({clean(p) for p in read if clean(p)})
        self.name = name
        self.check = check

    def __bool__(self):
        return bool(self.write or self.read)

    def as_dict(self):
        return {"name": self.name, "write": self.write, "read": self.read}


def clean(path):
    """A repository-relative path without ./, trailing slashes or a trailing /** glob."""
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


def repo_root(cwd):
    out = subprocess.run(["git", "-C", cwd, "rev-parse", "--show-toplevel"], capture_output=True, text=True)
    if out.returncode != 0:
        raise ValueError(f"{cwd} is not inside a git repository")
    return out.stdout.strip()


def tracked_files(root):
    out = subprocess.run(["git", "-C", root, "ls-files", "-z"], capture_output=True, text=True, check=True)
    return [f for f in out.stdout.split("\0") if f]


def load_scopes(root):
    """The named scopes in .agent-scopes.toml, or {} when the repository has none."""
    path = os.path.join(root, SCOPES_FILE)
    if not os.path.isfile(path):
        return {}
    if tomllib is None:
        raise ValueError(f"{SCOPES_FILE} needs Python 3.11 or later (tomllib)")
    with open(path, "rb") as fh:
        data = tomllib.load(fh)
    scopes = data.get("scope", {})
    for name, spec in scopes.items():
        unknown = set(spec) - {"write", "read", "check"}
        if unknown:
            raise ValueError(f"{SCOPES_FILE}: scope {name!r} has unknown keys {sorted(unknown)}")
        if not spec.get("write") and not spec.get("read"):
            raise ValueError(f"{SCOPES_FILE}: scope {name!r} has neither write nor read")
    return scopes


def resolve_scope(root, name=None, write=(), read=()):
    """A Scope from a named entry in .agent-scopes.toml, widened by the inline paths."""
    write, read, check = list(write), list(read), None
    if name:
        scopes = load_scopes(root)
        if name not in scopes:
            known = ", ".join(sorted(scopes)) or f"none ({SCOPES_FILE} missing or empty)"
            raise ValueError(f"no scope {name!r}; known: {known}")
        spec = scopes[name]
        write += spec.get("write", [])
        read += spec.get("read", [])
        check = spec.get("check")
    for p in write + read:
        if not clean(p):
            raise ValueError(f"scope path {p!r} must be relative to the repository root and stay inside it")
    return Scope(write, read, name=name, check=check)


def _inside(path, roots):
    return any(path == r or path.startswith(r + "/") for r in roots)


def _holds(path, roots):
    return any(r.startswith(path + "/") for r in roots)


def outside(files, allowed, keep_root_files=True):
    """The fewest tracked directories and files that cover everything outside allowed.

    A directory that holds an allowed path is not denied as a whole: its other entries are.
    Files at the top level stay readable (build files, README, configuration) unless
    keep_root_files is off, as it is for writes.
    """
    allowed = [a for a in allowed if a]
    dirs, loose = set(), []
    for f in files:
        parts = f.split("/")
        for i in range(1, len(parts)):
            dirs.add("/".join(parts[:i]))
        loose.append(f)
    blocked_dirs = {d for d in dirs if not _inside(d, allowed) and not _holds(d, allowed)}
    top = sorted(d for d in blocked_dirs if not any(d.startswith(o + "/") for o in blocked_dirs if o != d))
    result = list(top)
    for f in loose:
        if _inside(f, allowed) or any(f.startswith(d + "/") for d in top):
            continue
        if "/" not in f and keep_root_files:
            continue
        result.append(f)
    return sorted(result)


def toolchain_outputs(root, files):
    """Build-output paths that exist now, for every toolchain whose manifest is tracked."""
    found = set()
    for f in files:
        base = os.path.basename(f)
        folder = os.path.dirname(f)
        for spec in TOOLCHAINS.values():
            if base in spec["manifests"]:
                for out in spec["outputs"]:
                    rel = f"{folder}/{out}" if folder else out
                    if os.path.isdir(os.path.join(root, rel)):
                        found.add(rel)
    return sorted(found)


def plan(root, scope, read_block=True, files=None):
    """What the harness must enforce: write paths, denied writes, denied reads, build outputs."""
    files = tracked_files(root) if files is None else files
    outputs = toolchain_outputs(root, files)
    deny_write = outside(files, scope.write + outputs, keep_root_files=False)
    deny_read = outside(files, scope.write + scope.read + outputs) if read_block else []
    return {"write": scope.write, "outputs": outputs, "deny_write": deny_write, "deny_read": deny_read}


def changed_paths(root):
    """Paths the working tree changed, untracked ones included, the ledger excluded."""
    out = subprocess.run(["git", "-C", root, "status", "--porcelain=v1", "-z", "--untracked-files=all"],
                         capture_output=True, text=True, check=True)
    paths, entries = [], out.stdout.split("\0")
    i = 0
    while i < len(entries):
        entry = entries[i]
        i += 1
        if not entry:
            continue
        status, path = entry[:2], entry[3:]
        if "R" in status or "C" in status:
            i += 1  # why: -z puts a rename's old path in the next entry; the new path is what counts
        if not _inside(path, [LEDGER_DIR]):
            paths.append(path)
    return sorted(set(paths))


def _fingerprint(root, rel):
    path = os.path.join(root, rel)
    if not os.path.isfile(path):
        return None
    with open(path, "rb") as fh:
        return hashlib.sha256(fh.read()).hexdigest()


def snapshot(root):
    """The working tree's uncommitted paths and their content, taken before a run."""
    return {p: _fingerprint(root, p) for p in changed_paths(root)}


def guard(root, scope, before=None):
    """Paths the run changed outside the write scope; empty when the unit kept to it.

    before (from snapshot) holds what was already uncommitted: such a path counts only
    if the run changed it again.
    """
    before = before or {}
    changed = [p for p in changed_paths(root) if p not in before or before[p] != _fingerprint(root, p)]
    changed += [p for p in before if p not in changed and before[p] != _fingerprint(root, p)]
    return sorted(p for p in set(changed) if not (scope.write and _inside(p, scope.write)))
