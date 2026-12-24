#!/usr/bin/env python3
"""Where a repository's CI spends its time, from the runs it already made.

Reads the last runs of each workflow (gh api on GitHub; tea api on Forgejo/Gitea, job level only, since their API
has no steps) and prints per workflow: wall time, the chain of jobs that set it, every job's and the slowest steps'
durations, steps whose slowest run is far above their usual, the same step much slower in one matrix variant than
another, and the steps that fail. --save keeps the runs as JSON and --load reads them back, so a second look costs
no API calls.

  python3 timings.py [--repo OWNER/NAME] [--forge github|forgejo] [--limit 30] [--since TIME] [--until TIME]
                     [--workflow NAME]... [--branch B] [--event pull_request] [--logs] [--save FILE | --load FILE]

--since and --until (ISO 8601, UTC unless it says otherwise) take every run created in that period; --limit then only
applies when given. A --save file that is already there is read first, so only new runs cost calls; when the API's rate
limit is used up, the runs read so far are kept and the script says when it resets. A run that was run again keeps its earlier attempts apart: the tables read the last attempt.
"""

import argparse
import json
import math
import os
import re
import subprocess
import sys
import tempfile
import time
from collections import defaultdict
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone
from urllib.parse import quote

# why: a job that starts within this many seconds of another's end is taken to have waited for it
LINK_SLACK = 10
OUTLIER_FACTOR = 3
OUTLIER_FLOOR = 60
TOP_STEPS = 12
TOP_ROWS = 10
DEFAULT_LIMIT = 30
PARALLEL_CALLS = 8
# why: the exit code for "try again later" (EX_TEMPFAIL)
RATE_LIMITED = 75


def ts(value):
    if not value:
        return None
    return datetime.fromisoformat(value.replace("Z", "+00:00")).timestamp()


def moment(value):
    """A --since or --until value as epoch seconds; a time without a zone is UTC."""
    try:
        t = datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        raise argparse.ArgumentTypeError(f"not an ISO 8601 time: {value}") from None
    return (t if t.tzinfo else t.replace(tzinfo=timezone.utc)).timestamp()


def iso(epoch):
    return datetime.fromtimestamp(epoch, tz=timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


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


class RateLimited(Exception):
    """The forge answers no more calls for now; the message says until when."""


def check(done):
    """Raises for a failed call: RateLimited when the forge refused it for the number of calls."""
    if not done.returncode:
        return
    if not re.search(r"rate limit|HTTP 429", done.stderr or "", re.I):
        done.check_returncode()
    if "secondary" in done.stderr.lower():
        raise RateLimited("the forge refuses calls that come too fast (secondary rate limit); wait a few minutes")
    until = "its reset time is not known"
    # why: this call answers when the limit is used up, and does not count toward it
    asked = subprocess.run(["gh", "api", "rate_limit"], capture_output=True, text=True) if done.args[0] == "gh" else None
    if asked and not asked.returncode:
        reset = json.loads(asked.stdout)["resources"]["core"]["reset"]
        until = f"it resets at {iso(reset)}, in {max(0, math.ceil((reset - time.time()) / 60))} min"
    raise RateLimited(f"the API rate limit is used up; {until}")


def api_runner(argv):
    done = subprocess.run(argv, capture_output=True, text=True)
    check(done)
    return json.loads(done.stdout)


def side_by_side(work, items):
    """work(item) for each item, a few at a time. Once the rate limit answers, no further call is made."""
    refused = []

    def one(item):
        if refused:
            return None
        try:
            return work(item)
        except RateLimited as e:
            refused.append(e)
            return None
    with ThreadPoolExecutor(PARALLEL_CALLS) as pool:
        out = list(pool.map(one, items))
    if refused:
        raise refused[0]
    return out


def text_runner(argv):
    """The output of a call that answers with text, such as a job's log."""
    done = subprocess.run([*argv, "--allow-escape-sequences"], capture_output=True, text=True, errors="replace")
    if done.returncode and "unknown flag" in done.stderr:
        # why: an older gh prints escape sequences without being asked and does not know the flag
        done = subprocess.run(argv, capture_output=True, text=True, errors="replace")
    check(done)
    return done.stdout


ESCAPES = re.compile(r"\x1b\[[0-9;]*[A-Za-z]")
STAMP = re.compile(r"^\W?\d{4}-\d\d-\d\dT[\d:.]+Z ")
CACHE_HIT = re.compile(r"^(Cache restored from key: |Restored .* from cache key)")
CACHE_MISS = re.compile(r"^(?:Cache not found for (?:input )?keys?: ([^,\s]*)|.* cache not found[. ])")
HASH = re.compile(r"[0-9a-f]{12,}")
# why: in this order, since a compile error also ends the test or analysis task that needed the code
FAILURE_KINDS = [(kind, re.compile(pattern)) for kind, pattern in (
    ("compile", r"^e: file://|^> Task \S*:compile\w* FAILED|^error(\[E\d+\]|: could not compile)|error TS\d+: |COMPILATION ERROR"
                r"|\.(java|c|cc|cpp|cxx|h|hpp|m|swift):\d+:(\d+:)? (fatal )?error: "),
    ("static analysis", r"^> Task \S*:\w*(?i:detekt|lint|spotless|checkstyle)\w* FAILED|clippy::|(?i:lint found \d+ error)"
                        r"|^✖ \d+ problems|^Found \d+ errors?( |\.|$)|^would reformat "),
    ("test", r"There were failing tests|^test result: FAILED|^=+ .*\d+ failed|^FAILED \((failures|errors)=|^\s*--- FAIL: "
             r"|^> Task \S*:\w*[tT]est\w* FAILED|^Tests:? .*\d+ failed|\d+ tests failed out of"),
    ("machine or network", r"No space left on device|lost communication with the server|Could not resolve host|Connection (reset|timed out)"
                           r"|OutOfMemoryError|exceeded the maximum execution time"),
)]


def log_lines(log):
    for line in log.splitlines():
        line = STAMP.sub("", line)
        # why: the runner prints a step's script in this colour before it runs it, and a script can name any message
        if not line.startswith("\x1b[36;1m"):
            yield ESCAPES.sub("", line)


def cache_use(log):
    """How many caches the job found and missed, and the missed keys without their hashes; a restore from a fallback key
    counts as found."""
    lines = list(log_lines(log))
    missed = [m for m in (CACHE_MISS.search(x) for x in lines) if m]
    return {"hit": sum(bool(CACHE_HIT.search(x)) for x in lines), "miss": len(missed),
            "missed": [HASH.sub("*", m.group(1) or "?") for m in missed]}


def failure_kind(log):
    lines = list(log_lines(log))
    return next((kind for kind, pattern in FAILURE_KINDS if any(pattern.search(x) for x in lines)), "other")


def read_logs(text, repo, runs):
    """Adds what only the logs say to every job that ran: `cache`, and `kind` when it failed. One call per job; the number
    of logs that could not be read (they expire) comes back. A job whose log was read before is left alone."""
    jobs = [j for r in runs for j in every_job(r) if worked(j) and j.get("id") and "cache" not in j]

    def read(j):
        try:
            log = text(["gh", "api", f"repos/{repo}/actions/jobs/{j['id']}/logs"])
        except subprocess.CalledProcessError:
            return 1
        j["cache"] = cache_use(log)
        if j["conclusion"] == "failure":
            j["kind"] = failure_kind(log)
        return 0
    return sum(side_by_side(read, jobs))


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


def wanted(run, workflow=None, branch=None, event=None, since=None, until=None):
    """Whether a normalised run passes the filters; workflow is a name or a collection of names."""
    names = {workflow} if isinstance(workflow, str) else set(workflow or ())
    created = run.get("created") or 0
    return ((not names or bool(names & {run["workflow"], run.get("title")})) and (not branch or run.get("branch") == branch)
            and (not event or run.get("event") == event) and (since is None or created >= since)
            and (until is None or created <= until))


def github_listing(api, repo, query, since=None, until=None):
    """Finished runs, newest first. One query answers with 1,000 runs at most, so a period with more goes on from the
    oldest run seen."""
    seen = set()
    while True:
        created = ""
        if since is not None or until is not None:
            created = ("&created=" + (f"{iso(since)}..{iso(until)}" if since is not None and until is not None
                                      else f"%3E%3D{iso(since)}" if since is not None else f"%3C%3D{iso(until)}"))
        oldest = None
        for page in range(1, 11):
            items = api(["gh", "api", f"repos/{repo}/actions/runs?per_page=100&status=completed&page={page}{query}{created}"]).get("workflow_runs", [])
            if not items:
                return
            for r in items:
                if r["id"] not in seen:
                    seen.add(r["id"])
                    yield r
            oldest = ts(items[-1]["created_at"])
        if since is None or oldest == until:
            print(f"the listing was cut after {len(seen)} runs, there are older ones: give --since to read a whole period")
            return
        until = oldest


def github_jobs(api, path):
    jobs, page = [], 1
    while True:
        part = api(["gh", "api", f"{path}{'&' if '?' in path else '?'}per_page=100&page={page}"]).get("jobs", [])
        jobs += part
        if len(part) < 100:
            return jobs
        page += 1


def normal_job(j):
    steps = [{"name": s["name"], "started": ts(s.get("started_at")), "completed": ts(s.get("completed_at")),
              "conclusion": s.get("conclusion")} for s in j.get("steps") or []]
    # why: a job cancelled before it got a runner still carries start and end times
    ran = bool(steps) or bool(j.get("runner_id", True))
    unserved = None if ran or j.get("conclusion") == "skipped" else span(ts(j.get("started_at")), ts(j.get("completed_at")))
    return {"id": j.get("id"), "unserved": unserved, "name": j["name"], "attempt": j.get("run_attempt") or 1, "created": ts(j.get("created_at")),
            "started": ts(j.get("started_at")) if ran else None, "completed": ts(j.get("completed_at")) if ran else None,
            "conclusion": j.get("conclusion"), "runner": "+".join(j.get("labels") or []), "steps": steps}


def normal_run(r, jobs):
    """GitHub's run and the jobs of its attempts in the shape the report reads: `jobs` holds the last attempt, `earlier` the
    jobs of the attempts before it."""
    jobs = [normal_job(j) for j in jobs]
    last = max((j["attempt"] for j in jobs), default=1)
    latest, before = [j for j in jobs if j["attempt"] == last], [j for j in jobs if j["attempt"] < last]

    def key(j):
        return j["name"], j["started"], j["completed"]
    # why: running only the failed jobs again lists the others under the new attempt too, with their old times
    ran_before = {}
    for j in sorted(before, key=lambda j: j["attempt"]):
        if j["started"] is not None:
            ran_before.setdefault(key(j), j["attempt"])
    partial = False
    for j in latest:
        if key(j) in ran_before and j["conclusion"] != "skipped":
            j["attempt"], partial = ran_before[key(j)], True
    earlier, seen = [], {key(j) for j in latest}
    for j in before:
        if j["unserved"] or j["started"] is not None and key(j) not in seen:
            seen.add(key(j))
            earlier.append(j)
    return {"id": r["id"], "workflow": workflow_name(r), "title": r.get("name"), "event": r.get("event"),
            "branch": r.get("head_branch"), "sha": r.get("head_sha"), "tree": (r.get("head_commit") or {}).get("tree_id"),
            "conclusion": r.get("conclusion"), "created": ts(r.get("created_at")), "started": ts(r.get("run_started_at")),
            "attempts": last, "partial": partial, "jobs": latest, "earlier": earlier}


def github_runs(api, repo, limit, workflow=None, branch=None, event=None, since=None, until=None, held=None):
    """held maps run ids to runs read before: one with no newer attempt is not read again, and each run read is added."""
    held = {} if held is None else held
    query = "".join(f"&{k}={quote(v, safe='')}" for k, v in (("branch", branch), ("event", event)) if v)
    chosen = []
    for r in github_listing(api, repo, query, since, until):
        if limit is not None and len(chosen) >= limit:
            break
        if wanted({"workflow": workflow_name(r), "title": r.get("name")}, workflow):
            chosen.append(r)

    def read(r):
        if held.get(r["id"], {}).get("attempts") != (r.get("run_attempt") or 1):
            run = normal_run(r, github_jobs(api, f"repos/{repo}/actions/runs/{r['id']}/jobs?filter=all"))
            run["results"] = [api(["gh", "api", f"repos/{repo}/actions/runs/{r['id']}/attempts/{n}"]).get("conclusion")
                              for n in range(1, run["attempts"])] + [run["conclusion"]]
            held[r["id"]] = run
        return held[r["id"]]
    return side_by_side(read, chosen)


FORGEJO_DONE = {"success", "failure", "cancelled", "skipped"}


def forgejo_runs(api, repo, limit, workflow=None, branch=None, event=None, since=None, until=None):
    """Forgejo lists jobs (tasks), not runs: they are grouped back into runs by workflow and run number."""
    grouped, unfinished, page = {}, set(), 1
    while (len(grouped) < limit if limit is not None else True) and (since is not None or page <= 20):
        items = api(["tea", "api", f"/repos/{repo}/actions/tasks?limit=50&page={page}"]).get("workflow_runs", [])
        if not items:
            break
        for t in items:
            wf = t.get("workflow_id") or t.get("name")
            seen = {"workflow": wf, "branch": t.get("head_branch"), "event": t.get("event"), "created": ts(t.get("created_at"))}
            if not wanted(seen, workflow, branch, event, since, until):
                continue
            key = (wf, t.get("run_number"))
            if t.get("status") not in FORGEJO_DONE:
                unfinished.add(key)
                continue
            run = grouped.setdefault(key, {"id": t.get("run_number"), "workflow": wf, "event": t.get("event"),
                                           "branch": t.get("head_branch"), "sha": t.get("head_sha"), "conclusion": None, "created": ts(t.get("created_at")),
                                           "jobs": []})
            run["jobs"].append({"name": t.get("name"), "started": ts(t.get("run_started_at")), "completed": ts(t.get("updated_at")),
                                "conclusion": t.get("status"), "steps": []})
            run["created"] = min(x for x in (run["created"], ts(t.get("created_at"))) if x is not None)
        if since is not None and all((ts(t.get("created_at")) or 0) < since for t in items):
            break
        page += 1
        if since is None and page > 20 and (limit is None or len(grouped) < limit):
            print("the listing was cut after 1000 jobs, there may be older ones: give --since to read a whole period")
    runs = [run for key, run in grouped.items() if key not in unfinished][:limit]
    for run in runs:
        states = {j["conclusion"] for j in run["jobs"]}
        run["conclusion"] = next((s for s in ("failure", "cancelled") if s in states), "success")
    return runs


def wall(run):
    if run.get("partial"):
        # why: only some of its jobs ran again, so neither attempt is the time of a whole run
        return None
    ends = [j["completed"] for j in run["jobs"] if j["completed"]]
    starts = [j["started"] for j in run["jobs"] if j["started"]]
    begin = run.get("started") or run.get("created") or (min(starts) if starts else None)
    return span(begin, max(ends)) if ends else None


def worked(j):
    """The seconds a job held a runner; a skipped job held none."""
    return 0 if j["conclusion"] == "skipped" else span(j["started"], j["completed"]) or 0


def every_job(run):
    return run["jobs"] + run.get("earlier", [])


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
            "runner_minutes": sum(worked(j) for r in rs for j in every_job(r)) / 60,
            "rerun_minutes": sum(worked(j) for r in rs for j in every_job(r) if j.get("attempt", 1) > 1) / 60,
            "jobs": job_rows, "steps": step_rows, "outliers": outliers, "skew": skew,
            "failing": sorted(({"job": k[0], "step": k[1], "count": v} for k, v in failing.items()), key=lambda x: -x["count"]),
        }
    return result


def job_key(run, j):
    """What makes two jobs the same work on one tree: the name (a called workflow's job is 'caller / name') and the
    steps that ran: a job that passed because it had nothing to do did not do the work."""
    steps = tuple(s["name"] for s in j["steps"] if s["conclusion"] != "skipped" and not s["name"].startswith("Post "))
    return (j["name"].rsplit(" / ", 1)[-1], steps) if steps else (run["workflow"], j["name"])


def repeated_work(runs):
    """Per tree, the jobs that ran although the same job had already passed on that tree."""
    by_tree = defaultdict(list)
    for r in runs:
        tree = r.get("tree") or r.get("sha")
        if tree:
            by_tree[tree].append(r)
    out = []
    for tree, rs in by_tree.items():
        passed, seconds, again = {}, 0, defaultdict(int)
        for r, j in sorted(((r, j) for r in rs for j in every_job(r) if worked(j)), key=lambda rj: rj[1]["started"]):
            k = job_key(r, j)
            if k in passed and passed[k] <= j["started"]:
                seconds += worked(j)
                again[(r["workflow"], r.get("event"), r.get("branch"))] += 1
            elif j["conclusion"] == "success":
                passed.setdefault(k, j["completed"])
        if seconds:
            out.append({"tree": tree, "minutes": seconds / 60, "builds": len(rs),
                        "again": [{"workflow": w, "event": e, "branch": b, "jobs": n} for (w, e, b), n in again.items()]})
    return sorted(out, key=lambda x: -x["minutes"])


def waste(runs):
    """Where the runner minutes of the runs went, as data: by result, reruns, work done twice, waiting for a runner."""
    def tally():
        return defaultdict(lambda: {"builds": 0, "minutes": 0})
    results, workflows, branches = tally(), defaultdict(tally), defaultdict(tally)
    queue, reruns = defaultdict(list), {"builds": 0, "minutes": 0}
    for r in runs:
        ended = r.get("results") or [r["conclusion"]]
        for t in (results, workflows[r["workflow"]], branches[r.get("branch") or "-"]):
            t[r["conclusion"] or "unknown"]["builds"] += 1
            for j in every_job(r):
                # why: a failed attempt used its minutes on a failure, whatever a rerun made of the build
                t[ended[min(j.get("attempt", 1), len(ended)) - 1] or "unknown"]["minutes"] += worked(j) / 60
        if r.get("attempts", 1) > 1:
            reruns["builds"] += 1
            reruns["minutes"] += sum(worked(j) for j in every_job(r) if j.get("attempt", 1) > 1) / 60
        for j in every_job(r):
            waited = span(j.get("created"), j["started"])
            if waited is not None and j["conclusion"] != "skipped":
                queue[j.get("runner") or "-"].append(waited)

    def lost(t):
        return sum(v["minutes"] for k, v in t.items() if k != "success")
    unserved = [j["unserved"] for r in runs for j in every_job(r) if j.get("unserved")]
    return {
        "unserved": {"jobs": len(unserved), "minutes": sum(unserved) / 60},
        "builds": len(runs), "minutes": sum(v["minutes"] for v in results.values()), "results": dict(results), "reruns": reruns,
        "workflows": sorted(((k, dict(v)) for k, v in workflows.items()), key=lambda kv: -sum(x["minutes"] for x in kv[1].values())),
        "branches": sorted(((k, dict(v)) for k, v in branches.items() if lost(v)), key=lambda kv: -lost(kv[1])),
        "repeated": repeated_work(runs),
        "queue": sorted(({"runner": k, "n": len(v), "median": pct(v, .5), "p90": pct(v, .9)} for k, v in queue.items()),
                        key=lambda x: -x["p90"]),
    }


def log_findings(runs):
    """What --logs added, as data: cache misses per job against its time, and failures by kind."""
    keys = defaultdict(lambda: defaultdict(int))
    caches, kinds = defaultdict(lambda: ([], [])), defaultdict(lambda: {"count": 0, "minutes": 0, "jobs": defaultdict(int)})
    for j in (j for r in runs for j in every_job(r)):
        use = j.get("cache")
        if use and use["hit"] + use["miss"] and j["conclusion"] == "success":
            caches[j["name"]][bool(use["miss"])].append(worked(j))
            for name in use["missed"]:
                keys[j["name"]][name] += 1
        if j.get("kind"):
            k = kinds[j["kind"]]
            k["count"] += 1
            k["minutes"] += worked(j) / 60
            k["jobs"][j["name"]] += 1
    return {
        "caches": sorted(({"job": n, "n": len(found) + len(missed), "missed": len(missed), "with_miss": pct(missed, .5), "keys": dict(keys[n]),
                           "all_found": pct(found, .5) if found else None} for n, (found, missed) in caches.items() if missed),
                         key=lambda x: -x["missed"]),
        "kinds": sorted(({"kind": k, **v, "jobs": dict(v["jobs"])} for k, v in kinds.items()), key=lambda x: -x["minutes"]),
    }


def report_logs(s, out=None):
    w = (out or sys.stdout).write
    if s["caches"]:
        w("cache misses (jobs that passed; the median time with a miss against with every cache found):\n")
        for c in s["caches"]:
            missed = ", ".join(f"{k} {n}x" for k, n in sorted(c["keys"].items(), key=lambda kv: -kv[1])[:4])
            w(f"  {c['job']}: {c['missed']} of {c['n']} missed one, {fmt(c['with_miss'])} against {fmt(c['all_found'])} ({missed})\n")
    if s["kinds"]:
        w("failures by kind (a compile or static analysis error in a long job is one a shorter job could have found first; other: no\n"
          "message known here, such as a job that only reports that another failed):\n")
        for k in s["kinds"]:
            jobs = ", ".join(f"{n} {c}x" for n, c in sorted(k["jobs"].items(), key=lambda kv: -kv[1]))
            w(f"  {k['kind']}: {k['count']}x, {k['minutes']:.0f} min: {jobs}\n")


def report_waste(s, out=None):
    w = (out or sys.stdout).write

    def results(t):
        return ", ".join(f"{k} {v['builds']} ({v['minutes']:.0f} min)" for k, v in sorted(t.items(), key=lambda kv: -kv[1]["minutes"]))
    w(f"== waste: {s['builds']} builds, {s['minutes']:.0f} runner minutes\n")
    w(f"by result (a build under its last attempt, minutes under the attempt that used them): {results(s['results'])}\n")
    if s["reruns"]["builds"]:
        w(f"reruns: {s['reruns']['builds']} builds run again, {s['reruns']['minutes']:.0f} min in the attempts after the first\n")
    if s["unserved"]["jobs"]:
        w(f"not counted: {s['unserved']['jobs']} jobs ended before they got a runner, after {s['unserved']['minutes']:.0f} min of waiting\n")
    w("by workflow:\n")
    for name, t in s["workflows"]:
        w(f"  {name}: {results(t)}\n")
    if s["branches"]:
        w("branches that lost the most to builds that did not pass:\n")
        for name, t in s["branches"][:TOP_ROWS]:
            w(f"  {name}: {results(t)}\n")
    if s["repeated"]:
        w(f"same tree again: {sum(x['minutes'] for x in s['repeated']):.0f} min in jobs that had already passed on the same tree, over "
          f"{len(s['repeated'])} trees (a pull request's build also holds its base, so check that the base stood still)\n")
        for x in s["repeated"][:TOP_ROWS]:
            again = "; ".join(f"{a['jobs']} jobs of {a['workflow']} ({a['event']}, {a['branch']})" for a in x["again"])
            w(f"  {x['tree'][:10]}: {x['minutes']:.0f} min, {x['builds']} builds; again: {again}\n")
    if s["queue"]:
        w("waiting for a runner:\n")
        for q in s["queue"]:
            w(f"  {q['runner']}: n={q['n']} median {fmt(q['median'])} p90 {fmt(q['p90'])}\n")


def report(summary, out=None):
    w = (out or sys.stdout).write
    for wf, s in sorted(summary.items(), key=lambda kv: -(kv[1]["wall_median"] or 0)):
        concl = ", ".join(f"{k} {v}" for k, v in sorted(s["conclusions"].items()))
        w(f"== {wf}: {s['runs']} runs ({concl}); wall median {fmt(s['wall_median'])}, p90 {fmt(s['wall_p90'])}; "
          f"{s['runner_minutes']:.0f} runner-minutes in all"
          + (f", {s['rerun_minutes']:.0f} of them in reruns" if s["rerun_minutes"] else "") + "\n")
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


def keep(held, path):
    """Saves the runs read before the rate limit answered, and says how to go on."""
    if not held:
        return
    if not path:
        handle, path = tempfile.mkstemp(prefix="ci-runs-", suffix=".json")
        os.close(handle)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(list(held.values()), f)
    print(f"kept {len(held)} runs in {path}: the same command with --save {path} reads only the rest", file=sys.stderr)


def main(argv=None, api=api_runner, text=text_runner):
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    p.add_argument("--repo")
    p.add_argument("--forge", choices=["github", "forgejo"])
    p.add_argument("--limit", type=int, help=f"runs to read; {DEFAULT_LIMIT} unless --since or --until is given")
    p.add_argument("--since", type=moment)
    p.add_argument("--until", type=moment)
    p.add_argument("--workflow", action="append", help="may be given more than once")
    p.add_argument("--branch")
    p.add_argument("--event")
    p.add_argument("--logs", action="store_true", help="read each job's log for cache misses and kinds of failure: one call per job (GitHub)")
    p.add_argument("--save")
    p.add_argument("--load")
    a = p.parse_args(argv)
    if a.logs and a.load:
        p.error("--logs reads from the forge: give it with --save, and --load has its findings")
    if a.load:
        with open(a.load, encoding="utf-8") as f:
            runs = [r for r in json.load(f) if wanted(r, a.workflow, a.branch, a.event, a.since, a.until)][:a.limit]
    else:
        repo, forge = a.repo, a.forge
        if not repo or not forge:
            found, guess = remote_repo()
            repo, forge = repo or found, forge or guess
        if a.logs and forge != "github":
            p.error("--logs needs GitHub")
        held = {}
        if forge == "github" and a.save and os.path.exists(a.save) and os.path.getsize(a.save):
            with open(a.save, encoding="utf-8") as f:
                held = {r["id"]: r for r in json.load(f)}
        limit = a.limit if a.limit or a.since or a.until else DEFAULT_LIMIT
        filters = (a.workflow, a.branch, a.event, a.since, a.until)
        try:
            runs = github_runs(api, repo, limit, *filters, held) if forge == "github" else forgejo_runs(api, repo, limit, *filters)
            unread = read_logs(text, repo, runs) if a.logs else 0
        except RateLimited as e:
            print(f"stopped: {e}", file=sys.stderr)
            keep(held, a.save)
            return RATE_LIMITED
        if unread:
            print(f"{unread} logs could not be read (expired, or no access)", file=sys.stderr)
        if a.save:
            with open(a.save, "w", encoding="utf-8") as f:
                json.dump(runs, f)
    if not runs:
        print("no finished runs")
        return 1
    report(summarize(runs))
    report_waste(waste(runs))
    report_logs(log_findings(runs))
    return 0


if __name__ == "__main__":
    sys.exit(main())
