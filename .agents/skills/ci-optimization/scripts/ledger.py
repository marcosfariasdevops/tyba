#!/usr/bin/env python3
"""The skill's memory of its own fixes: a baseline when a fix is proposed, a verdict once it has landed.

  ledger.py record --rule IMG-01 --workflow release.yml [--job JOB] [--step STEP] [--expect SECONDS]
                   [--metric time|runner] [--pr N] [--ref TEXT] [--event E] [--branch B] [--min-runs 5]
                   (--change TEXT [--load runs.json] | --benchmark FILE [--case NAME])
  ledger.py link ID (--pr N | --landed ISO-TIME)    the change's pull request, or when it landed
  ledger.py verify [ID] [--min-runs N] [--load runs.json]  verdicts for this repository's pending entries
  ledger.py verify ID --benchmark FILE                the verdict for one entry recorded with --benchmark
  ledger.py note ID TEXT                              a lesson learned from the entry
  ledger.py retract ID --because TEXT                 takes a verdict back or closes an entry; stats leaves it out
  ledger.py list [--all]                              this repository's entries (--all: every repository)
  ledger.py stats [--json]                            per rule: verdicts and the seconds actually saved
  ledger.py import PATH                               this repository's entries from another ledger file

A verdict compares the medians of passed runs that did the same work: the same event, jobs and steps ran. It is inconclusive,
with the reason, when too few did or more of them fail. With --metric runner, for a change that skips work, verify prints the
runner time per run with skipped work as zero, and only a benchmark can give a verdict.

The ledger is a JSON-lines file in the repository it measures (.ci-optimization/ledger.jsonl at the top level of the
checkout; CI_OPT_LEDGER overrides it), committed, so everyone who clones the repository has its fixes and verdicts.
--repo and --forge work as in timings.py and default to the origin remote.
"""

import argparse
import hashlib
import json
import os
import statistics
import subprocess
import sys
import time
from collections import defaultdict
from datetime import datetime, timezone

import benchmark
import timings

# why: CI times are noisy (runner variance, cold caches); a change counts only when it moves the median past this
VERDICTS = ("confirmed", "no-effect", "regressed")
REL_THRESHOLD = 0.10
ABS_THRESHOLD = 15
DEFAULT_MIN_RUNS = 5
BENCHMARK_MIN_RUNS = 3
FETCH_LIMIT = 50
LEVELS = ("step", "job", "wall")
FINISHED = ("success", "failure", "timed_out")


LEDGER = os.path.join(".ci-optimization", "ledger.jsonl")


def ledger_path():
    if os.environ.get("CI_OPT_LEDGER"):
        return os.environ["CI_OPT_LEDGER"]
    top = subprocess.run(["git", "rev-parse", "--show-toplevel"], capture_output=True, text=True)
    return os.path.join(top.stdout.strip() if top.returncode == 0 else os.getcwd(), LEDGER)


def load():
    path = ledger_path()
    if not os.path.exists(path):
        return []
    with open(path, encoding="utf-8") as f:
        return [json.loads(line) for line in f if line.strip()]


def save(entries):
    path = ledger_path()
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        for e in entries:
            f.write(json.dumps(e, sort_keys=True) + "\n")
    os.replace(tmp, path)


def iso(epoch):
    return datetime.fromtimestamp(epoch, tz=timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def stat(values):
    """Over one duration per run."""
    if not values:
        return None
    return {"median": timings.pct(values, .5), "p90": timings.pct(values, .9), "n": len(values), "spread": max(values) - min(values)}


def targets(run, job, exact):
    """The run's jobs that are the job, or, with no exact match in any run, its matrix family. A matrix job skipped as a
    whole is listed once, without its variant."""
    same = [j for j in run["jobs"] if timings.family(j["name"]) == timings.family(job)]
    if not exact:
        return [j for j in same if timings.family(j["name"]) == job]
    return [j for j in same if j["name"] == job or j["conclusion"] == "skipped" and "(" not in j["name"]]


def seconds(items):
    """The mean duration of what passed, or None. The variants of a matrix count as one duration per run, so that their
    distance from each other is not taken for noise, nor one of them for all."""
    took = [d for d in (timings.span(x["started"], x["completed"]) for x in items if x["conclusion"] == "success") if d is not None]
    return sum(took) / len(took) if took else None


def steps_of(jobs, step):
    """The step in jobs; a job that was skipped as a whole skipped it too, and lists no steps."""
    return [s for j in jobs for s in (j["steps"] if j["conclusion"] != "skipped" else [dict(j, name=step)]) if s["name"] == step]


def runner_time(runs, job, step, exact):
    """What a run costs in runner seconds, as means with skipped work as zero: the target's and the whole run's."""
    costs = []
    for r in runs:
        whole = sum(timings.worked(j) for j in r["jobs"])
        jobs = targets(r, job, exact) if job else []
        items = steps_of(jobs, step) if step else jobs
        if not job:
            costs.append((whole, whole))
        elif items and all(x["conclusion"] in ("success", "skipped") for x in items):
            costs.append((sum(timings.worked(x) for x in items), whole))
    if not costs:
        return None
    mine = [c for c, _ in costs]
    return {"n": len(costs), "target": round(sum(mine) / len(costs), 1), "run": round(sum(w for _, w in costs) / len(costs), 1),
            "spread": max(mine) - min(mine)}


def work_of(run, job, step):
    """What the run did: its event, the jobs that ran, and the steps that ran in the measured job, or in every job for the wall
    time. Two runs with the same answer had the same work to do."""
    ran = [j for j in run["jobs"] if j["conclusion"] != "skipped"]
    scope = [j for j in ran if not job or job in (j["name"], timings.family(j["name"]))]
    done = [run.get("event"), sorted(j["name"] for j in ran), sorted([j["name"], s] for j in scope for s in benchmark.steps_run(j))]
    return hashlib.sha256(json.dumps(done).encode()).hexdigest()[:16]


def measure(runs, workflow, job=None, step=None, like=None, repeats=False):
    """What a baseline or a verdict holds: per level the {median, p90, n} of the passed runs that did one kind of work, or None.
    That is the kind of like, an earlier measure, or without it the kind on which the target spent the most time, since the
    most common one can be the runs with nothing to do; all of them for the repeats of a benchmark. A job name that matches
    no job exactly matches the jobs of that matrix family. Runs that were run again are left out: a rerun can skip every job or carry jobs over."""
    runs = [r for r in runs if r["workflow"] == workflow and r["conclusion"] in FINISHED and r.get("attempts", 1) == 1]
    exact = any(j["name"] == job for r in runs for j in r["jobs"])
    failed, passed = [], []
    for r in runs:
        if any(j["conclusion"] in FINISHED[1:] for j in targets(r, job, exact)) if job else r["conclusion"] != "success":
            failed.append(r)
        elif r["conclusion"] == "success":
            passed.append(r)

    def parts(r, level):
        jobs = targets(r, job, exact) if job else []
        return steps_of(jobs, step) if level == "step" else jobs

    def took(r, level):
        return timings.wall(r) if level == "wall" else seconds(parts(r, level))
    out = {"runner": runner_time(passed, job, step, exact), "passed": len(passed)}
    if repeats:
        out["side"] = benchmark.side(passed)
    else:
        kinds = defaultdict(list)
        for r in passed:
            kinds[work_of(r, job, step)].append(r)
        target = "step" if step else "job" if job else "wall"

        def time_on(kind):
            times = [took(r, target) for r in kinds[kind]]
            return any(t is not None for t in times), sum(t or 0 for t in times)
        out["work"] = like["work"] if like else max(kinds, key=time_on, default=None)
        passed = kinds.get(out["work"], [])
        out["event"] = like["event"] if like else passed[0].get("event") if passed else None
        # why: a failed run cannot be matched by its steps, but the failures of another event say nothing about this kind
        failed = [r for r in failed if r.get("event") == out["event"]]
        out["jobs"] = sorted(j["name"] for j in passed[0]["jobs"] if j["conclusion"] != "skipped") if passed else []
    # why: against all runs, those with nothing to do would hide the failures
    out["failed"] = round(len(failed) / (len(failed) + len(passed)), 3) if failed else 0
    ran = [j for r in passed for j in parts(r, "job") if j["conclusion"] != "skipped"]
    out["variants"] = {"job": sorted({j["name"] for j in ran}), "step": sorted({j["name"] for j in ran if seconds(steps_of([j], step)) is not None})}
    for level in LEVELS:
        out[level] = stat([t for t in (took(r, level) for r in passed) if t is not None])
    return out


def resolve(a):
    repo, forge = a.repo, a.forge
    if not repo or not forge:
        found, guess = timings.remote_repo()
        repo, forge = repo or found, forge or guess
    return repo, forge


def fetch_runs(api, repo, forge, workflow, branch, event, load_file=None):
    if load_file:
        with open(load_file, encoding="utf-8") as f:
            return [r for r in json.load(f) if timings.wanted(r, workflow, branch, event)]
    fetch = timings.github_runs if forge == "github" else timings.forgejo_runs
    return fetch(api, repo, FETCH_LIMIT, workflow, branch, event)


def merged_at(api, repo, forge, pr):
    """When the pull request merged, as epoch seconds, or None while it is open."""
    if forge == "github":
        data = api(["gh", "pr", "view", str(pr), "--repo", repo, "--json", "mergedAt"])
        return timings.ts(data.get("mergedAt"))
    data = api(["tea", "api", f"/repos/{repo}/pulls/{pr}"])
    return timings.ts(data.get("merged_at"))


def judge(entry, after, min_runs):
    """(status, level, saved, why): the verdict from the first level both sides measured, or inconclusive with the reason."""
    before, repeats, by_runner = entry["before"], bool(entry.get("benchmark")), entry.get("metric") == "runner"
    if not repeats and not before.get("work"):
        return "inconclusive", None, None, ("the baseline of an older version does not say what work its runs did or how many failed: "
                                            "record it again, or compare the same commits with benchmark.py")
    # why: a step the change removed is judged by its job, and a job it split by the wall time
    levels = [x for x in (("runner",) if by_runner else LEVELS) if before.get(x)]
    level = next((x for x in levels if after.get(x)), levels[0])
    b, a = before[level], after.get(level) or {"n": 0}
    why = benchmark.fails_more(before["failed"], after["failed"], entry["job"])
    if not why and by_runner and not repeats:
        why = ("the usual runs do not show whether the change or their own work made them skip; compare the same commits with benchmark.py, or "
               "write what you found with ledger.py note" + (f". {change_text(before, after, level)}" if a["n"] else ""))
    if not why and min(b["n"], a["n"]) < min_runs:
        why = f"too few runs that did the same work: {b['n']} before and {a['n']} after, need {min_runs}"
        if after["passed"] and not a["n"] and not repeats:
            why += (f". {after['passed']} passed after and none matches: a step was probably changed, or has no name and is called after its "
                    "command, which changed. Compare the same commits with benchmark.py")
    if not why and repeats:
        why = benchmark.not_comparable(before["side"], after["side"], entry["job"] if by_runner else None)
    if not why and level in ("step", "job") and before["variants"][level] != after["variants"][level]:
        why = (f"{entry['job']} ran as {', '.join(before['variants'][level])} before and as {', '.join(after['variants'][level])} after, so its times "
               "do not compare: record the wall time, without --job")
    if why:
        return "inconclusive", level, None, why
    value = "target" if by_runner else "median"
    saved = b[value] - a[value]
    # why: repeats of one commit differ by chance alone, so a difference they reach by themselves is no effect
    threshold = max(REL_THRESHOLD * b[value], ABS_THRESHOLD, *([b["spread"], a["spread"]] if repeats else []))
    return "confirmed" if saved >= threshold else "regressed" if -saved >= threshold else "no-effect", level, saved, None


def change_text(before, after, level):
    """The before and after numbers behind a verdict, with the runner time per run beside a time."""
    x, y = before[level], after[level]
    if level == "runner":
        text = f"{timings.fmt(x['target'])} -> {timings.fmt(y['target'])} of runner time per run, skipped work as zero ({y['n']} runs after)"
    else:
        text = (f"{level} median {timings.fmt(x['median'])} -> {timings.fmt(y['median'])}, p90 {timings.fmt(x['p90'])} -> "
                f"{timings.fmt(y['p90'])} ({y['n']} runs after)")
    b, a = before.get("runner"), after.get("runner")
    return text + (f"; whole run {timings.fmt(b['run'])} -> {timings.fmt(a['run'])} of runner time" if b and a else "")


def cmd_record(a, api, entries):
    repo, forge = resolve(a)
    case = None
    if a.benchmark:
        a.change, case, runs = benchmark.usable_runs(a.benchmark, repo, a.case)
        if all(r["conclusion"] != "success" for r in runs):
            print(f"{a.benchmark}: {case} has no repeat that measured something", file=sys.stderr)
            return 2
    else:
        runs = fetch_runs(api, repo, forge, a.workflow, a.branch, a.event, a.load)
    before = measure(runs, a.workflow, a.job, a.step, repeats=bool(case))
    target = "step" if a.step else "job" if a.job else "wall"
    if not before[target] or a.metric == "runner" and not before["runner"]:
        print(f"no {target} measured for {a.workflow} / {a.job or '-'} / {a.step or '-'}: check the names with timings.py", file=sys.stderr)
        return 2
    entry = {
        "id": max((e["id"] for e in entries), default=0) + 1, "repo": repo, "forge": forge, "rule": a.rule,
        "workflow": a.workflow, "job": a.job, "step": a.step, "event": a.event, "branch": a.branch, "change": a.change,
        "metric": a.metric, "expect": a.expect, "pr": a.pr, "ref": a.ref, "min_runs": a.min_runs or (BENCHMARK_MIN_RUNS if case else DEFAULT_MIN_RUNS),
        "benchmark": case, "recorded": iso(time.time()),
        "before": before, "status": "pending", "landed": None, "after": None, "level": None, "saved": None, "notes": [],
    }
    entries.append(entry)
    save(entries)
    b = before[target]
    print(f"#{entry['id']} {a.rule} {a.workflow} / {a.job or '-'} / {a.step or '-'}: baseline {target} median "
          f"{timings.fmt(b['median'])} p90 {timings.fmt(b['p90'])} over {b['n']} runs"
          + (f", {timings.fmt(before['runner']['run'])} of runner time per run" if before["runner"] else ""))
    if not case:
        jobs = before["jobs"]
        print(f"measured on {b['n']} of {before['passed']} passed runs, those with the same work and the most time on the target; the jobs that "
              f"ran in them: {', '.join(jobs[:8])}{', ...' if len(jobs) > 8 else ''}")
    if b["n"] < entry["min_runs"] and a.metric == "time":
        print(f"a verdict needs {entry['min_runs']} runs that did the same work: record from more runs, or compare the same commits")
    return 0


def find(entries, ident):
    for e in entries:
        if e["id"] == ident:
            return e
    raise SystemExit(f"no ledger entry #{ident}")


def cmd_link(a, api, entries):
    e = find(entries, a.id)
    if a.pr:
        e["pr"] = a.pr
    if a.landed:
        e["landed"] = iso(timings.ts(a.landed))
    save(entries)
    print(f"#{e['id']}: pr {e['pr'] or '-'}, landed {e['landed'] or '-'}")
    return 0


def give_verdict(e, runs, min_runs):
    after = measure(runs, e["workflow"], e["job"], e["step"], e["before"] if e["before"].get("work") else None, bool(e.get("benchmark")))
    status, level, saved, why = judge(e, after, min_runs or e.get("min_runs") or DEFAULT_MIN_RUNS)
    e.update({"status": status, "level": level, "saved": saved, "why": why, "after": after, "verified": iso(time.time())})
    print(f"#{e['id']} {e['rule']} {e['workflow']} / {e['job'] or '-'} / {e['step'] or '-'}: {status}: "
          f"{why or change_text(e['before'], after, level)}")


def cmd_verify(a, api, entries):
    repo, forge = resolve(a)
    pending = [e for e in entries if e["repo"] == repo and e["status"] in ("pending", "inconclusive")]
    if a.id:
        pending = [e for e in pending if e["id"] == a.id]
    if not pending:
        print(f"nothing pending for {repo}")
        return 0
    if a.benchmark:
        e = pending[0]
        if not e.get("benchmark"):
            raise SystemExit(f"#{e['id']} was not recorded with --benchmark")
        change, _, runs = benchmark.usable_runs(a.benchmark, repo, e["benchmark"])
        if change != e["change"]:
            raise SystemExit(f"{a.benchmark} measures another change: {change}")
        # why: the repeats carry the change whether or not it has landed
        give_verdict(e, runs, a.min_runs)
        save(entries)
        return 0
    cache = {}
    for e in pending:
        if e.get("benchmark"):
            print(f"#{e['id']} {e['rule']}: its baseline is the benchmark case {e['benchmark']}: ledger.py verify {e['id']} --benchmark FILE")
            continue
        landed = timings.ts(e["landed"]) if e["landed"] else None
        if landed is None and e["pr"]:
            landed = merged_at(api, repo, forge, e["pr"])
            if landed is not None:
                e["landed"] = iso(landed)
        if landed is None:
            print(f"#{e['id']} {e['rule']}: not landed yet ({'pr ' + str(e['pr']) if e['pr'] else 'no pr: ledger.py link'})")
            continue
        key = (e["workflow"], e["branch"], e["event"])
        if key not in cache:
            cache[key] = fetch_runs(api, repo, forge, *key, a.load)
        after_runs = [r for r in cache[key] if (r.get("created") or 0) >= landed]
        give_verdict(e, after_runs, a.min_runs)
    save(entries)
    return 0


def cmd_note(a, api, entries):
    e = find(entries, a.id)
    e["notes"].append(a.text)
    save(entries)
    print(f"#{e['id']}: {len(e['notes'])} note(s)")
    return 0


def cmd_list(a, api, entries):
    repo = None if a.all else resolve(a)[0]
    shown = [e for e in entries if repo is None or e["repo"] == repo]
    if not shown:
        print("no entries")
    for e in shown:
        saved = f", saved {timings.fmt(e['saved'])}" if e.get("saved") is not None and e["status"] == "confirmed" else ""
        print(f"#{e['id']} [{e['status']}] {e['rule']} {e['repo']} {e['workflow']} / {e['job'] or '-'} / {e['step'] or '-'}"
              f"{saved}: {e['change']}")
        if e.get("retracted"):
            print(f"    {e['retracted']['verdict']} taken back: {e['retracted']['because']}")
        for n in e["notes"]:
            print(f"    note: {n}")
    return 0


def cmd_retract(a, api, entries):
    e = find(entries, a.id)
    if e["status"] == "retracted":
        print(f"#{e['id']} was taken back before", file=sys.stderr)
        return 2
    e["retracted"] = {"verdict": e["status"], "because": a.because, "at": iso(time.time())}
    e["status"] = "retracted"
    save(entries)
    print(f"#{e['id']}: {e['retracted']['verdict']} taken back")
    return 0


def rule_stats(entries):
    """Per rule: how its verdicts fell and what the confirmed ones saved, waiting time apart from runner time."""
    out = {}
    for e in entries:
        if e["status"] == "retracted":
            continue
        s = out.setdefault(e["rule"], {"confirmed": 0, "no-effect": 0, "regressed": 0, "pending": 0, "saved": [], "runner": []})
        status = e["status"] if e["status"] in VERDICTS else "pending"
        s[status] += 1
        if status == "confirmed" and e.get("saved") is not None:
            s["runner" if e.get("level") == "runner" else "saved"].append(e["saved"])
    for s in out.values():
        s["median_saved"] = statistics.median(s["saved"]) if s["saved"] else None
        s["flag"] = s["no-effect"] + s["regressed"] >= 2 and s["no-effect"] + s["regressed"] > s["confirmed"]
        s["median_saved_runner"] = statistics.median(s["runner"]) if s["runner"] else None
        del s["saved"], s["runner"]
    return out


def cmd_stats(a, api, entries):
    stats = rule_stats(entries)
    if a.json:
        print(json.dumps(stats, sort_keys=True))
        return 0
    if not stats:
        print("no entries")
    for rule, s in sorted(stats.items()):
        flag = "  <- failed more often than it worked" if s["flag"] else ""
        print(f"{rule}: confirmed {s['confirmed']}, no-effect {s['no-effect']}, regressed {s['regressed']}, pending {s['pending']}"
              f", median saved {timings.fmt(s['median_saved'])}"
              + (f", {timings.fmt(s['median_saved_runner'])} of runner time per run" if s["median_saved_runner"] is not None else "") + flag)
    return 0


def same(a, b):
    return all(a.get(k) == b.get(k) for k in ("repo", "rule", "workflow", "job", "step", "recorded"))


def cmd_import(a, api, entries):
    repo = resolve(a)[0]
    with open(a.path, encoding="utf-8") as f:
        theirs = [json.loads(line) for line in f if line.strip()]
    added = 0
    for e in theirs:
        if e.get("repo") != repo or any(same(e, mine) for mine in entries):
            continue
        # why: ids are only unique within one ledger
        entries.append(dict(e, id=max((m["id"] for m in entries), default=0) + 1))
        added += 1
    if added:
        save(entries)
    print(f"imported {added} of {sum(e.get('repo') == repo for e in theirs)} entries for {repo} into {ledger_path()}")
    return 0


def main(argv=None, api=timings.api_runner):
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    sub = p.add_subparsers(dest="cmd", required=True)

    def common(sp):
        sp.add_argument("--repo")
        sp.add_argument("--forge", choices=["github", "forgejo"])
        return sp

    r = common(sub.add_parser("record"))
    r.add_argument("--rule", required=True)
    r.add_argument("--workflow", required=True)
    r.add_argument("--job")
    r.add_argument("--step")
    r.add_argument("--change", help="what the fix does; a --benchmark file already says it")
    r.add_argument("--metric", choices=["time", "runner"], default="time",
                   help="what to judge: the median time, or, for a change that skips work, the runner time per run with skipped work as zero")
    r.add_argument("--expect", type=float, help="seconds the fix should save")
    r.add_argument("--pr", type=int)
    r.add_argument("--ref", help="the issue or anything else that carries the change")
    r.add_argument("--event")
    r.add_argument("--branch")
    r.add_argument("--min-runs", type=int, help=f"runs a verdict needs: {DEFAULT_MIN_RUNS}, or {BENCHMARK_MIN_RUNS} repeats with --benchmark")
    r.add_argument("--load")
    r.add_argument("--benchmark", help="a file of benchmark.py: its usable repeats are the baseline")
    r.add_argument("--case", help="which case of that file, when it has several")
    k = sub.add_parser("link")
    k.add_argument("id", type=int)
    k.add_argument("--pr", type=int)
    k.add_argument("--landed")
    v = common(sub.add_parser("verify"))
    v.add_argument("id", type=int, nargs="?", help="only this entry")
    v.add_argument("--min-runs", type=int)
    v.add_argument("--load")
    v.add_argument("--benchmark", help="judge the entry ID, recorded with --benchmark, by the repeats in this file")
    n = sub.add_parser("note")
    n.add_argument("id", type=int)
    n.add_argument("text")
    t = sub.add_parser("retract")
    t.add_argument("id", type=int)
    t.add_argument("--because", required=True)
    li = common(sub.add_parser("list"))
    li.add_argument("--all", action="store_true")
    s = sub.add_parser("stats")
    s.add_argument("--json", action="store_true")
    im = common(sub.add_parser("import"))
    im.add_argument("path")
    a = p.parse_args(argv)
    if a.cmd == "record" and a.step and not a.job:
        p.error("--step needs --job")
    if a.cmd == "record" and bool(a.change) == bool(a.benchmark):
        p.error("give --change, or a --benchmark file, which says what the change is")
    if a.cmd == "verify" and a.benchmark and not a.id:
        p.error("--benchmark needs the ID of the entry it judges")
    handler = {"record": cmd_record, "link": cmd_link, "verify": cmd_verify, "note": cmd_note, "retract": cmd_retract, "list": cmd_list, "stats": cmd_stats, "import": cmd_import}
    entries = load()
    try:
        return handler[a.cmd](a, api, entries)
    except timings.RateLimited as e:
        if a.cmd == "verify":
            # why: the verdicts given before the limit stand
            save(entries)
        print(f"stopped: {e}", file=sys.stderr)
        return timings.RATE_LIMITED


if __name__ == "__main__":
    sys.exit(main())
