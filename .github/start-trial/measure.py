"""Temporary (#2027): what the released macOS app waits for before its window."""
import os, subprocess, sys, time
from trial import *

pkg = sys.argv[1]
os.makedirs(os.path.join(TMP, "shots"), exist_ok=True)


def sh(*a):
    t = time.time()
    r = subprocess.run(a, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
    print("CMD %s: %.2f s: %s" % (" ".join(a), time.time() - t, r.stdout.strip()[:900]))
    return r


mount = os.path.join(TMP, "mnt")
sh("hdiutil", "attach", "-nobrowse", "-readonly", "-mountpoint", mount, pkg)
root = os.path.join(TMP, "Tyba.app")
sh("ditto", os.path.join(mount, "Tyba.app"), root)
app = App(root)
bench_jar(app)
sh("hostname")
sh("scutil", "--get", "ComputerName")
sh("scutil", "--get", "LocalHostName")
sh("scutil", "--get", "HostName")
sh("scutil", "--dns")
sh("dscacheutil", "-q", "host", "-a", "name", subprocess.check_output(["hostname"], text=True).strip())
for i in range(2):
    sh(os.path.join(JAVA, "java"), os.path.join(HERE, "LocalHost.java"))
options(app)
for name, env in {"as shipped": {}, "own name given": {"HOSTNAME": "trial"}}.items():
    code, took, marks, log = run(app, env=dict(env, TRIAL_STACKS="1"))
    print("START", name, summary(marks))
    for l in log.splitlines():
        if l.startswith("STACK"):
            print(l[:900])
