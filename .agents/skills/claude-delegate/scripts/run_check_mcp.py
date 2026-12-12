#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""A one-tool MCP server (stdio) that runs a delegated unit's check outside the agent's sandbox.

Usage: run_check_mcp.py <cwd> <command>

The agent's sandbox denies reads outside its scope, but a build reads the whole repository.
MCP servers run outside both Codex's and Claude Code's sandboxes, so the check runs here:
one fixed command, no arguments from the agent, so it cannot be used to read other files.
Shared by codex-delegate and claude-delegate; the two copies are kept identical by a test.
"""
import json
import subprocess
import sys

TOOL = "run_check"
# why: a build log can run to thousands of lines; the tail holds the verdict and the errors
MAX_LINES = 200
TIMEOUT_S = 1800


def describe():
    return {"name": TOOL,
            "description": "Verify this unit: runs its build and tests as the orchestrator set them, "
                           "and returns the exit code and the output's last lines.",
            "inputSchema": {"type": "object", "properties": {}}}


def run(cwd, command):
    try:
        r = subprocess.run(command, shell=True, cwd=cwd, capture_output=True, text=True, timeout=TIMEOUT_S)
        code, out = r.returncode, (r.stdout + r.stderr)
    except subprocess.TimeoutExpired as e:
        code, out = 124, f"{e.stdout or ''}{e.stderr or ''}\ntimed out after {TIMEOUT_S}s"
    lines = out.splitlines()
    if len(lines) > MAX_LINES:
        lines = [f"[{len(lines) - MAX_LINES} earlier lines cut]"] + lines[-MAX_LINES:]
    return code, f"exit {code}\n" + "\n".join(lines)


def handle(msg, cwd, command):
    method, mid = msg.get("method"), msg.get("id")
    if mid is None:
        return None  # a notification
    if method == "initialize":
        version = (msg.get("params") or {}).get("protocolVersion", "2025-06-18")
        return {"protocolVersion": version, "capabilities": {"tools": {}},
                "serverInfo": {"name": "delegate-check", "version": "1"}}
    if method == "tools/list":
        return {"tools": [describe()]}
    if method == "tools/call":
        name = (msg.get("params") or {}).get("name")
        if name != TOOL:
            return {"content": [{"type": "text", "text": f"unknown tool {name}"}], "isError": True}
        code, text = run(cwd, command)
        return {"content": [{"type": "text", "text": text}], "isError": code != 0}
    return {}


def main(argv=None):
    argv = sys.argv[1:] if argv is None else argv
    if len(argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    cwd, command = argv
    for line in sys.stdin:
        if not line.strip():
            continue
        msg = json.loads(line)
        result = handle(msg, cwd, command)
        if result is not None:
            sys.stdout.write(json.dumps({"jsonrpc": "2.0", "id": msg["id"], "result": result}) + "\n")
            sys.stdout.flush()
    return 0


if __name__ == "__main__":
    sys.exit(main())
