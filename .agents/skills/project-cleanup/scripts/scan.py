#!/usr/bin/env python3
"""Find what a repository can let go of: merged branches and their worktrees, remote branches of
merged pull requests, local base branches behind their remote, open issues that a merged pull
request closes, open pull requests already in their base, and stale work.

Prints a report and, with --plan FILE, writes the plan that apply.py runs. Each action is "safe"
(the evidence is complete: delete or close it), "ask" (likely, but a person decides) or "info"
(reported, no command). Forge from the remote URL: github.com through gh, anything else as
Forgejo/Gitea through "tea api". Nothing is changed here except "git fetch --prune".
"""
import argparse
import datetime
import json
import re
import subprocess
import sys

CLOSING = re.compile(r"\b(?:close[sd]?|fix(?:e[sd])?|resolve[sd]?)\b:?\s+((?:#\d+(?:\s*,\s*|\s+and\s+|\s+)?)+)", re.I)
WEAK = re.compile(r"\b(?:refs?|references|part of|see|related to|follow[- ]up (?:to|of))\b:?\s+((?:#\d+(?:\s*,\s*|\s+and\s+|\s+)?)+)", re.I)
BRANCH_ISSUE = re.compile(r"^[\w.-]+/(\d+)-")
DAY = 86400


def numbers(group):
    return [int(n) for n in re.findall(r"#(\d+)", group)]


def issue_refs(pr):
    """(closing, weak) issue numbers a pull request names; the branch number counts as closing."""
    text = f"{pr.get('title') or ''}\n{pr.get('body') or ''}"
    closing = {n for m in CLOSING.finditer(text) for n in numbers(m.group(1))}
    weak = {n for m in WEAK.finditer(text) for n in numbers(m.group(1))}
    m = BRANCH_ISSUE.match(pr.get("head") or "")
    if m:
        closing.add(int(m.group(1)))
    closing.discard(pr["number"])
    return closing, weak - closing - {pr["number"]}


def parse_remote(url):
    """(kind, owner, repo) from an https, http or ssh remote URL."""
    m = re.match(r"^(?:https?://(?:[^@/]+@)?([^/]+)/|(?:ssh://)?[^@]+@([^:/]+)[:/](?:\d+/)?)([^/]+)/([^/]+?)(?:\.git)?/?$", url.strip())
    if not m:
        raise ValueError(f"cannot read the remote URL: {url}")
    host = (m.group(1) or m.group(2)).split(":")[0]
    return ("github" if host == "github.com" else "gitea"), m.group(3), m.group(4)


def latest_by_head(prs):
    out = {}
    for pr in sorted(prs, key=lambda p: p["number"]):
        out[pr["head"]] = pr
    return out


def age_days(ts, now):
    return int((now - ts) // DAY) if ts else 0


class Plan:
    def __init__(self):
        self.actions = []

    def add(self, id, level, what, reason, commands=()):
        self.actions.append({"id": id, "level": level, "what": what, "reason": reason, "commands": [list(c) for c in commands]})


def classify(facts, prs, issues, cfg, is_ancestor, now):
    """Turn the facts into a plan. is_ancestor(sha, ref) answers "is sha already in ref"."""
    remote, kind = cfg["remote"], cfg["forge"]
    bases = [b for b in (cfg["integration"], cfg["default"]) if b]
    protected = set(bases) | set(cfg.get("keep", []))
    by_head = latest_by_head(prs)
    worktree_of = {w["branch"]: w for w in facts["worktrees"] if w.get("branch")}
    remote_names = {r["name"] for r in facts["remote"]}
    stale = cfg["stale_days"]
    plan = Plan()

    def in_base(sha):
        return next((b for b in bases if f"{remote}/{b}" in facts["remote_refs"] and is_ancestor(sha, f"{remote}/{b}")), None)

    def merged_pr(name, sha):
        pr = by_head.get(name)
        if pr and pr["state"] == "merged" and (sha == pr.get("head_sha") or (pr.get("head_sha") and is_ancestor(sha, pr["head_sha"]))):
            return pr
        return None

    for b in facts["local"]:
        name, sha = b["name"], b["sha"]
        wt = worktree_of.get(name)
        if name in protected:
            if b.get("behind") and not b.get("ahead"):
                if wt and wt["dirty"]:
                    plan.add(f"ff:{name}", "info", f"{name} is {b['behind']} behind {b['upstream']}", f"checked out in {wt['path']} with uncommitted changes")
                elif wt:
                    plan.add(f"ff:{name}", "safe", f"fast-forward {name} ({b['behind']} behind)", f"checked out in {wt['path']}, clean",
                             [["git", "-C", wt["path"], "merge", "--ff-only", b["upstream"]]])
                else:
                    plan.add(f"ff:{name}", "safe", f"fast-forward {name} ({b['behind']} behind)", "not checked out",
                             [["git", "fetch", remote, f"{name}:{name}"]])
            continue
        pr = merged_pr(name, sha)
        base = in_base(sha)
        open_pr = by_head.get(name) if by_head.get(name, {}).get("state") == "open" else None
        if open_pr:
            continue
        if pr or base:
            how = f"pull request #{pr['number']} merged" if pr else f"already in {base}"
            # why: -d checks HEAD or the upstream, not the base; the merge is already proven above.
            delete = ["git", "branch", "-D", name]
            if wt and wt.get("main"):
                target = cfg["integration"] or cfg["default"]
                if wt["dirty"]:
                    plan.add(f"branch:{name}", "info", f"main checkout is on {name}", f"{how}, but it has uncommitted changes; commit or stash them, then switch it to {target}")
                else:
                    switch = [["git", "-C", wt["path"], "switch", target]]
                    if f"{remote}/{target}" in facts["remote_refs"]:
                        switch.append(["git", "-C", wt["path"], "merge", "--ff-only", f"{remote}/{target}"])
                    plan.add(f"branch:{name}", "ask", f"switch the main checkout from {name} to {target} and delete {name}",
                             f"{how}; the main checkout may be shared", switch + [delete])
            elif wt and wt["dirty"]:
                plan.add(f"branch:{name}", "ask", f"remove worktree {wt['path']} and branch {name}", f"{how}, but the worktree has uncommitted changes",
                         [["git", "worktree", "remove", "--force", wt["path"]], delete])
            elif wt and not pr and not b.get("gone"):
                plan.add(f"branch:{name}", "ask", f"remove worktree {wt['path']} and branch {name}", f"{how} with no pull request: maybe work not started yet",
                         [["git", "worktree", "remove", wt["path"]], delete])
            elif wt:
                plan.add(f"branch:{name}", "safe", f"remove worktree {wt['path']} and branch {name}", how,
                         [["git", "worktree", "remove", wt["path"]], delete])
            else:
                plan.add(f"branch:{name}", "safe", f"delete branch {name}", how, [delete])
            continue
        last = by_head.get(name)
        if last and last["state"] == "closed":
            plan.add(f"branch:{name}", "ask", f"delete branch {name}", f"pull request #{last['number']} was closed without merging; the commits go with it",
                     ([["git", "worktree", "remove", wt["path"]]] if wt and not wt.get("main") else []) + [["git", "branch", "-D", name]])
        elif last and last["state"] == "merged":
            plan.add(f"branch:{name}", "ask", f"delete branch {name}", f"pull request #{last['number']} merged, but the branch has commits after it",
                     ([["git", "worktree", "remove", wt["path"]]] if wt and not wt.get("main") else []) + [["git", "branch", "-D", name]])
        elif b.get("gone"):
            plan.add(f"branch:{name}", "ask", f"delete branch {name}", "its remote branch is gone and it is in no base branch",
                     ([["git", "worktree", "remove", wt["path"]]] if wt and not wt.get("main") else []) + [["git", "branch", "-D", name]])
        elif age_days(b.get("date"), now) >= stale and name not in remote_names:
            plan.add(f"branch:{name}", "info", f"{name} is unmerged and never pushed", f"last commit {age_days(b.get('date'), now)} days ago")

    for r in facts["remote"]:
        name, sha = r["name"], r["sha"]
        if name in protected:
            continue
        last = by_head.get(name)
        if last and last["state"] == "open":
            continue
        pr = merged_pr(name, sha)
        base = in_base(sha)
        push = ["git", "push", remote, "--delete", name]
        if pr or base:
            plan.add(f"remote:{name}", "safe", f"delete {remote}/{name}", f"pull request #{pr['number']} merged" if pr else f"already in {base}", [push])
        elif last and last["state"] == "closed":
            plan.add(f"remote:{name}", "ask", f"delete {remote}/{name}", f"pull request #{last['number']} was closed without merging", [push])
        elif last and last["state"] == "merged":
            plan.add(f"remote:{name}", "ask", f"delete {remote}/{name}", f"pull request #{last['number']} merged, but the branch has commits after it", [push])
        elif age_days(r.get("date"), now) >= stale:
            plan.add(f"remote:{name}", "info", f"{remote}/{name} has no pull request", f"last commit {age_days(r.get('date'), now)} days ago")

    for pr in prs:
        if pr["state"] != "open":
            continue
        base_ref = f"{remote}/{pr['base']}"
        if pr.get("head_sha") and base_ref in facts["remote_refs"] and is_ancestor(pr["head_sha"], base_ref):
            plan.add(f"pr:{pr['number']}", "ask", f"close pull request #{pr['number']} {pr['title']}", f"its head is already in {pr['base']}",
                     close_pr(kind, pr["number"], f"Its commits are already in {pr['base']}."))
        elif age_days(pr.get("updated"), now) >= stale:
            plan.add(f"pr:{pr['number']}", "info", f"pull request #{pr['number']} {pr['title']}", f"no activity for {age_days(pr['updated'], now)} days")

    closes, weak, open_refs = {}, {}, {}
    for pr in prs:
        c, w = issue_refs(pr)
        target = open_refs if pr["state"] == "open" else closes if pr["state"] == "merged" else None
        if target is None:
            continue
        for n in c:
            target.setdefault(n, []).append(pr["number"])
        if pr["state"] == "merged":
            for n in w:
                weak.setdefault(n, []).append(pr["number"])
    for issue in issues:
        n = issue["number"]
        if n in open_refs:
            continue
        refs = ", ".join(f"#{p}" for p in sorted(closes.get(n, [])))
        if n in closes:
            plan.add(f"issue:{n}", "safe", f"close issue #{n} {issue['title']}", f"merged pull request {refs} closes it",
                     close_issue(kind, n, f"Done in {refs}, merged."))
        elif n in weak:
            refs = ", ".join(f"#{p}" for p in sorted(weak[n]))
            plan.add(f"issue:{n}", "ask", f"close issue #{n} {issue['title']}", f"merged pull request {refs} only refers to it",
                     close_issue(kind, n, f"Done in {refs}, merged."))
        elif age_days(issue.get("updated"), now) >= stale:
            plan.add(f"issue:{n}", "info", f"issue #{n} {issue['title']}", f"no activity for {age_days(issue['updated'], now)} days")
    # why: fast-forwards first, so a later switch onto a base branch does not make its fetch refuse.
    return sorted(plan.actions, key=lambda a: not a["id"].startswith("ff:"))


def close_issue(kind, n, comment):
    if kind == "github":
        return [["gh", "issue", "close", str(n), "--comment", comment]]
    return [["tea", "comment", str(n), comment], ["tea", "issues", "close", str(n)]]


def close_pr(kind, n, comment):
    if kind == "github":
        return [["gh", "pr", "close", str(n), "--comment", comment]]
    return [["tea", "comment", str(n), comment], ["tea", "pulls", "close", str(n)]]


# --- gathering -------------------------------------------------------------------------------

def run(*cmd, check=True):
    p = subprocess.run(cmd, capture_output=True, text=True)
    if check and p.returncode:
        raise SystemExit(f"{' '.join(cmd)} failed: {p.stderr.strip()}")
    return p


def iso(ts):
    return datetime.datetime.fromisoformat(ts.replace("Z", "+00:00")).timestamp() if ts else 0


def git_facts(remote):
    local = []
    fmt = "%(refname:short)%00%(objectname)%00%(upstream:short)%00%(upstream:track)%00%(committerdate:unix)"
    for line in run("git", "for-each-ref", f"--format={fmt}", "refs/heads").stdout.splitlines():
        name, sha, up, track, date = line.split("\0")
        ahead = re.search(r"ahead (\d+)", track)
        behind = re.search(r"behind (\d+)", track)
        local.append({"name": name, "sha": sha, "upstream": up, "gone": track == "[gone]", "date": int(date or 0),
                      "ahead": int(ahead.group(1)) if ahead else 0, "behind": int(behind.group(1)) if behind else 0})
    remote_list, refs = [], set()
    for line in run("git", "for-each-ref", "--format=%(refname)%00%(objectname)%00%(committerdate:unix)", f"refs/remotes/{remote}").stdout.splitlines():
        ref, sha, date = line.split("\0")
        short = ref[len("refs/remotes/"):]
        if short == f"{remote}/HEAD":
            continue
        refs.add(short)
        remote_list.append({"name": short[len(remote) + 1:], "sha": sha, "date": int(date or 0)})
    worktrees, cur = [], {}
    for line in run("git", "worktree", "list", "--porcelain").stdout.splitlines() + [""]:
        if not line:
            if cur:
                worktrees.append(cur)
            cur = {}
        elif line.startswith("worktree "):
            cur = {"path": line[9:], "main": not worktrees, "branch": None}
        elif line.startswith("branch refs/heads/"):
            cur["branch"] = line[len("branch refs/heads/"):]
        elif line == "prunable" or line.startswith("prunable "):
            cur["prunable"] = True
    for w in worktrees:
        w["dirty"] = bool(not w.get("prunable") and run("git", "-C", w["path"], "status", "--porcelain", check=False).stdout.strip())
    return {"local": local, "remote": remote_list, "remote_refs": refs, "worktrees": worktrees}


def forge_facts(kind, owner, repo):
    if kind == "github":
        prs = json.loads(run("gh", "pr", "list", "--state", "all", "--limit", "1000", "--json",
                             "number,state,headRefName,headRefOid,baseRefName,title,body,updatedAt").stdout)
        prs = [{"number": p["number"], "state": p["state"].lower(), "head": p["headRefName"], "head_sha": p["headRefOid"],
                "base": p["baseRefName"], "title": p["title"], "body": p["body"], "updated": iso(p["updatedAt"])} for p in prs]
        issues = json.loads(run("gh", "issue", "list", "--state", "open", "--limit", "1000", "--json", "number,title,updatedAt").stdout)
        issues = [{"number": i["number"], "title": i["title"], "updated": iso(i["updatedAt"])} for i in issues]
        return prs, issues
    def pages(path):
        out, page = [], 1
        while True:
            sep = "&" if "?" in path else "?"
            chunk = json.loads(run("tea", "api", f"/repos/{owner}/{repo}/{path}{sep}limit=50&page={page}").stdout or "[]")
            out += chunk
            if len(chunk) < 50:
                return out
            page += 1
    prs = [{"number": p["number"], "state": "open" if p["state"] == "open" else "merged" if p.get("merged") else "closed",
            "head": p["head"]["ref"], "head_sha": p["head"]["sha"], "base": p["base"]["ref"], "title": p["title"],
            "body": p.get("body") or "", "updated": iso(p.get("updated_at"))} for p in pages("pulls?state=all")]
    issues = [{"number": i["number"], "title": i["title"], "updated": iso(i.get("updated_at"))} for i in pages("issues?state=open&type=issues")]
    return prs, issues


def is_ancestor(sha, ref):
    if run("git", "cat-file", "-e", f"{sha}^{{commit}}", check=False).returncode:
        return False
    return run("git", "merge-base", "--is-ancestor", sha, ref, check=False).returncode == 0


def remote_head(remote):
    p = run("git", "symbolic-ref", "--short", f"refs/remotes/{remote}/HEAD", check=False)
    return p.stdout.strip()[len(remote) + 1:] if p.returncode == 0 else None


def report(actions):
    lines = []
    for level, title in (("safe", "Safe"), ("ask", "Ask first"), ("info", "For information")):
        group = [a for a in actions if a["level"] == level]
        if group:
            lines.append(f"## {title} ({len(group)})")
            lines += [f"- [{a['id']}] {a['what']}: {a['reason']}" for a in group]
            lines.append("")
    return "\n".join(lines) or "Nothing to clean up."


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--remote", default="origin")
    ap.add_argument("--integration", help="integration branch (default: dev when the remote has it)")
    ap.add_argument("--default", help="default branch (default: the remote's HEAD)")
    ap.add_argument("--keep", action="append", default=[], help="a branch never to touch (repeat)")
    ap.add_argument("--stale-days", type=int, default=30)
    ap.add_argument("--no-fetch", action="store_true")
    ap.add_argument("--plan", help="write the plan as JSON here")
    a = ap.parse_args(argv)
    if not a.no_fetch:
        run("git", "fetch", "--prune", a.remote)
    kind, owner, repo = parse_remote(run("git", "remote", "get-url", a.remote).stdout)
    facts = git_facts(a.remote)
    default = a.default or remote_head(a.remote)
    integration = a.integration or ("dev" if f"{a.remote}/dev" in facts["remote_refs"] else default)
    cfg = {"remote": a.remote, "forge": kind, "integration": integration, "default": default, "keep": a.keep, "stale_days": a.stale_days}
    prs, issues = forge_facts(kind, owner, repo)
    actions = classify(facts, prs, issues, cfg, is_ancestor, datetime.datetime.now().timestamp())
    print(f"# Cleanup of {owner}/{repo} ({kind}; integration {integration}, default {default})\n")
    print(report(actions))
    if a.plan:
        with open(a.plan, "w") as f:
            json.dump({"repo": f"{owner}/{repo}", "forge": kind, "actions": actions}, f, indent=2)
        print(f"plan: {a.plan}")


if __name__ == "__main__":
    sys.exit(main())
