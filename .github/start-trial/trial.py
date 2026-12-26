"""Temporary (#2006): does an installed Tyba take a JDK AOT cache on this system, and what does it change?"""
import glob, os, re, shutil, statistics, subprocess, sys, time, zlib

WIN = os.name == "nt"
TMP = os.environ["RUNNER_TEMP"]
HERE = os.path.dirname(os.path.abspath(__file__))
JAVA = os.path.join(os.environ["JAVA_HOME"], "bin")
sys.stdout.reconfigure(encoding="utf-8", line_buffering=True)


class App:
    def __init__(self, root):
        self.root = root
        self.exe = os.path.join(root, "Tyba.exe" if WIN else "Contents/MacOS/Tyba")
        self.dir = os.path.join(root, "app" if WIN else "Contents/app")
        self.cfg = os.path.join(self.dir, "Tyba.cfg")
        self.aot = os.path.join(self.dir, "tyba.aot")

    def jars(self):
        return sorted(glob.glob(os.path.join(self.dir, "*.jar")))


def options(app, *lines):
    """Writes the launcher's settings as shipped plus [lines] of java-options, with the trial's main class."""
    if not os.path.exists(app.cfg + ".orig"):
        shutil.copy2(app.cfg, app.cfg + ".orig")
    text = open(app.cfg + ".orig", encoding="utf-8").read()
    text = re.sub(r"app\.mainclass=.*", "app.mainclass=Bench", text)
    sep = "\\" if WIN else "/"
    text = text.replace("[JavaOptions]", "app.classpath=$APPDIR" + sep + "trialbench.jar\n\n[JavaOptions]", 1)
    text = text.replace("[JavaOptions]\n", "[JavaOptions]\n" + "".join(f"java-options={l}\n" for l in lines), 1)
    open(app.cfg, "w", encoding="utf-8", newline="\n").write(text)


def run(app, stay=5000, exit=False, tool="", shot=None, env=None, timeout=130):
    out = os.path.join(TMP, "marks.txt")
    if os.path.exists(out):
        os.remove(out)
    e = dict(os.environ, TRIAL_OUT=out, TRIAL_STAY=str(stay), **(env or {}))
    for k in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS"):
        e.pop(k, None)
    if tool:
        e["JAVA_TOOL_OPTIONS"] = tool
    if exit:
        e["TRIAL_EXIT"] = "1"
    if shot:
        e["TRIAL_SHOT"] = shot
    e["TRIAL_SPAWN"] = str(int(time.time() * 1000))
    t = time.time()
    logfile = os.path.join(TMP, "app.log")
    with open(logfile, "wb") as f:
        p = subprocess.Popen([app.exe], env=e, stdout=f, stderr=subprocess.STDOUT)
        try:
            p.wait(timeout)
        except subprocess.TimeoutExpired:
            screen(os.path.join(TMP, "shots", "timeout.png"))
            print("TIMEOUT", open(logfile, encoding="utf-8", errors="replace").read()[-3000:])
            subprocess.run(["taskkill", "/F", "/T", "/PID", str(p.pid)] if WIN else ["pkill", "-9", "Tyba"])
            p.wait()
    took = time.time() - t
    log = open(logfile, encoding="utf-8", errors="replace").read()
    marks = open(out, encoding="utf-8").read().splitlines() if os.path.exists(out) else []
    return p.returncode, took, marks, log


def screen(to):
    if WIN:
        subprocess.run(["powershell", "-NoProfile", "-Command", "Add-Type -A System.Windows.Forms,System.Drawing; $b=[Windows.Forms.Screen]::PrimaryScreen.Bounds; $i=New-Object Drawing.Bitmap $b.Width,$b.Height; [Drawing.Graphics]::FromImage($i).CopyFromScreen(0,0,0,0,$i.Size); $i.Save('" + to + "')"])
    else:
        subprocess.run(["screencapture", "-x", to])


def summary(marks):
    """main, window, first picture with content, and the last time more than 1% of the picture changed"""
    at = {}
    for m in marks:
        ms, _, what = m.partition(" ")
        if what in ("main", "window", "no window"):
            at[what] = int(ms)
        g = re.match(r"picture changed=(\d+) of=(\d+) colours=(\d+)", what)
        if g:
            if int(g[3]) > 8 and "drawn" not in at:
                at["drawn"] = int(ms)
            if int(g[1]) * 100 > int(g[2]):
                at["settled"] = int(ms)
    return at


def train(app, work, stay=20000):
    conf = os.path.join(work, "tyba.aotconf")
    options(app)
    code, took, marks, log = run(app, stay=stay, exit=True, tool=f"-XX:AOTMode=record -XX:AOTConfiguration={conf} -Xlog:aot=error", shot=os.path.join(TMP, "shots", "train.png"))
    print("record: exit", code, "took %.1f s" % took, summary(marks), "conf", os.path.getsize(conf) if os.path.exists(conf) else None, tail(log))
    print("\n".join(marks[:40]))
    t = time.time()
    code, took, _, log = run(app, tool=f"-XX:AOTMode=create -XX:AOTConfiguration={conf} -XX:AOTCache={app.aot} -Xlog:aot=error")
    size = os.path.getsize(app.aot) if os.path.exists(app.aot) else None
    print("create: exit", code, "took %.1f s" % took, "cache", size, tail(log))
    if size:
        z = zlib.compressobj(6)
        n = 0
        with open(app.aot, "rb") as f:
            while b := f.read(1 << 20):
                n += len(z.compress(b))
        print("cache deflated", n + len(z.flush()))
    return size


def tail(log, n=6):
    return "\n   | ".join([""] + [l for l in log.strip().splitlines() if "Signed JAR" not in l][-n:])


def compare(app, variants, n, before=None):
    got = {name: [] for name in variants}
    for i in range(n):
        for name, lines in variants.items():
            options(app, *lines)
            if before:
                before()
            code, took, marks, log = run(app, shot=os.path.join(TMP, "shots", f"{name.replace(' ', '-')}.png") if i == 0 else None)
            s = summary(marks)
            got[name].append(s)
            print(name, "exit", code, s, tail(log, 3) if code or i == 0 else "")
    for name, runs in got.items():
        line = [f"RESULT {name}:"]
        for k in ("main", "window", "drawn", "settled"):
            v = sorted(r[k] for r in runs if k in r)
            if v:
                line.append(f"{k} {statistics.median(v):.0f} ({v[0]} to {v[-1]}, n={len(v)})")
        print(" ".join(line))


def bench_jar(app):
    out = os.path.join(TMP, "bench")
    os.makedirs(out, exist_ok=True)
    jar = os.path.join(app.dir, "trialbench.jar")
    subprocess.check_call([os.path.join(JAVA, "javac"), "-d", out, "-cp", os.pathsep.join(app.jars()), os.path.join(HERE, "Bench.java")])
    subprocess.check_call([os.path.join(JAVA, "jar"), "cf", jar, "-C", out, "."])


def stamps(app):
    return {os.path.basename(j): os.stat(j).st_mtime for j in app.jars()}
