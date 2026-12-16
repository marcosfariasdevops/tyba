#!/usr/bin/env python3
"""The skill's memory of its own fixes: a baseline when a fix is proposed, a verdict once it has landed.

  ledger.py record --rule IMG-01 --workflow release.yml [--job JOB] [--step STEP] --change TEXT [--expect SECONDS]
                   [--pr N] [--ref TEXT] [--event E] [--branch B] [--min-runs 5] [--load runs.json]
  ledger.py link ID (--pr N | --landed ISO-TIME)    the change's pull request, or when it landed
  ledger.py verify [--min-runs N] [--load runs.json]  verdicts for this repository's pending entries
  ledger.py note ID TEXT                              a lesson learned from the entry
  ledger.py list [--all]                              this repository's entries (--all: every repository)
  ledger.py stats [--json]                            per rule: verdicts and the seconds actually saved
  ledger.py import PATH                               this repository's entries from another ledger file

The ledger is a JSON-lines file in the repository it measures (.ci-optimization/ledger.jsonl at the top level of the
checkout; CI_OPT_LEDGER overrides it), committed, so everyone who clones the repository has its fixes and verdicts.
--repo and --forge work as in timings.py and default to the origin remote.
"""

import argparse
import json
import os
import statistics
import subprocess
import sys
import time
from datetime import datetime, timezone

import timings

# why: CI times are noisy (runner variance, cold caches); a change counts only when it moves the median past this
REL_THRESHOLD = 0.10
ABS_THRESHOLD = 15
DEFAULT_MIN_RUNS = 5
FETCH_LIMIT = 50
LEVELS = ("step", "job", "wall")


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
    if not values:
        return None
    return {"median": timings.pct(values, .5), "p90": timings.pct(values, .9), "n": len(values)}


def measure(runs, workflow, job=None, step=None):
    """The step's, the job's and the workflow's wall times over runs, each {median, p90, n} or None.
    A job name that matches no job exactly matches the jobs of that matrix family."""
    runs = [r for r in runs if r["workflow"] == workflow]
    jobs = [j for r in runs for j in r["jobs"] if j["conclusion"] != "skipped"]
    if job:
        exact = [j for j in jobs if j["name"] == job]
        jobs = exact or [j for j in jobs if timings.family(j["name"]) == job]
    out = {"wall": stat([w for w in (timings.wall(r) for r in runs if r["conclusion"] in ("success", "failure")) if w is not None])}
    out["job"] = stat([d for d in (timings.span(j["started"], j["completed"]) for j in jobs) if d is not None]) if job else None
    out["step"] = stat([d for j in jobs for s in j["steps"] if s["name"] == step and s["conclusion"] != "skipped"
                        for d in [timings.span(s["started"], s["completed"])] if d is not None]) if job and step else None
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
            return json.load(f)
    fetch = timings.github_runs if forge == "github" else timings.forgejo_runs
    return fetch(api, repo, FETCH_LIMIT, workflow, branch, event)


def merged_at(api, repo, forge, pr):
    """When the pull request merged, as epoch seconds, or None while it is open."""
    if forge == "github":
        data = api(["gh", "pr", "view", str(pr), "--repo", repo, "--json", "mergedAt"])
        return timings.ts(data.get("mergedAt"))
    data = api(["tea", "api", f"/repos/{repo}/pulls/{pr}"])
    return timings.ts(data.get("merged_at"))


def verdict(before, after, min_runs):
    """(status, level, saved seconds) from the first level both sides measured; inconclusive below min_runs."""
    for level in LEVELS:
        b, a = before.get(level), after.get(level)
        if not b:
            continue
        if not a:
            # why: a step the fix removed, or a job it renamed, is judged by the level above it
            continue
        if a["n"] < min_runs:
            return "inconclusive", level, None
        saved = b["median"] - a["median"]
        threshold = max(REL_THRESHOLD * b["median"], ABS_THRESHOLD)
        if saved >= threshold:
            return "confirmed", level, saved
        if -saved >= threshold:
            return "regressed", level, saved
        return "no-effect", level, saved
    return "inconclusive", None, None


def cmd_record(a, api, entries):
    repo, forge = resolve(a)
    runs = fetch_runs(api, repo, forge, a.workflow, a.branch, a.event, a.load)
    before = measure(runs, a.workflow, a.job, a.step)
    target = "step" if a.step else "job" if a.job else "wall"
    if not before[target]:
        print(f"no {target} measured for {a.workflow} / {a.job or '-'} / {a.step or '-'}: check the names with timings.py", file=sys.stderr)
        return 2
    entry = {
        "id": max((e["id"] for e in entries), default=0) + 1, "repo": repo, "forge": forge, "rule": a.rule,
        "workflow": a.workflow, "job": a.job, "step": a.step, "event": a.event, "branch": a.branch, "change": a.change,
        "expect": a.expect, "pr": a.pr, "ref": a.ref, "min_runs": a.min_runs, "recorded": iso(time.time()),
        "before": before, "status": "pending", "landed": None, "after": None, "level": None, "saved": None, "notes": [],
    }
    entries.append(entry)
    save(entries)
    b = before[target]
    print(f"#{entry['id']} {a.rule} {a.workflow} / {a.job or '-'} / {a.step or '-'}: baseline {target} median "
          f"{timings.fmt(b['median'])} p90 {timings.fmt(b['p90'])} over {b['n']} runs")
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


def cmd_verify(a, api, entries):
    repo, forge = resolve(a)
    pending = [e for e in entries if e["repo"] == repo and e["status"] in ("pending", "inconclusive")]
    if not pending:
        print(f"nothing pending for {repo}")
        return 0
    cache = {}
    for e in pending:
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
        after = measure(after_runs, e["workflow"], e["job"], e["step"])
        status, level, saved = verdict(e["before"], after, a.min_runs or e.get("min_runs") or DEFAULT_MIN_RUNS)
        e.update({"status": status, "level": level, "saved": saved, "after": after, "verified": iso(time.time())})
        detail = ""
        if level and after.get(level) and status != "inconclusive":
            detail = (f" {level} median {timings.fmt(e['before'][level]['median'])} -> {timings.fmt(after[level]['median'])}"
                      f" ({after[level]['n']} runs after)")
        elif level:
            detail = f" {after[level]['n'] if after.get(level) else 0} runs after the change, need {a.min_runs or e.get('min_runs')}"
        print(f"#{e['id']} {e['rule']} {e['workflow']} / {e['job'] or '-'} / {e['step'] or '-'}: {status}{detail}")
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
        for n in e["notes"]:
            print(f"    note: {n}")
    return 0


def rule_stats(entries):
    out = {}
    for e in entries:
        s = out.setdefault(e["rule"], {"confirmed": 0, "no-effect": 0, "regressed": 0, "pending": 0, "saved": []})
        status = e["status"] if e["status"] in ("confirmed", "no-effect", "regressed") else "pending"
        s[status] += 1
        if status == "confirmed" and e.get("saved") is not None:
            s["saved"].append(e["saved"])
    for s in out.values():
        s["median_saved"] = statistics.median(s["saved"]) if s["saved"] else None
        s["flag"] = s["no-effect"] + s["regressed"] >= 2 and s["no-effect"] + s["regressed"] > s["confirmed"]
        del s["saved"]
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
              f", median saved {timings.fmt(s['median_saved'])}{flag}")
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
    r.add_argument("--change", required=True)
    r.add_argument("--expect", type=float, help="seconds the fix should save")
    r.add_argument("--pr", type=int)
    r.add_argument("--ref", help="the issue or anything else that carries the change")
    r.add_argument("--event")
    r.add_argument("--branch")
    r.add_argument("--min-runs", type=int, default=DEFAULT_MIN_RUNS)
    r.add_argument("--load")
    k = sub.add_parser("link")
    k.add_argument("id", type=int)
    k.add_argument("--pr", type=int)
    k.add_argument("--landed")
    v = common(sub.add_parser("verify"))
    v.add_argument("--min-runs", type=int)
    v.add_argument("--load")
    n = sub.add_parser("note")
    n.add_argument("id", type=int)
    n.add_argument("text")
    li = common(sub.add_parser("list"))
    li.add_argument("--all", action="store_true")
    s = sub.add_parser("stats")
    s.add_argument("--json", action="store_true")
    im = common(sub.add_parser("import"))
    im.add_argument("path")
    a = p.parse_args(argv)
    if a.cmd == "record" and a.step and not a.job:
        p.error("--step needs --job")
    handler = {"record": cmd_record, "link": cmd_link, "verify": cmd_verify, "note": cmd_note, "list": cmd_list, "stats": cmd_stats, "import": cmd_import}
    return handler[a.cmd](a, api, load())


if __name__ == "__main__":
    sys.exit(main())
