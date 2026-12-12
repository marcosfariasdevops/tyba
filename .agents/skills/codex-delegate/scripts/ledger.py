#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""The delegation ledger: one line per delegated run, kept in the repository it ran in.

.agent-delegate/ledger.jsonl holds what ran (harness, model, effort, scope, read block, base
commit, handoff hash) and what it cost (tokens, cost when the harness reports it, time, tool
calls) with the guard's and the check's verdicts. .agent-delegate/handoffs/<sha256>.md keeps
the handoff, so the same task can be run again with other settings (delegate.py --replay).
$AGENT_DELEGATE_LEDGER moves the ledger file. Shared by codex-delegate and claude-delegate;
the two copies are kept identical by a test.

    ledger.py list [--last N]
    ledger.py show <id>
    ledger.py compare <id | handoff hash prefix>
"""
import argparse
import contextlib
import datetime
import hashlib
import json
import os
import secrets
import shutil
import subprocess
import sys
import tempfile

DIR = ".agent-delegate"


def ledger_path(root, env=None):
    env = os.environ if env is None else env
    return env.get("AGENT_DELEGATE_LEDGER") or os.path.join(root, DIR, "ledger.jsonl")


def handoff_path(root, digest):
    return os.path.join(root, DIR, "handoffs", f"{digest}.md")


def digest(text):
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def save_handoff(root, text):
    d = digest(text)
    path = handoff_path(root, d)
    if not os.path.isfile(path):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as fh:
            fh.write(text)
    return d


def load_handoff(root, d):
    path = handoff_path(root, d)
    if not os.path.isfile(path):
        raise ValueError(f"handoff {d[:12]} was not kept (run with --no-handoff?): {path} is missing")
    with open(path, encoding="utf-8") as fh:
        return fh.read()


def head(root):
    out = subprocess.run(["git", "-C", root, "rev-parse", "HEAD"], capture_output=True, text=True)
    return out.stdout.strip() or None


def new_entry(harness, tier, spec, *, read_only, base, handoff, scope, read_block, check, replay_of=None):
    now = datetime.datetime.now(datetime.timezone.utc)
    return {
        "id": now.strftime("%Y%m%dT%H%M%S") + "-" + secrets.token_hex(2),
        "at": now.isoformat(timespec="seconds"),
        "harness": harness, "tier": tier, "model": spec["model"], "effort": spec["effort"],
        "read_only": read_only, "base": base, "handoff": handoff,
        "scope": scope.as_dict() if scope else None, "read_block": bool(scope) and read_block,
        "check": check, "replay_of": replay_of,
        "result": {}, "guard": [], "check_passed": None,
    }


def record(root, entry, env=None):
    path = ledger_path(root, env)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "a", encoding="utf-8") as fh:
        fh.write(json.dumps(entry, sort_keys=True) + "\n")
    return path


def entries(root, env=None):
    path = ledger_path(root, env)
    if not os.path.isfile(path):
        return []
    with open(path, encoding="utf-8") as fh:
        return [json.loads(line) for line in fh if line.strip()]


def find(root, ref, env=None):
    """The entry with this id, or None."""
    return next((e for e in entries(root, env) if e["id"] == ref), None)


def same_task(root, ref, env=None):
    """Every run of the handoff that ref names: an entry id or a handoff hash prefix."""
    all_entries = entries(root, env)
    hit = next((e for e in all_entries if e["id"] == ref), None)
    prefix = hit["handoff"] if hit else ref
    if not prefix:
        return []
    return [e for e in all_entries if e.get("handoff") and e["handoff"].startswith(prefix)]


def local_files(root):
    """Ignored files at the top level (local.properties, .env.local): a fresh worktree lacks them."""
    out = subprocess.run(["git", "-C", root, "ls-files", "--others", "--ignored", "--exclude-standard", "--directory"],
                         capture_output=True, text=True)
    return [f for f in out.stdout.splitlines() if "/" not in f and os.path.isfile(os.path.join(root, f))]


@contextlib.contextmanager
def worktree_at(root, base, setup=None):
    """A temporary detached worktree at base, with the top-level local files copied, removed afterwards.

    setup (a shell command, for example `npm ci`) runs in it first, so the check can run there.
    """
    path = tempfile.mkdtemp(prefix="delegate-replay-")
    os.rmdir(path)
    subprocess.run(["git", "-C", root, "worktree", "add", "-q", "--detach", path, base], check=True)
    try:
        for name in local_files(root):
            shutil.copy2(os.path.join(root, name), os.path.join(path, name))
        if setup and subprocess.run(setup, shell=True, cwd=path).returncode != 0:
            raise ValueError(f"replay setup failed: {setup}")
        yield path
    finally:
        subprocess.run(["git", "-C", root, "worktree", "remove", "--force", path], capture_output=True)
        shutil.rmtree(path, ignore_errors=True)


COLUMNS = [("id", 20), ("harness", 7), ("model", 18), ("effort", 6), ("block", 5), ("secs", 6),
           ("input", 9), ("cached", 9), ("output", 7), ("cost", 7), ("tools", 5), ("check", 5), ("guard", 5)]


def row(e):
    r = e.get("result") or {}
    cost = r.get("cost_usd")
    check = {True: "pass", False: "fail", None: "-"}[e.get("check_passed")]
    values = [e["id"], e["harness"], e["model"], e["effort"], "on" if e.get("read_block") else "off",
              r.get("secs", "-"), r.get("input_tokens", "-"), r.get("cached_tokens", "-"),
              r.get("output_tokens", "-"), "-" if cost is None else f"{cost:.3f}", r.get("tool_calls", "-"),
              check, len(e.get("guard") or [])]
    return "  ".join(str(v).ljust(w) for v, (_, w) in zip(values, COLUMNS))


def table(rows):
    out = ["  ".join(name.ljust(w) for name, w in COLUMNS)]
    out += [row(e) for e in rows]
    return "\n".join(out)


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument("--cwd", default=os.getcwd())
    sub = p.add_subparsers(dest="cmd", required=True)
    ls = sub.add_parser("list")
    ls.add_argument("--last", type=int, default=20)
    sub.add_parser("show").add_argument("id")
    sub.add_parser("compare").add_argument("ref", help="an entry id or a handoff hash prefix")
    a = p.parse_args(argv)
    out = subprocess.run(["git", "-C", a.cwd, "rev-parse", "--show-toplevel"], capture_output=True, text=True)
    root = out.stdout.strip() or a.cwd
    if a.cmd == "list":
        print(table(entries(root)[-a.last:]))
    elif a.cmd == "show":
        e = find(root, a.id)
        if not e:
            print(f"no entry {a.id}", file=sys.stderr)
            return 1
        print(json.dumps(e, indent=2, sort_keys=True))
    else:
        rows = same_task(root, a.ref)
        if not rows:
            print(f"no runs for {a.ref}", file=sys.stderr)
            return 1
        print(f"handoff {rows[0]['handoff'][:12]}: {len(rows)} run(s)")
        print(table(rows))
    return 0


if __name__ == "__main__":
    sys.exit(main())
