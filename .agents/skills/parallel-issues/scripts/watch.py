#!/usr/bin/env python3
"""Watch the CI state of several pull requests and print one line per change.

Forge from the remote URL: github.com through `gh`, anything else as Forgejo/Gitea through its API
(token from FORGEJO_TOKEN, GITEA_TOKEN or git's credential helper). Meant to run in the background (in Claude Code, under a Monitor):
each printed line is an event. Exits when every pull request has merged or closed, or with
--settled once none is pending.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time
import urllib.request

WIP = re.compile(r"^\s*(\[?wip\]?:?|draft:)", re.IGNORECASE)


def parse_remote(url):
    """(kind, base, owner, repo) from an https, http or ssh remote URL."""
    m = re.match(r"^(?:(https?)://(?:[^@/]+@)?([^/]+)/|(?:ssh://)?[^@]+@([^:/]+)[:/](?:\d+/)?)([^/]+)/([^/]+?)(?:\.git)?/?$", url.strip())
    if not m:
        raise ValueError(f"cannot read the remote URL: {url}")
    scheme, host, ssh_host, owner, repo = m.groups()
    host = host or ssh_host
    kind = "github" if host.split(":")[0] == "github.com" else "gitea"
    base = f"{scheme or 'https'}://{host}"
    return kind, base, owner, repo


def ci_github(rollup):
    states = []
    for c in rollup or []:
        if c.get("__typename") == "StatusContext" or "state" in c and "conclusion" not in c:
            states.append({"SUCCESS": "success", "PENDING": "pending", "EXPECTED": "pending"}.get(c.get("state"), "failure"))
        elif c.get("status") != "COMPLETED":
            states.append("pending")
        else:
            states.append("success" if c.get("conclusion") in ("SUCCESS", "NEUTRAL", "SKIPPED") else "failure")
    return combine(states), [c.get("name") or c.get("context") for c, s in zip(rollup or [], states) if s == "failure"]


def ci_gitea(status):
    statuses = status.get("statuses") or []
    states = [{"success": "success", "pending": "pending", "warning": "success"}.get(s.get("status"), "failure") for s in statuses]
    failing = [f"{s.get('context')} {s.get('target_url') or ''}".strip() for s, st in zip(statuses, states) if st == "failure"]
    return combine(states), failing


def combine(states):
    if not states:
        return "none"
    if "failure" in states:
        return "failure"
    return "pending" if "pending" in states else "success"


def snapshot_github(n, owner, repo):
    out = subprocess.run(
        ["gh", "pr", "view", str(n), "--repo", f"{owner}/{repo}", "--json", "title,state,isDraft,statusCheckRollup,url"],
        capture_output=True, text=True, check=True,
    ).stdout
    pr = json.loads(out)
    ci, failing = ci_github(pr.get("statusCheckRollup"))
    state = {"MERGED": "merged", "CLOSED": "closed"}.get(pr["state"], "open")
    return {"state": state, "title": pr["title"], "wip": pr.get("isDraft") or bool(WIP.match(pr["title"])), "ci": ci, "failing": failing, "url": pr.get("url", "")}


def token_for(base):
    for var in ("FORGEJO_TOKEN", "GITEA_TOKEN"):
        if os.environ.get(var):
            return os.environ[var]
    proto, host = base.split("://", 1)
    r = subprocess.run(["git", "credential", "fill"], input=f"protocol={proto}\nhost={host}\n\n", capture_output=True, text=True,
                       env={**os.environ, "GIT_TERMINAL_PROMPT": "0"})
    for line in r.stdout.splitlines():
        if line.startswith("password="):
            return line.split("=", 1)[1]
    return None


def snapshot_gitea(n, base, owner, repo, token):
    def get(path):
        req = urllib.request.Request(f"{base}/api/v1/repos/{owner}/{repo}{path}")
        if token:
            req.add_header("Authorization", f"token {token}")
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.load(r)

    pr = get(f"/pulls/{n}")
    ci, failing = ci_gitea(get(f"/commits/{pr['head']['sha']}/status"))
    state = "merged" if pr.get("merged") else ("closed" if pr["state"] == "closed" else "open")
    return {"state": state, "title": pr["title"], "wip": bool(pr.get("draft")) or bool(WIP.match(pr["title"])), "ci": ci, "failing": failing, "url": pr.get("html_url", "")}


def line(n, s):
    out = f"PR {n} {s['state']} ci={s['ci']}{' wip' if s['wip'] else ''} \"{s['title']}\""
    if s["ci"] == "failure" and s["failing"]:
        out += " failing: " + "; ".join(s["failing"])
    return out + (f" {s['url']}" if s["url"] else "")


def key(s):
    return (s["state"], s["ci"], s["wip"], s["title"])


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("prs", nargs="+", type=int)
    ap.add_argument("--interval", type=int, default=60, help="seconds between polls")
    ap.add_argument("--remote", default="origin")
    ap.add_argument("--settled", action="store_true", help="exit once no pull request is pending")
    ap.add_argument("--once", action="store_true", help="print the current state and exit")
    a = ap.parse_args(argv)
    url = subprocess.run(["git", "remote", "get-url", a.remote], capture_output=True, text=True, check=True).stdout
    kind, base, owner, repo = parse_remote(url)
    token = token_for(base) if kind == "gitea" else None
    seen, errors = {}, {}
    while True:
        for n in a.prs:
            try:
                s = snapshot_github(n, owner, repo) if kind == "github" else snapshot_gitea(n, base, owner, repo, token)
            except Exception as e:  # why: a network blip or a rate limit must not end the watch
                if errors.get(n) != str(e):
                    print(f"PR {n} error: {e}", flush=True)
                errors[n] = str(e)
                continue
            errors.pop(n, None)
            if n not in seen or key(seen[n]) != key(s):
                print(line(n, s), flush=True)
            seen[n] = s
        done = len(seen) == len(a.prs) and all(s["state"] != "open" for s in seen.values())
        settled = len(seen) == len(a.prs) and all(s["state"] != "open" or s["ci"] != "pending" for s in seen.values())
        if a.once or done or (a.settled and settled):
            return 0
        time.sleep(a.interval)


if __name__ == "__main__":
    sys.exit(main())
