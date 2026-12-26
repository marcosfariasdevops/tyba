"""Temporary (#2027): the same name lookup from a plain java, from the app's runtime and from the app's launcher."""
import os, shutil, subprocess, sys, time
from trial import *

pkg = sys.argv[1]


def sh(*a, show=1500):
    t = time.time()
    try:
        r = subprocess.run(a, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, errors="replace", timeout=150)
        out = r.stdout
    except subprocess.TimeoutExpired as e:
        out = "TIMEOUT %s" % (e.stdout,)
    print("CMD %s: %.2f s\n%s" % (" ".join(a)[:200], time.time() - t, out.strip()[-show:]))


sh("sw_vers")
mount = os.path.join(TMP, "mnt")
subprocess.check_call(["hdiutil", "attach", "-quiet", "-nobrowse", "-readonly", "-mountpoint", mount, pkg])
root = os.path.join(TMP, "Tyba.app")
subprocess.check_call(["ditto", os.path.join(mount, "Tyba.app"), root])
app = App(root)
out = os.path.join(TMP, "classes")
subprocess.check_call([os.path.join(JAVA, "javac"), "-d", out, os.path.join(HERE, "LocalHost.java")])
subprocess.check_call([os.path.join(JAVA, "jar"), "cf", os.path.join(app.dir, "trialbench.jar"), "-C", out, "."])
options(app)
cfg = open(app.cfg).read().replace("app.mainclass=Bench", "app.mainclass=LocalHost")
open(app.cfg, "w").write(cfg)
rt = os.path.join(TMP, "rt")
shutil.copytree(os.path.join(root, "Contents/runtime/Contents/Home"), rt, symlinks=True)
os.makedirs(os.path.join(rt, "bin"), exist_ok=True)
if not os.path.exists(os.path.join(rt, "bin/java")):
    shutil.copy2(os.path.join(JAVA, "java"), os.path.join(rt, "bin/java"))
sh("codesign", "-dv", root)
for i in range(2):
    print("== plain java"); sh(os.path.join(JAVA, "java"), "-cp", out, "LocalHost")
    print("== the app's runtime, own java"); sh(os.path.join(rt, "bin/java"), "-cp", out, "LocalHost")
    print("== the app's launcher"); sh(app.exe)
print("== the app through open"); sh("open", "-W", "-n", "--stdout", os.path.join(TMP, "open.log"), root)
print(open(os.path.join(TMP, "open.log")).read() if os.path.exists(os.path.join(TMP, "open.log")) else "no output")
print("== plain java again"); sh(os.path.join(JAVA, "java"), "-cp", out, "LocalHost")
sh("log", "show", "--last", "12m", "--style", "compact", "--info", "--predicate", 'eventMessage CONTAINS[c] "local network" OR (eventMessage CONTAINS[c] "Tyba" AND (process == "nehelper" OR process == "mDNSResponder" OR process == "UserEventAgent" OR process == "nesessionmanager"))', show=9000)
