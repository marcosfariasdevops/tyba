"""Temporary (#2006): the released 0.19.0 package, installed as a user would, with and without a cache trained in place."""
import os, shutil, subprocess, sys
from trial import *

pkg = sys.argv[1]
os.makedirs(os.path.join(TMP, "shots"), exist_ok=True)
sh = lambda *a, **k: subprocess.run(a, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, **k)

if WIN:
    seen = {}
    log = os.path.join(TMP, "msi.log")
    installed = r"C:\Program Files\Tyba"
    for zone in ("Tokyo Standard Time", "E. South America Standard Time", "UTC"):
        sh("tzutil", "/s", zone)
        r = sh("msiexec", "/i", pkg, "/qn", "/l*", log)
        print(zone, "install exit", r.returncode, os.path.isdir(installed))
        app = App(installed)
        s = stamps(app)
        seen[zone] = s
        for k in list(s)[:3]:
            print("  ", k, s[k])
        if zone != "UTC":
            print("uninstall", sh("msiexec", "/x", pkg, "/qn").returncode)
    names = list(seen["UTC"])
    for z, s in seen.items():
        print("STAMPS", z, "minus UTC, seconds:", sorted({s[n] - seen["UTC"][n] for n in names}))
    root = os.path.join(TMP, "Tyba")
    shutil.copytree(installed, root)
else:
    mount = os.path.join(TMP, "mnt")
    r = sh("hdiutil", "attach", "-nobrowse", "-readonly", "-mountpoint", mount, pkg)
    print(r.stdout.decode()[-300:])
    root = os.path.join(TMP, "Tyba.app")
    sh("ditto", os.path.join(mount, "Tyba.app"), root)
    a, b = stamps(App(os.path.join(mount, "Tyba.app"))), stamps(App(root))
    print("STAMPS dmg to copy, seconds:", sorted({b[k] - a[k] for k in a}))
    print(list(a.items())[:3])
    print(sh("codesign", "-dvv", root).stdout.decode())

app = App(root)
print(open(app.cfg, encoding="utf-8").read())
print("size of the app", sum(os.path.getsize(os.path.join(d, f)) for d, _, fs in os.walk(root) for f in fs))
bench_jar(app)
options(app)
print("first start:", *run(app, stay=8000, shot=os.path.join(TMP, "shots", "first.png"))[:3])
sep = "\\" if WIN else "/"
on = "-XX:AOTCache=$APPDIR" + sep + "tyba.aot"
if train(app, TMP):
    options(app, on, "-Xlog:aot*=info")
    print("with the cache, verbose:", run(app)[3][:3000])
    missing = "-XX:AOTCache=$APPDIR" + sep + "none.aot"
    compare(app, {"none": [], "cache": [on], "missing": [missing]}, 6)
    os.utime(app.jars()[0], (1, 1))
    options(app, on)
    code, took, marks, log = run(app)
    print("a jar with another time:", code, summary(marks), tail(log))
