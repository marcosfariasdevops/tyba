#!/usr/bin/env python3
"""Run the actions of a plan written by scan.py.

Pick them with --safe (every "safe" action), --ids (comma-separated ids, any level) or both.
Each action's commands run in order; an action stops at its first failing command and the
rest go on. --dry-run prints the commands without running them. "info" actions have no command.
"""
import argparse
import json
import subprocess
import sys


def select(actions, safe, ids):
    wanted = set(ids or [])
    unknown = wanted - {a["id"] for a in actions}
    if unknown:
        raise SystemExit(f"no such action: {', '.join(sorted(unknown))}")
    return [a for a in actions if a["commands"] and ((safe and a["level"] == "safe") or a["id"] in wanted)]


def main(argv=None, runner=subprocess.run):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("plan")
    ap.add_argument("--safe", action="store_true", help="every safe action")
    ap.add_argument("--ids", type=lambda s: [x.strip() for x in s.split(",") if x.strip()], default=[])
    ap.add_argument("--dry-run", action="store_true")
    a = ap.parse_args(argv)
    with open(a.plan) as f:
        actions = json.load(f)["actions"]
    chosen = select(actions, a.safe, a.ids)
    if not chosen:
        print("nothing selected")
        return 0
    failed = 0
    for act in chosen:
        for cmd in act["commands"]:
            if a.dry_run:
                print(f"[{act['id']}] would run: {' '.join(cmd)}")
                continue
            p = runner(cmd, capture_output=True, text=True)
            if p.returncode:
                print(f"[{act['id']}] FAILED: {' '.join(cmd)}\n  {(p.stderr or p.stdout).strip()}")
                failed += 1
                break
        else:
            if not a.dry_run:
                print(f"[{act['id']}] done: {act['what']}")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
