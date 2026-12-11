#!/usr/bin/env python3
"""Where a repository's CI spends its time, from the runs it already made.

Reads the last runs of each workflow (gh api on GitHub; tea api on Forgejo/Gitea, job level only, since their API
has no steps) and prints per workflow: wall time, the chain of jobs that set it, every job's and the slowest steps'
durations, steps whose slowest run is far above their usual, the same step much slower in one matrix variant than
another, and the steps that fail. --save keeps the runs as JSON and --load reads them back, so a second look costs
no API calls.

  python3 timings.py [--repo OWNER/NAME] [--forge github|forgejo] [--limit 30] [--workflow NAME] [--branch B]
                     [--event pull_request] [--save FILE | --load FILE]
"""

import argparse
import json
import math
import re
import subprocess
import sys
from collections import defaultdict
from datetime import datetime

# why: a job that starts within this many seconds of another's end is taken to have waited for it
LINK_SLACK = 10
OUTLIER_FACTOR = 3
OUTLIER_FLOOR = 60
TOP_STEPS = 12


def ts(value):
    if not value:
        return None
    return datetime.fromisoformat(value.replace("Z", "+00:00")).timestamp()


def span(start, end):
    if start is None or end is None or end < start:
        return None
    return end - start


def pct(values, p):
    """Nearest-rank percentile of a non-empty list."""
    v = sorted(values)
    return v[max(0, math.ceil(p * len(v)) - 1)]


def fmt(seconds):
    if seconds is None:
        return "-"
    s = int(round(seconds))
    return f"{s // 60}m{s % 60:02d}s" if s >= 60 else f"{s}s"


def family(job_name):
    """A matrix job's name without its variant: 'build (fedora, x86_64)' -> 'build'."""
    return re.sub(r"\s*\(.*\)\s*$", "", job_name)


def api_runner(argv):
    out = subprocess.run(argv, check=True, capture_output=True, text=True).stdout
    return json.loads(out)


def parse_remote(url):
    m = re.match(r"^(?:https?://(?:[^@/]+@)?([^/]+)/|(?:ssh://)?[^@]+@([^:/]+)[:/](?:\d+/)?)([^/]+/[^/]+?)(?:\.git)?/?$", url.strip())
    if not m:
        m_repo = re.search(r"[:/]([^/:]+/[^/]+?)(?:\.git)?$", url)
        return (m_repo.group(1) if m_repo else None), "forgejo"
    host = (m.group(1) or m.group(2)).split(":")[0].lower()
    return m.group(3), ("github" if host == "github.com" else "forgejo")


def remote_repo():
    url = subprocess.run(["git", "remote", "get-url", "origin"], check=True, capture_output=True, text=True).stdout.strip()
    return parse_remote(url)


def workflow_name(run):
    """The workflow's file name: a run's name can be its title (GitHub's dynamic workflows, such as CodeQL's default setup,
    are named after the pull request or the push), which would split one workflow into many."""
    path = run.get("path") or ""
    base = path.split("@")[0].rstrip("/").rsplit("/", 1)[-1]
    if not base:
        return run.get("name")
    return f"{base} (dynamic)" if path.startswith("dynamic/") else base


def github_runs(api, repo, limit, workflow=None, branch=None, event=None):
    query = "".join(f"&{k}={v}" for k, v in (("branch", branch), ("event", event)) if v)
    runs, page = [], 1
    while len(runs) < limit and page <= 10:
        data = api(["gh", "api", f"repos/{repo}/actions/runs?per_page=100&status=completed&page={page}{query}"])
        items = data.get("workflow_runs", [])
        if not items:
            break
        for r in items:
            name = workflow_name(r)
            if workflow and workflow not in (name, r.get("name")):
                continue
            jobs = api(["gh", "api", f"repos/{repo}/actions/runs/{r['id']}/jobs?per_page=100"]).get("jobs", [])
            runs.append({
                "id": r["id"], "workflow": name, "event": r.get("event"), "branch": r.get("head_branch"),
                "conclusion": r.get("conclusion"), "created": ts(r.get("created_at")),
                "jobs": [{
                    "name": j["name"], "started": ts(j.get("started_at")), "completed": ts(j.get("completed_at")),
                    "conclusion": j.get("conclusion"),
                    "steps": [{"name": s["name"], "started": ts(s.get("started_at")), "completed": ts(s.get("completed_at")),
                               "conclusion": s.get("conclusion")} for s in j.get("steps") or []],
                } for j in jobs],
            })
            if len(runs) >= limit:
                break
        page += 1
    return runs


FORGEJO_DONE = {"success", "failure", "cancelled", "skipped"}


def forgejo_runs(api, repo, limit, workflow=None, branch=None, event=None):
    """Forgejo lists jobs (tasks), not runs: they are grouped back into runs by workflow and run number."""
    grouped, page = {}, 1
    while len(grouped) < limit and page <= 20:
        items = api(["tea", "api", f"/repos/{repo}/actions/tasks?limit=50&page={page}"]).get("workflow_runs", [])
        if not items:
            break
        for t in items:
            wf = t.get("workflow_id") or t.get("name")
            if t.get("status") not in FORGEJO_DONE or (workflow and wf != workflow) or (branch and t.get("head_branch") != branch) \
                    or (event and t.get("event") != event):
                continue
            key = (wf, t.get("run_number"))
            run = grouped.setdefault(key, {"id": t.get("run_number"), "workflow": wf, "event": t.get("event"),
                                           "branch": t.get("head_branch"), "conclusion": None, "created": ts(t.get("created_at")),
                                           "jobs": []})
            run["jobs"].append({"name": t.get("name"), "started": ts(t.get("run_started_at")), "completed": ts(t.get("updated_at")),
                                "conclusion": t.get("status"), "steps": []})
            run["created"] = min(x for x in (run["created"], ts(t.get("created_at"))) if x is not None)
        page += 1
    runs = list(grouped.values())[:limit]
    for run in runs:
        states = {j["conclusion"] for j in run["jobs"]}
        run["conclusion"] = next((s for s in ("failure", "cancelled") if s in states), "success")
    return runs


def wall(run):
    ends = [j["completed"] for j in run["jobs"] if j["completed"]]
    starts = [j["started"] for j in run["jobs"] if j["started"]]
    begin = run.get("created") or (min(starts) if starts else None)
    return span(begin, max(ends)) if ends else None


def chain(run):
    """The jobs that set the run's wall time, inferred from timestamps: from the job that ended last, back through the
    job that ended last before it started. A job that started much later than any job ended waited for a runner."""
    jobs = [j for j in run["jobs"] if j["started"] and j["completed"]]
    if not jobs:
        return []
    cur = max(jobs, key=lambda j: j["completed"])
    out = [cur]
    while True:
        before = [j for j in jobs if j not in out and j["completed"] <= cur["started"] + LINK_SLACK]
        if not before:
            break
        cur = max(before, key=lambda j: j["completed"])
        out.append(cur)
    return list(reversed(out))


def summarize(runs):
    """Per workflow: what the report prints, as data."""
    by_wf = defaultdict(list)
    for r in runs:
        by_wf[r["workflow"]].append(r)
    result = {}
    for wf, rs in by_wf.items():
        conclusions = defaultdict(int)
        for r in rs:
            conclusions[r["conclusion"] or "unknown"] += 1
        # why: a cancelled run stopped early and would pull the wall time down
        finished = [r for r in rs if r["conclusion"] in ("success", "failure") and wall(r) is not None]
        walls = [wall(r) for r in finished]
        median_run = sorted(finished, key=wall)[len(finished) // 2] if finished else None
        jobs, steps, failing = defaultdict(list), defaultdict(list), defaultdict(int)
        for r in rs:
            for j in r["jobs"]:
                d = span(j["started"], j["completed"])
                if d is not None and j["conclusion"] != "skipped":
                    jobs[j["name"]].append(d)
                for s in j["steps"]:
                    if s["conclusion"] == "failure":
                        failing[(j["name"], s["name"])] += 1
                    sd = span(s["started"], s["completed"])
                    if sd is not None and s["conclusion"] != "skipped":
                        steps[(j["name"], s["name"])].append(sd)
                if not j["steps"] and j["conclusion"] == "failure":
                    failing[(j["name"], "")] += 1
        job_rows = sorted(({"job": k, "n": len(v), "median": pct(v, .5), "p90": pct(v, .9), "max": max(v), "total": sum(v)}
                           for k, v in jobs.items()), key=lambda x: -x["median"])
        step_rows = sorted(({"job": k[0], "step": k[1], "n": len(v), "median": pct(v, .5), "p90": pct(v, .9), "max": max(v),
                             "total": sum(v)} for k, v in steps.items()), key=lambda x: -x["total"])
        outliers = [s for s in step_rows if s["n"] >= 3 and s["max"] >= OUTLIER_FLOOR and s["max"] >= OUTLIER_FACTOR * max(s["median"], 1)]
        skew = []
        fam = defaultdict(list)
        for s in step_rows:
            fam[(family(s["job"]), s["step"])].append(s)
        for (f, step), variants in fam.items():
            # why: a variant that spends no time on the step does not run it in substance (a check only some targets have)
            variants = [s for s in variants if s["median"] > 0]
            if len(variants) < 2:
                continue
            slow, fast = max(variants, key=lambda s: s["median"]), min(variants, key=lambda s: s["median"])
            if slow["median"] - fast["median"] >= OUTLIER_FLOOR and slow["median"] >= OUTLIER_FACTOR * max(fast["median"], 1):
                skew.append({"family": f, "step": step, "slow": slow["job"], "slow_median": slow["median"], "fast": fast["job"],
                             "fast_median": fast["median"]})
        result[wf] = {
            "runs": len(rs), "conclusions": dict(conclusions),
            "wall_median": pct(walls, .5) if walls else None, "wall_p90": pct(walls, .9) if walls else None,
            "chain": [(j["name"], span(j["started"], j["completed"])) for j in chain(median_run)] if median_run else [],
            "chain_run": median_run["id"] if median_run else None,
            "runner_minutes": sum(x["total"] for x in job_rows) / 60,
            "jobs": job_rows, "steps": step_rows, "outliers": outliers, "skew": skew,
            "failing": sorted(({"job": k[0], "step": k[1], "count": v} for k, v in failing.items()), key=lambda x: -x["count"]),
        }
    return result


def report(summary, out=None):
    w = (out or sys.stdout).write
    for wf, s in sorted(summary.items(), key=lambda kv: -(kv[1]["wall_median"] or 0)):
        concl = ", ".join(f"{k} {v}" for k, v in sorted(s["conclusions"].items()))
        w(f"== {wf}: {s['runs']} runs ({concl}); wall median {fmt(s['wall_median'])}, p90 {fmt(s['wall_p90'])}; "
          f"{s['runner_minutes']:.0f} runner-minutes in all\n")
        if s["chain"]:
            w(f"critical chain (median run {s['chain_run']}): " + " -> ".join(f"{n} {fmt(d)}" for n, d in s["chain"]) + "\n")
        w("jobs:\n")
        for j in s["jobs"]:
            w(f"  {j['job']}: n={j['n']} median {fmt(j['median'])} p90 {fmt(j['p90'])} max {fmt(j['max'])} total {fmt(j['total'])}\n")
        if s["steps"]:
            w("slowest steps (by total time):\n")
            for st in s["steps"][:TOP_STEPS]:
                w(f"  {st['job']} / {st['step']}: n={st['n']} median {fmt(st['median'])} p90 {fmt(st['p90'])} max {fmt(st['max'])} "
                  f"total {fmt(st['total'])}\n")
        for o in s["outliers"]:
            w(f"outlier: {o['job']} / {o['step']}: max {fmt(o['max'])} against a median of {fmt(o['median'])}\n")
        for k in s["skew"]:
            w(f"matrix skew: {k['family']} / {k['step']}: {k['slow']} {fmt(k['slow_median'])} against {k['fast']} "
              f"{fmt(k['fast_median'])}\n")
        for f in s["failing"][:TOP_STEPS]:
            w(f"failing: {f['job']}{' / ' + f['step'] if f['step'] else ''}: {f['count']}x\n")
        w("\n")


def main(argv=None, api=api_runner):
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    p.add_argument("--repo")
    p.add_argument("--forge", choices=["github", "forgejo"])
    p.add_argument("--limit", type=int, default=30)
    p.add_argument("--workflow")
    p.add_argument("--branch")
    p.add_argument("--event")
    p.add_argument("--save")
    p.add_argument("--load")
    a = p.parse_args(argv)
    if a.load:
        with open(a.load, encoding="utf-8") as f:
            runs = json.load(f)
    else:
        repo, forge = a.repo, a.forge
        if not repo or not forge:
            found, guess = remote_repo()
            repo, forge = repo or found, forge or guess
        fetch = github_runs if forge == "github" else forgejo_runs
        runs = fetch(api, repo, a.limit, a.workflow, a.branch, a.event)
        if a.save:
            with open(a.save, "w", encoding="utf-8") as f:
                json.dump(runs, f)
    if not runs:
        print("no finished runs")
        return 1
    report(summarize(runs))
    return 0


if __name__ == "__main__":
    sys.exit(main())
