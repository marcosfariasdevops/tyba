#!/usr/bin/env python3
"""Plan a run of parallel issues: group small same-module units, then split into waves with no shared file.

Input (units.json): {"units": [{"id", "title"?, "size": "s"|"m"|"l", "files": [...], "after": [...]?}]}
Output: the groups, the waves and the reason for each placement; --json for the same as JSON.
"""
import argparse
import json
import sys
from collections import Counter

SIZES = {"s": 0, "m": 1, "l": 2}


def module_of(path, depth):
    parts = path.strip("/").split("/")
    return "/".join(parts[:depth]) if len(parts) > depth else "."


def primary_module(unit, depth):
    mods = Counter(module_of(f, depth) for f in unit["files"])
    return mods.most_common(1)[0][0] if mods else None


def validate(units):
    ids = [u["id"] for u in units]
    dup = {i for i in ids if ids.count(i) > 1}
    if dup:
        raise ValueError(f"duplicate unit ids: {sorted(dup)}")
    for u in units:
        if u.get("size") not in SIZES:
            raise ValueError(f"unit {u['id']}: size must be s, m or l")
        for a in u.get("after", []):
            if a not in ids:
                raise ValueError(f"unit {u['id']}: after names unknown unit {a}")


def make_groups(units, depth, group, max_group):
    """Small units with the same primary module and no order between them share one pull request."""
    groups, buckets = [], {}
    for u in units:
        mod = primary_module(u, depth)
        if group and u["size"] == "s" and mod is not None and not u.get("after"):
            bucket = buckets.setdefault(mod, [])
            if bucket and len(bucket[-1]) < max_group:
                bucket[-1].append(u)
            else:
                bucket.append([u])
        else:
            groups.append([u])
    for mod, bucket in buckets.items():
        groups.extend(bucket)
    return groups


def plan(units, max_parallel=3, depth=1, group=True, max_group=3, shared_ok=()):
    validate(units)
    shared_ok = set(shared_ok)
    groups = make_groups(units, depth, group, max_group)
    owner = {u["id"]: gi for gi, g in enumerate(groups) for u in g}
    info = []
    for gi, g in enumerate(groups):
        after = {owner[a] for u in g for a in u.get("after", [])} - {gi}
        info.append({
            "ids": [u["id"] for u in g],
            "files": sorted({f for u in g for f in u["files"]} - shared_ok),
            "size": max(SIZES[u["size"]] for u in g),
            "after": after,
        })

    # topological order, larger first among the ready ones
    placed, wave_of, waves, notes = set(), {}, [], []
    while len(placed) < len(info):
        ready = [i for i in range(len(info)) if i not in placed and info[i]["after"] <= placed]
        if not ready:
            raise ValueError("'after' has a cycle")
        ready.sort(key=lambda i: (-info[i]["size"], info[i]["ids"][0]))
        for i in ready:
            w = max((wave_of[a] + 1 for a in info[i]["after"]), default=0)
            while True:
                while len(waves) <= w:
                    waves.append([])
                clash = [j for j in waves[w] if set(info[j]["files"]) & set(info[i]["files"])]
                if len(waves[w]) < max_parallel and not clash:
                    break
                if clash:
                    shared = sorted(set(info[i]["files"]) & {f for j in clash for f in info[j]["files"]})
                    notes.append(f"{'+'.join(info[i]['ids'])} after wave {w + 1}: shares {', '.join(shared)}")
                w += 1
            waves[w].append(i)
            wave_of[i] = w
            placed.add(i)

    return {
        "groups": [g["ids"] for g in info if len(g["ids"]) > 1],
        "waves": [[info[i]["ids"] for i in wave] for wave in waves],
        "notes": notes,
    }


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("units")
    ap.add_argument("--max-parallel", type=int, default=3, help="units per wave (CI slots, machine memory)")
    ap.add_argument("--module-depth", type=int, default=1, help="path components that name a module")
    ap.add_argument("--max-group", type=int, default=3, help="small units per grouped pull request")
    ap.add_argument("--no-group", action="store_true", help="one pull request per unit")
    ap.add_argument("--shared-ok", action="append", default=[], metavar="FILE", help="a file parallel units may both edit (repeatable)")
    ap.add_argument("--json", action="store_true")
    a = ap.parse_args(argv)
    with open(a.units) as fh:
        units = json.load(fh)["units"]
    try:
        p = plan(units, a.max_parallel, a.module_depth, not a.no_group, a.max_group, a.shared_ok)
    except ValueError as e:
        print(f"plan.py: {e}", file=sys.stderr)
        return 2
    if a.json:
        print(json.dumps(p, indent=2))
        return 0
    for g in p["groups"]:
        print(f"group: {' + '.join(g)} in one pull request (small, same module)")
    for n, wave in enumerate(p["waves"], 1):
        print(f"wave {n}: " + ", ".join("+".join(u) for u in wave))
    for note in p["notes"]:
        print(f"note: {note}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
