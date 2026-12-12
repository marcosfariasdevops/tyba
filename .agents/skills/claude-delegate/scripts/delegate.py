#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Hand a coding task to Claude Code at a tier's model and effort.

Builds and runs a non-interactive `claude -p` call. Tiers map to a model and
an effort; the defaults below are overridden per tier by a JSON file
(--tiers, else $CLAUDE_DELEGATE_TIERS, else
~/.config/claude-delegate/tiers.json) shaped like DEFAULT_TIERS.
"""
import argparse
import json
import os
import shutil
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import ledger  # noqa: E402
import scope as scoping  # noqa: E402

DEFAULT_TIERS = {
    "easy": {"model": "claude-sonnet-5-5", "effort": "low"},
    "medium": {"model": "claude-opus-5-5", "effort": "medium"},
    # why: Claude only implements; reasoning and design stay with Codex, so no tier uses the top reasoning model
    "hard": {"model": "claude-opus-5-5", "effort": "xhigh"},
}
ORDER = ["easy", "medium", "hard"]
EFFORTS = {"low", "medium", "high", "xhigh", "max"}
# why: a delegated unit runs unattended; bypassPermissions would let it do anything, manual would stall on a prompt nobody answers
WRITE_MODES = {"auto", "acceptEdits", "dontAsk"}
CHECK_SERVER = "delegate-check"
CHECK_TOOL = f"mcp__{CHECK_SERVER}__run_check"


def tiers_path(explicit=None, env=None, home=None):
    env = os.environ if env is None else env
    if explicit:
        return explicit
    if env.get("CLAUDE_DELEGATE_TIERS"):
        return env["CLAUDE_DELEGATE_TIERS"]
    home = home or os.path.expanduser("~")
    return os.path.join(home, ".config", "claude-delegate", "tiers.json")


def load_tiers(path):
    tiers = {name: dict(spec) for name, spec in DEFAULT_TIERS.items()}
    if path and os.path.isfile(path):
        with open(path, encoding="utf-8") as fh:
            override = json.load(fh)
        for name, spec in override.items():
            if name not in tiers:
                raise ValueError(f"unknown tier {name!r} in {path}: use one of {', '.join(ORDER)}")
            tiers[name].update(spec)
    for name, spec in tiers.items():
        if spec.get("effort") not in EFFORTS:
            raise ValueError(f"tier {name}: effort {spec.get('effort')!r} is not one of {sorted(EFFORTS)}")
        if not spec.get("model"):
            raise ValueError(f"tier {name}: no model")
    return tiers


def escalate(tier):
    """The next tier up, or None from the top one."""
    i = ORDER.index(tier)
    return ORDER[i + 1] if i + 1 < len(ORDER) else None


def git_common_dir(cwd):
    """The repository's shared .git directory, or None outside a repository."""
    try:
        out = subprocess.run(["git", "-C", cwd, "rev-parse", "--path-format=absolute", "--git-common-dir"],
                             capture_output=True, text=True, check=True)
    except (OSError, subprocess.CalledProcessError):
        return None
    return out.stdout.strip() or None


def sandbox_settings(cwd, git_dir=None, write=True, domains=(), plan=None, check=False):
    """Settings that hold Claude to what Codex's own sandbox allows.

    Codex runs a delegated unit in workspace-write: it writes the worktree and
    temp, not $HOME or the repository's .git, and has no network. The same here:
    Bash runs in Claude Code's sandbox, the tools that sandbox does not cover
    (WebFetch, WebSearch, Edit and Write on .git) are denied, and git commit and
    push are denied as rules too. The orchestrator commits after review.

    With a scope plan (scope.plan), edits are allowed only in its write paths
    (dontAsk denies the rest), Bash cannot write outside them, and the tracked
    paths outside the scope are denied to every read, Bash included.
    """
    deny_write = [git_dir] if git_dir else []
    if not write:
        deny_write.append(cwd)
    deny = ["WebFetch", "WebSearch", "Bash(git commit *)", "Bash(git push *)"]
    # why: "//" makes a permission path absolute; Edit rules cover Write too
    deny += [f"Edit(/{p}/**)" for p in deny_write]
    allow = []
    if plan is not None:
        deny_write += [os.path.join(cwd, p) for p in plan["deny_write"]]
        if write:
            allow += [path_rule("Edit", cwd, p) for p in plan["write"] + plan["outputs"]]
        deny += [path_rule("Read", cwd, p) for p in plan["deny_read"]]
    if check:
        allow.append(CHECK_TOOL)
    permissions = {"deny": deny}
    if allow:
        permissions["allow"] = allow
    return {
        "sandbox": {
            "enabled": True,
            # why: without bubblewrap the sandbox would silently not start and Bash would run unconfined
            "failIfUnavailable": True,
            "autoAllowBashIfSandboxed": True,
            "allowUnsandboxedCommands": False,
            "network": {"allowedDomains": list(domains), "strictAllowlist": True},
            "filesystem": {"denyWrite": deny_write},
        },
        "permissions": permissions,
    }


def path_rule(tool, cwd, rel):
    """A permission rule for one repository path: the whole subtree of a directory, else the file."""
    path = os.path.join(cwd, rel)
    return f"{tool}(/{path}/**)" if os.path.isdir(path) else f"{tool}(/{path})"


def check_server(cwd, command):
    """--mcp-config JSON for the run_check server: the check runs outside the sandbox."""
    server = os.path.join(os.path.dirname(os.path.abspath(__file__)), "run_check_mcp.py")
    return json.dumps({"mcpServers": {CHECK_SERVER: {"command": sys.executable, "args": [server, cwd, command]}}},
                      separators=(",", ":"))


def build_command(claude, spec, prompt, write=True, mode="auto", background=False, as_json=False, budget=None,
                  settings=None, mcp_config=None, capture=False):
    """The claude argv; the handoff goes last, as the prompt argument."""
    if write and mode not in WRITE_MODES:
        raise ValueError(f"permission mode {mode!r} is not one of {sorted(WRITE_MODES)}")
    cmd = [claude]
    # why: --bg starts a detached session that prints its id; -p runs to the end and prints the result
    cmd.append("--bg" if background else "-p")
    cmd += ["--model", spec["model"], "--effort", spec["effort"],
            "--permission-mode", mode if write else "plan"]
    if settings is not None:
        # why: MCP servers run outside the sandbox and could reach the network
        cmd += ["--strict-mcp-config", "--settings", json.dumps(settings, separators=(",", ":"))]
    if mcp_config:
        cmd += ["--mcp-config", mcp_config]
    if not background:
        # why: nobody answers a prompt in a delegated run; deny it instead of hanging
        cmd += ["--permission-prompts", "none"]
        if capture:
            # why: the ledger needs the usage, cost and tool calls the stream reports
            cmd += ["--output-format", "stream-json", "--verbose"]
        elif as_json:
            cmd += ["--output-format", "json"]
        if budget:
            cmd += ["--max-budget-usd", str(budget)]
    cmd.append(prompt)
    return cmd


def parse_stream(stdout):
    """Usage, cost, turns, tool calls and the final text from claude's stream-json output."""
    events = []
    for line in stdout.splitlines():
        try:
            events.append(json.loads(line))
        except ValueError:
            continue
    final = next((e for e in reversed(events) if e.get("type") == "result"), {})
    usage = final.get("usage") or {}
    tools = sum(1 for e in events if e.get("type") == "assistant"
                for c in (e.get("message") or {}).get("content") or [] if c.get("type") == "tool_use")
    cached = usage.get("cache_read_input_tokens", 0)
    prompt = usage.get("input_tokens", 0) + usage.get("cache_creation_input_tokens", 0) + cached
    return {
        "input_tokens": prompt, "cached_tokens": cached, "output_tokens": usage.get("output_tokens", 0),
        "cost_usd": final.get("total_cost_usd"), "turns": final.get("num_turns"), "tool_calls": tools,
        "session_id": final.get("session_id"), "text": final.get("result", ""), "is_error": final.get("is_error"),
    }


def run_check(cwd, command):
    """The check once more, outside any sandbox, for the ledger's verdict."""
    return subprocess.run(command, shell=True, cwd=cwd, capture_output=True).returncode == 0


def execute(a, spec, prompt, cwd, ledger_root, unit_scope, check, replay_of=None):
    """One delegated run: build the command, run it, guard it, check it, record it."""
    write = not a.read_only
    plan = scoping.plan(cwd, unit_scope, read_block=not a.no_read_block) if unit_scope else None
    mode = a.permission_mode
    if plan is not None and write:
        # why: auto and acceptEdits allow edits anywhere in the worktree; dontAsk allows only the scope's rules
        mode = "dontAsk"
    settings = sandbox_settings(cwd, git_common_dir(cwd), write=write, domains=a.allow_domain, plan=plan,
                                check=bool(check))
    if not a.claude and not a.dry_run:
        print("claude-delegate: claude not found on PATH; install Claude Code and log in, or set CLAUDE_BIN",
              file=sys.stderr)
        return 3
    a.claude = a.claude or "claude"
    record = ledger_root is not None and not a.no_ledger and not a.background and not a.dry_run
    cmd = build_command(a.claude, spec, prompt, write=write, mode=mode, background=a.background, as_json=a.json,
                        budget=a.max_budget_usd, settings=settings,
                        mcp_config=check_server(cwd, check) if check else None, capture=record)
    if a.dry_run:
        print(" ".join(cmd[:-1] + ["<handoff>"]))
        return 0
    if not record:
        if a.background and not a.no_ledger:
            print("claude-delegate: background run, not recorded in the ledger", file=sys.stderr)
        return subprocess.call(cmd, cwd=cwd)
    entry = ledger.new_entry("claude", a.tier, spec, read_only=a.read_only, base=ledger.head(cwd),
                             handoff=None if a.no_handoff else ledger.save_handoff(ledger_root, prompt),
                             scope=unit_scope, read_block=not a.no_read_block, check=check, replay_of=replay_of)
    before = scoping.snapshot(cwd) if unit_scope else None
    started = time.monotonic()
    proc = subprocess.run(cmd, cwd=cwd, capture_output=True, text=True)
    result = parse_stream(proc.stdout)
    text = result.pop("text")
    result.update({"exit": proc.returncode, "secs": round(time.monotonic() - started, 1)})
    entry["result"] = result
    if unit_scope:
        entry["guard"] = scoping.guard(cwd, unit_scope, before)
    if check:
        entry["check_passed"] = run_check(cwd, check)
    path = ledger.record(ledger_root, entry)
    if a.json:
        print(json.dumps({**entry, "text": text}, indent=2, sort_keys=True))
    else:
        print(text)
        if proc.returncode and proc.stderr:
            print(proc.stderr, file=sys.stderr)
    print(f"claude-delegate: ledger entry {entry['id']} in {os.path.relpath(path, ledger_root)}", file=sys.stderr)
    if proc.returncode:
        return proc.returncode
    if entry["guard"]:
        print("claude-delegate: changed outside the write scope: " + ", ".join(entry["guard"]), file=sys.stderr)
        return 4
    if entry["check_passed"] is False:
        print(f"claude-delegate: the check failed: {check}", file=sys.stderr)
        return 5
    return 0


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    p.add_argument("tier", nargs="?", choices=ORDER)
    p.add_argument("--prompt-file", help="the handoff prompt")
    p.add_argument("--cwd", default=os.getcwd(), help="the worktree Claude works in")
    p.add_argument("--read-only", action="store_true", help="no edits: diagnosis, research, review (plan mode)")
    p.add_argument("--permission-mode", default="auto", help=f"for a writing run: {', '.join(sorted(WRITE_MODES))}")
    p.add_argument("--background", action="store_true", help="start a background session (claude --bg); not recorded")
    p.add_argument("--json", action="store_true", help="print the ledger entry and the result as JSON")
    p.add_argument("--max-budget-usd", type=float, help="stop the run past this spend")
    p.add_argument("--allow-domain", action="append", default=[], metavar="HOST",
                   help="let sandboxed commands reach HOST (repeatable); none by default, as in Codex")
    p.add_argument("--scope", metavar="NAME", help="a named scope from .agent-scopes.toml")
    p.add_argument("--write", action="append", default=[], metavar="PATH", help="a path the unit may write (repeatable)")
    p.add_argument("--read", action="append", default=[], metavar="PATH",
                   help="a path the unit may read besides its write paths (repeatable)")
    p.add_argument("--no-read-block", action="store_true", help="with a scope, let the unit read the whole repository")
    p.add_argument("--check", metavar="CMD", help="the unit's check, offered as the run_check tool and run after")
    p.add_argument("--no-ledger", action="store_true", help="do not record the run in .agent-delegate/")
    p.add_argument("--no-handoff", action="store_true", help="record the run but not the handoff text")
    p.add_argument("--replay", metavar="ID", help="run a ledger entry's handoff again at its base commit")
    p.add_argument("--setup", metavar="CMD", help="with --replay: prepare the fresh worktree first (e.g. npm ci)")
    p.add_argument("--model", help="override the tier's model")
    p.add_argument("--effort", choices=sorted(EFFORTS), help="override the tier's effort")
    p.add_argument("--tiers", help="JSON file overriding the tier table")
    p.add_argument("--dry-run", action="store_true", help="print the command, run nothing")
    p.add_argument("--show-tiers", action="store_true", help="print the tier table in effect")
    p.add_argument("--next", metavar="TIER", choices=ORDER, help="print the tier above TIER")
    a = p.parse_args(argv)

    try:
        tiers = load_tiers(tiers_path(a.tiers))
    except (ValueError, json.JSONDecodeError) as e:
        print(f"claude-delegate: {e}", file=sys.stderr)
        return 2
    if a.show_tiers:
        print(json.dumps(tiers, indent=2))
        return 0
    if a.next:
        up = escalate(a.next)
        print(up or "none")
        return 0 if up else 1
    a.claude = os.environ.get("CLAUDE_BIN") or shutil.which("claude")
    cwd = os.path.abspath(a.cwd)
    try:
        root = scoping.repo_root(cwd)
    except ValueError:
        root = None  # why: outside a repository there is no scope to hold and no ledger to write
    try:
        if a.replay and not root:
            raise ValueError("--replay needs a git repository")
        if a.replay:
            return replay(a, tiers, root)
        if not a.tier or not a.prompt_file:
            p.error("tier and --prompt-file are required")
        prompt_file = os.path.abspath(a.prompt_file)
        if not os.path.isfile(prompt_file):
            print(f"claude-delegate: no prompt file {prompt_file}", file=sys.stderr)
            return 2
        with open(prompt_file, encoding="utf-8") as fh:
            prompt = fh.read()
        if not root and (a.scope or a.write or a.read):
            raise ValueError("a scope needs a git repository")
        unit_scope = scoping.resolve_scope(root, a.scope, a.write, a.read) if root else scoping.Scope()
        check = a.check or unit_scope.check
        spec = {**tiers[a.tier], **({"model": a.model} if a.model else {}), **({"effort": a.effort} if a.effort else {})}
        return execute(a, spec, prompt, cwd, root, unit_scope or None, check)
    except ValueError as e:
        print(f"claude-delegate: {e}", file=sys.stderr)
        return 2


def replay(a, tiers, root):
    """Run a recorded handoff again, at its base commit, with this call's settings where given."""
    entry = ledger.find(root, a.replay)
    if not entry:
        raise ValueError(f"no ledger entry {a.replay}")
    prompt = ledger.load_handoff(root, entry["handoff"] or "")
    a.tier = a.tier or entry["tier"]
    spec = {**tiers[a.tier], **({"model": a.model} if a.model else {}), **({"effort": a.effort} if a.effort else {})}
    if not (a.model or a.effort) and entry["harness"] == "claude" and a.tier == entry["tier"]:
        spec = {"model": entry["model"], "effort": entry["effort"]}
    recorded = entry.get("scope") or {}
    unit_scope = scoping.Scope(recorded.get("write", []) + a.write, recorded.get("read", []) + a.read,
                               name=recorded.get("name"))
    a.no_read_block = a.no_read_block or (bool(recorded) and not entry.get("read_block"))
    a.read_only = a.read_only or entry.get("read_only", False)
    check = a.check or entry.get("check")
    if not entry.get("base"):
        raise ValueError(f"entry {a.replay} has no base commit to replay from")
    with ledger.worktree_at(root, entry["base"], setup=a.setup) as tree:
        return execute(a, spec, prompt, tree, root, unit_scope or None, check, replay_of=entry["id"])


if __name__ == "__main__":
    sys.exit(main())
