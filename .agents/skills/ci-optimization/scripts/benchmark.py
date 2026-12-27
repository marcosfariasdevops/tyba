#!/usr/bin/env python3
"""Compares a CI before and after a change on the same commits: runs chosen runs again and sets the repeats side by side.

  benchmark.py run FILE NAME=RUN_ID... --change TEXT [--times 3] [--repo OWNER/NAME] [--yes]
                                                  says what the reruns cost; with --yes reruns, waits, prints the table
  benchmark.py show FILE                                                 the table again, no API calls
  benchmark.py compare BEFORE AFTER                                      medians per name, against how far repeats lie apart
  benchmark.py caches FILE                                               the caches saved while the reruns ran

NAME says which usual work the run stands for (small, large, full) and pairs BEFORE with AFTER. A rerun uses the commit and
the workflow file of its run, so AFTER needs runs of the same code with the change on top. FILE is written after every
step: the same command goes on where it stopped. GitHub only, through gh.

A rerun is no measurement when it did not pass, or skipped what the first attempt did. The second happens to a merged pull
request: its diff against the base is empty by then, so every job can skip and the run is still green.
"""

import argparse
import json
import os
import re
import statistics
import subprocess
import sys
import time
from urllib.parse import quote

import timings

POLL = 60
NO_WORK = 0.1
# why: a flaky test fails now and then; a change that breaks something fails more often than that
FAILED_SHIFT = 0.1
SKIPPED_STEPS = 0.5
STEP_FLOOR = 30


def load(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def save(path, data):
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        json.dump(data, f, indent=1)
    os.replace(path + ".tmp", path)


def runner_time(run):
    return sum(timings.worked(j) for j in run["jobs"])


def usable(case):
    """The repeats that measure something. The first attempt is not one: it ran under another load and with other caches."""
    return [r["run"] for r in case["repeats"] if not r["why"]]


def did_not_pass(case):
    """The repeats that failed; one that did other work, or was cancelled, says nothing about the change."""
    return [r["run"] for r in case["repeats"] if r["run"]["conclusion"] in ("failure", "timed_out")]


def usable_runs(path, repo, name=None):
    """(change, name, runs) of one case of a FILE, for the ledger: the usable repeats, and the failed ones, which are counted."""
    data = load(path)
    if data["repo"] != repo:
        raise SystemExit(f"{path} measures {data['repo']}, not {repo}")
    if name is None and len(data["cases"]) == 1:
        name = next(iter(data["cases"]))
    if name not in data["cases"]:
        raise SystemExit(f"{path} has the cases {', '.join(data['cases'])}" + (f", not {name}" if name else ": name one with --case"))
    return data["change"], name, usable(data["cases"][name]) + did_not_pass(data["cases"][name])


def cache_use(run):
    uses = [j["cache"] for j in run["jobs"] if j.get("cache")]
    return sum(u["hit"] for u in uses), sum(u["miss"] for u in uses)


def cache_state(run):
    if any(timings.worked(j) and "cache" not in j for j in run["jobs"]):
        return "unknown"
    hit, miss = cache_use(run)
    return "none" if not hit + miss else "warm" if not miss else "cold" if not hit else f"{hit} of {hit + miss} found"


def steps_run(job, skipped=False):
    """The job's steps that ran, or that were skipped, without the versions of actions and numbered, since names can repeat."""
    names = [re.sub(r"@\S+", "", s["name"]) for s in job["steps"]]
    return [f"{name} #{names[:i].count(name) + 1}" for i, (name, s) in enumerate(zip(names, job["steps"]))
            if (s["conclusion"] == "skipped") == skipped and not name.startswith("Post ")]


def side(runs):
    """What tells whether the repeats before and after a change compare: their caches, and what ran and what was skipped in any
    of them, as [job, step], with an empty step for the job itself."""
    ran, skipped = set(), set()
    for j in (j for r in runs for j in r["jobs"]):
        (skipped if j["conclusion"] == "skipped" else ran).add((j["name"], ""))
        ran |= {(j["name"], s) for s in steps_run(j)}
        skipped |= {(j["name"], s) for s in steps_run(j, skipped=True)}
    return {"caches": sorted({cache_state(r) for r in runs}), "ran": sorted(map(list, ran)), "skipped": sorted(map(list, skipped))}


def fails_more(before, after, job=None):
    """Why the shares of failed runs give no result, or None."""
    return f"{job or 'the run'} failed in {before:.0%} of the runs before and {after:.0%} after" if after - before > FAILED_SHIFT else None


def not_comparable(before, after, may_skip=None):
    """Why two sides do not show what the change did, or None. may_skip is the job whose work the change is meant to skip."""
    if "unknown" in before["caches"] + after["caches"]:
        return "the logs could not all be read, so the state of the caches is not known"
    for when, states in (("before", before["caches"]), ("after", after["caches"])):
        if len(states) > 1:
            return f"the repeats {when} found different caches ({', '.join(states)}): start the case again with a new file"
    if before["caches"] != after["caches"]:
        return f"caches differ: {before['caches'][0]} before, {after['caches'][0]} after; that can weigh more than the change"

    def lost(job, step):
        # why: a matrix or a call of a workflow that is skipped as a whole is listed once, without its variants, jobs and steps
        return [job, step] in after["skipped"] and [job, step] not in before["skipped"] or any(
            not s and (j in (job, timings.family(job)) or job.startswith(j + " / ")) for j, s in after["skipped"])
    jobs = sorted({job for job, step in before["ran"] if lost(job, step) and not (may_skip and may_skip in (job, timings.family(job)))})
    return f"work that ran before is skipped after, in {', '.join(jobs)}" if jobs else None


def did_other_work(first, again):
    """Why again did not do the work of first, or None."""
    now = {j["name"]: j for j in again["jobs"] if j["conclusion"] != "skipped"}
    ran = [j for j in first["jobs"] if timings.worked(j)]
    lost = [j["name"] for j in ran if j["name"] not in now]
    if lost:
        return f"{len(lost)} of {len(ran)} jobs were skipped that ran at first: {', '.join(lost[:4])}{', ...' if len(lost) > 4 else ''}"
    warmer = cache_use(again)[0] > cache_use(first)[0]
    for j in ran:
        # why: a found cache rightly skips the steps that would fill it
        skipped = {s["name"] for s in now[j["name"]]["steps"] if s["conclusion"] == "skipped"}
        gone = sum(timings.worked(s) for s in j["steps"] if s["name"] in skipped)
        if gone >= max(STEP_FLOOR, SKIPPED_STEPS * timings.worked(j)) and not warmer:
            return f"{j['name']} skipped steps that took {timings.fmt(gone)} of its {timings.fmt(timings.worked(j))} at first"
    if runner_time(again) < NO_WORK * runner_time(first):
        return f"it took {timings.fmt(runner_time(again))} of runner time against {timings.fmt(runner_time(first))} at first"
    return None


class Forge:
    def __init__(self, repo, api, text, sleep):
        self.repo, self.api, self.text, self.sleep = repo, api, text, sleep

    def get(self, path):
        return self.api(["gh", "api", f"repos/{self.repo}/{path}"])

    def attempt(self, run_id, number):
        """One attempt as a run of its own, with the cache use of its jobs."""
        r = self.get(f"actions/runs/{run_id}/attempts/{number}")
        run = timings.normal_run(r, timings.github_jobs(self.api, f"repos/{self.repo}/actions/runs/{run_id}/attempts/{number}/jobs"))
        # why: the ledger leaves out runs that were run again, and this one stands for itself
        run.update(attempts=1, created=run["started"] or run["created"])
        # why: running only the failed jobs again lists the others with the times of the attempt before
        run["partial"] = any(j["started"] and j["started"] < run["created"] for j in run["jobs"])
        timings.read_logs(self.text, self.repo, [run])
        return run

    def pull_request(self, r):
        """The number and state of the pull request a run belongs to, or (None, None)."""
        if r.get("event") not in ("pull_request", "pull_request_target"):
            return None, None
        owner = ((r.get("head_repository") or {}).get("owner") or {}).get("login") or self.repo.split("/")[0]
        found = self.get(f"pulls?state=all&head={quote(owner + ':' + r['head_branch'], safe=':')}&per_page=100")
        # why: a branch can have had several; without one still at this commit, the newest comes first
        p = next((p for p in found if p["head"]["sha"] == r["head_sha"]), found[0] if found else None)
        return (p["number"], "merged" if p.get("merged_at") else p["state"]) if p else (None, None)

    def wait_for_quiet(self, pattern):
        """Holds back while a release waits for runners or uses them."""
        while True:
            busy = [r for state in ("queued", "in_progress") for r in self.get(f"actions/runs?status={state}&per_page=100")["workflow_runs"]
                    if r.get("event") == "release" or pattern.lower() in (r.get("path") or "").lower()]
            if not busy:
                return
            print(f"waiting: {timings.workflow_name(busy[0])} (run {busy[0]['id']}) needs the runners", flush=True)
            self.sleep(POLL)

    def wait_for(self, run_id, number):
        while True:
            r = self.get(f"actions/runs/{run_id}")
            if (r.get("run_attempt") or 1) >= number and r["status"] == "completed":
                return
            self.sleep(POLL)


def new_case(forge, run_id):
    r = forge.get(f"actions/runs/{run_id}")
    if r["status"] != "completed":
        raise SystemExit(f"run {run_id} is not finished")
    for number in range(1, (r.get("run_attempt") or 1) + 1):
        first = forge.attempt(run_id, number)
        if first["conclusion"] == "success" and not first["partial"]:
            break
    else:
        raise SystemExit(f"run {run_id} has no whole attempt that passed, so there is nothing to compare its reruns with")
    pr, state = forge.pull_request(r)
    if state in ("merged", "closed"):
        print(f"run {run_id}: pull request #{pr} is {state}. Its diff against the base may be empty now, so its jobs may skip; the "
              "first rerun will show it")
    branch = r.get("head_branch")
    ref = f"refs/pull/{pr}/merge" if pr else None if r["event"].startswith("pull_request") else f"refs/heads/{branch}"
    return {"run": run_id, "ref": ref, "first": first, "repeats": [], "started": None, "stopped": None}


def cmd_run(a, forge, repo):
    data = load(a.file) if os.path.exists(a.file) else {"repo": repo, "change": a.change, "cases": {}}
    if (data["repo"], data["change"]) != (repo, a.change):
        raise SystemExit(f"{a.file} measures {data['repo']}: {data['change']}")
    for name, run_id in a.runs:
        case = data["cases"].get(name)
        if case and case["run"] != run_id:
            raise SystemExit(f"{a.file} already has {name} for run {case['run']}")
        if not case:
            data["cases"][name] = new_case(forge, run_id)
    save(a.file, data)
    chosen = {name: data["cases"][name] for name, _ in a.runs}
    cost = sum(runner_time(c["first"]) * max(0, a.times - len(c["repeats"])) for c in chosen.values() if not c["stopped"])
    print(f"about {cost / 60:.0f} runner minutes to go", flush=True)
    if not a.yes:
        print("nothing was started: give --yes to start the reruns")
        return 0
    # why: one after another, so the repeats do not compete for runners or cancel each other in a concurrency group
    for name, case in chosen.items():
        while len(case["repeats"]) < a.times and not case["stopped"]:
            if not case["started"]:
                forge.wait_for_quiet(a.release)
                before = forge.get(f"actions/runs/{case['run']}").get("run_attempt") or 1
                forge.text(["gh", "run", "rerun", str(case["run"]), "--repo", repo])
                case["started"] = before + 1
                save(a.file, data)
            forge.wait_for(case["run"], case["started"])
            run = forge.attempt(case["run"], case["started"])
            other = did_other_work(case["first"], run) if run["conclusion"] == "success" else None
            why = other or (None if run["conclusion"] == "success" else f"it ended as {run['conclusion']}")
            case["repeats"].append({"attempt": case["started"], "run": run, "why": why})
            # why: the next rerun would skip the same work
            case["started"], case["stopped"] = None, other
            save(a.file, data)
            print(f"{name}: attempt {case['repeats'][-1]['attempt']} " + (f"is not a measurement: {why}" if why
                  else f"took {timings.fmt(timings.wall(run))}"), flush=True)
    print()
    return show(data)


def spread(values):
    return max(values) - min(values)


def show(data):
    """Prints the table; 1 when a case has no repeat to use."""
    code = 0
    for name, case in data["cases"].items():
        print(f"== {name}: {case['first']['workflow']}, run {case['run']}")
        for label, run, why in [("first", case["first"], None)] + [(f"attempt {r['attempt']}", r["run"], r["why"]) for r in case["repeats"]]:
            print(f"  {label}: wall {timings.fmt(timings.wall(run))}, runner time {timings.fmt(runner_time(run))}, caches "
                  f"{cache_state(run)}" + (f"  <- not a measurement: {why}" if why else ""))
        runs = usable(case)
        if runs:
            walls, costs = [timings.wall(r) for r in runs], [runner_time(r) for r in runs]
            print(f"  median of {len(runs)}: wall {timings.fmt(statistics.median(walls))} (repeats {timings.fmt(spread(walls))} apart), "
                  f"runner time {timings.fmt(statistics.median(costs))} ({timings.fmt(spread(costs))} apart)")
        else:
            code = 1
            print("  no measurement" + (": choose a run whose pull request is still open, or one started by a push" if case["stopped"] else ""))
    return code


def cmd_compare(a):
    before, after = load(a.before), load(a.after)
    if (before["repo"], before["change"]) != (after["repo"], after["change"]):
        print(f"the files measure different things: {before['repo']}: {before['change']} against {after['repo']}: {after['change']}", file=sys.stderr)
        return 2
    before, after = before["cases"], after["cases"]
    names = [n for n in before if n in after]
    if not names:
        print("the files share no name", file=sys.stderr)
        return 2
    for name in names:
        x, y = usable(before[name]), usable(after[name])
        bad = [len(did_not_pass(c[name])) for c in (before, after)]
        if any(bad):
            print(f"{name}: failed repeats: {bad[0]} before, {bad[1]} after")
        if len(x) < 2 or len(y) < 2:
            print(f"{name}: no result: {len(x)} usable repeats before and {len(y)} after, need 2 on each side")
            continue
        print(f"{name}: {len(x)} repeats before, {len(y)} after")
        why = fails_more(*(n / (n + len(runs)) for n, runs in zip(bad, (x, y)))) or not_comparable(side(x), side(y))
        if why:
            print(f"  no result: {why}")
        for label, of in (("wall", timings.wall), ("runner time", runner_time)):
            b, c = [of(r) for r in x], [of(r) for r in y]
            saved, noise = statistics.median(b) - statistics.median(c), max(spread(b), spread(c))
            result = (f"no result: {timings.fmt(abs(saved))} of difference, and the repeats lie {timings.fmt(noise)} apart" if abs(saved) <= noise
                      else f"{timings.fmt(abs(saved))} {'less' if saved > 0 else 'more'} (repeats {timings.fmt(noise)} apart)")
            print(f"  {label}: {timings.fmt(statistics.median(b))} -> {timings.fmt(statistics.median(c))}" + ("" if why else f", {result}"))
    return 0


def cmd_caches(a, forge, repo):
    """Lists the caches saved on a case's ref while a repeat ran. Another run may have saved one, so deleting is left to the
    reader."""
    for name, case in load(a.file)["cases"].items():
        windows = [(r["run"]["started"], max((j["completed"] or 0 for j in r["run"]["jobs"]), default=0)) for r in case["repeats"]]
        if not case["ref"] or not windows:
            print(f"{name}: " + ("no reruns" if case["ref"] else "its pull request was not found, so neither are its caches"))
            continue
        saved, page = [], 1
        while True:
            part = forge.get(f"actions/caches?ref={quote(case['ref'], safe='')}&per_page=100&page={page}")["actions_caches"]
            saved += [c for c in part if any(start <= timings.ts(c["created_at"]) <= end for start, end in windows)]
            if len(part) < 100:
                break
            page += 1
        print(f"{name}: {len(saved)} caches saved on {case['ref']} while its reruns ran, {sum(c['size_in_bytes'] for c in saved) / 1e6:.0f} MB")
        for c in saved:
            print(f"  {c['key']}: gh cache delete {c['id']} --repo {repo}")
        if saved:
            print("  a run beside the reruns may have saved one of these: look at the key before you delete it")
    return 0


def named_run(value):
    name, _, run_id = value.partition("=")
    if not name or not run_id.isdigit():
        raise argparse.ArgumentTypeError(f"not NAME=RUN_ID: {value}")
    return name, int(run_id)


def main(argv=None, api=timings.api_runner, text=timings.text_runner, sleep=time.sleep):
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    sub = p.add_subparsers(dest="cmd", required=True)
    r = sub.add_parser("run")
    r.add_argument("file")
    r.add_argument("runs", nargs="+", type=named_run, metavar="NAME=RUN_ID")
    r.add_argument("--times", type=int, default=3)
    r.add_argument("--change", required=True, help="the change that FILE measures, in the same words before and after")
    r.add_argument("--yes", action="store_true", help="start the reruns; without it only their cost is printed")
    r.add_argument("--repo")
    r.add_argument("--release", default="release", help="hold back while a workflow whose file name holds this text is running")
    s = sub.add_parser("show")
    s.add_argument("file")
    c = sub.add_parser("compare")
    c.add_argument("before")
    c.add_argument("after")
    k = sub.add_parser("caches")
    k.add_argument("file")
    a = p.parse_args(argv)
    if a.cmd == "show":
        return show(load(a.file))
    if a.cmd == "compare":
        return cmd_compare(a)
    repo = load(a.file)["repo"] if a.cmd == "caches" else a.repo
    if not repo:
        repo, forge = timings.remote_repo()
        if forge != "github":
            p.error("reruns need GitHub")
    try:
        return (cmd_caches if a.cmd == "caches" else cmd_run)(a, Forge(repo, api, text, sleep), repo)
    except timings.RateLimited as e:
        print(f"stopped: {e}; the same command goes on from here", file=sys.stderr)
        return timings.RATE_LIMITED
    except subprocess.CalledProcessError as e:
        # why: gh says here that a run is too old to run again, or that the token may not
        print((e.stderr or str(e)).strip(), file=sys.stderr)
        return 1


if __name__ == "__main__":
    sys.exit(main())
