"""Temporary (#2006): the released 0.19.0 package as shipped, then where its start waits."""
import os, shutil, subprocess, sys, time
from trial import *

pkg = sys.argv[1]
os.makedirs(os.path.join(TMP, "shots"), exist_ok=True)
sh = lambda *a, **k: subprocess.run(a, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, **k)
if WIN:
    print("install", sh("msiexec", "/i", pkg, "/qn").returncode)
    root = r"C:\Program Files\Tyba"
else:
    mount = os.path.join(TMP, "mnt")
    sh("hdiutil", "attach", "-nobrowse", "-readonly", "-mountpoint", mount, pkg)
    root = "/Applications/Tyba.app"
    sh("ditto", os.path.join(mount, "Tyba.app"), root)

# as shipped: nothing changed, nothing in the environment, watched from outside
app = App(root)
with open(os.path.join(TMP, "shipped.log"), "wb") as f:
    env = {k: v for k, v in os.environ.items() if not k.startswith(("JAVA", "GITHUB", "RUNNER"))}
    p = subprocess.Popen([app.exe], env=env, stdout=f, stderr=subprocess.STDOUT)
    for s in (5, 10, 20, 65):
        time.sleep(s if s == 5 else 10 if s < 65 else 45)
        screen(os.path.join(TMP, "shots", f"shipped-{s}s.png"))
        print("as shipped, after", s, "s: running", p.poll() is None)
    subprocess.run(["taskkill", "/F", "/T", "/PID", str(p.pid)] if WIN else ["kill", str(p.pid)])
    p.wait()
shipped = [l[:300] for l in open(os.path.join(TMP, "shipped.log"), encoding="utf-8", errors="replace").read().splitlines() if "NativeTrace" not in l]
print("AS SHIPPED", "\n".join(l for l in shipped if l.strip())[:7000])
if WIN:
    sys.exit()

copy = os.path.join(TMP, "Tyba" if WIN else "Tyba.app")
shutil.copytree(root, copy, symlinks=True)
app = App(copy)
bench_jar(app)
options(app)
if WIN:
    # why: only to look past the call of a C library named "c", which Windows has not
    shutil.copy2(r"C:\Windows\System32\msvcrt.dll", os.path.join(app.dir, "resources", "c.dll"))
code, took, marks, log = run(app, shot=os.path.join(TMP, "shots", "stacks.png"), env={"TRIAL_STACKS": "1"})
print("STACKS exit", code, marks)
print(log[:60000])

on = "-XX:AOTCache=$APPDIR/tyba.aot"
# why: the name of a runner may resolve slowly, which a Mac at home need not share
host = sh("hostname").stdout.decode().strip()
t = time.time(); r = sh("python3", "-c", "import socket; print(socket.gethostbyname(socket.gethostname()))"); print("own name", host, r.stdout.decode()[-200:], "%.1f s" % (time.time() - t))
sh("sudo", "sh", "-c", f"echo '127.0.0.1 {host}' >> /etc/hosts")
options(app)
print("with the own name in /etc/hosts:", run(app)[2])
if train(app, TMP):
    compare(app, {"none": [], "cache": [on]}, 5)
