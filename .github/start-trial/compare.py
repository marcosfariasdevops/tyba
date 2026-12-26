"""Temporary (#2027): the released and the fixed macOS app, started in turn."""
import os, statistics, subprocess, sys
from trial import *

os.makedirs(os.path.join(TMP, "shots"), exist_ok=True)
apps = {}
for name, pkg in zip(("before", "after"), sys.argv[1:]):
    mount, root = os.path.join(TMP, "mnt-" + name), os.path.join(TMP, name, "Tyba.app")
    subprocess.check_call(["hdiutil", "attach", "-quiet", "-nobrowse", "-readonly", "-mountpoint", mount, pkg])
    subprocess.check_call(["ditto", os.path.join(mount, "Tyba.app"), root])
    apps[name] = App(root)
    bench_jar(apps[name])
    options(apps[name])
got = {name: [] for name in apps}
for i in range(4):
    for name, app in apps.items():
        code, took, marks, log = run(app, env={"TRIAL_STACKS": "1"} if i == 0 else None)
        s = summary(marks)
        print(name, "first start" if i == 0 else i, s)
        if i == 0:
            print("\n".join(l[:700] for l in log.splitlines() if l.startswith("STACK") and (name == "after" or "InetAddress" in l)))
        else:
            got[name].append(s)
for name, runs in got.items():
    for k in ("main", "window", "drawn", "settled"):
        v = sorted(r[k] for r in runs if k in r)
        print("RESULT", name, k, statistics.median(v) if v else None, v)
