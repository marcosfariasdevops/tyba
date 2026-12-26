"""Temporary (#2006): the released 0.19.0 macOS package without the two waits its start has on a runner, with and without the cache."""
import os, re, shutil, subprocess, sys
from trial import *

pkg = sys.argv[1]
os.makedirs(os.path.join(TMP, "shots"), exist_ok=True)
sh = lambda *a, **k: subprocess.run(a, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, **k)
mount = os.path.join(TMP, "mnt")
sh("hdiutil", "attach", "-nobrowse", "-readonly", "-mountpoint", mount, pkg)
root = os.path.join(TMP, "Tyba.app")
sh("ditto", os.path.join(mount, "Tyba.app"), root)
app = App(root)
bench_jar(app)
print("ENV", {k: v for k, v in os.environ.items() if re.match("DBUS|DISPLAY|HOSTNAME", k)})
print("LAUNCHCTL", sh("launchctl", "getenv", "DBUS_LAUNCHD_SESSION_BUS_SOCKET").stdout)
options(app)
print("first start", summary(run(app)[2]))
print("as shipped", summary(run(app)[2]))
os.environ["HOSTNAME"] = "trial"
for i in range(2):
    print("own name given", summary(run(app)[2]))
for k in ("DBUS_LAUNCHD_SESSION_BUS_SOCKET", "DBUS_SESSION_BUS_ADDRESS", "DISPLAY"):
    os.environ.pop(k, None)
for i in range(2):
    print("own name given, no session bus named", summary(run(app)[2]))
if train(app, TMP):
    compare(app, {"none": [], "cache": ["-XX:AOTCache=$APPDIR/tyba.aot"]}, 7)
