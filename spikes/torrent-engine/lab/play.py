"""Plays through the loopback server with mpv and measures the wait for the first frame and after each seek.

Usage: python3 -I play.py <engine> <link> <file name> <route>
"""
import json, os, shutil, socket, subprocess, sys, tempfile, threading, time

here = os.path.dirname(os.path.abspath(__file__))
engine, link, name, route = sys.argv[1:5]
places = [150, 270, 30, 160, 90]


def tree(pid):
    """Resident memory in MB of the JVM and of the engine's own process."""
    def rss(p):
        with open(f"/proc/{p}/status") as f:
            return next(int(l.split()[1]) for l in f if l.startswith("VmRSS")) // 1024
    kids = subprocess.run(["pgrep", "-P", str(pid)], capture_output=True, text=True).stdout.split()
    return rss(pid), sum(map(rss, kids))


env = {k: v for k, v in os.environ.items()}
serve = subprocess.Popen(["sh", f"{here}/../run.sh", "serve", engine, link, name, route], stdin=subprocess.PIPE, stdout=subprocess.PIPE, text=True, env=env)
asked = time.time()
url = work = None
for line in serve.stdout:
    if line.startswith(("started_ms", "details_ms")):
        print(engine, line.strip())
    if line.startswith("url"):
        url = line.split()[1]
    if line.startswith("work"):
        work = line.split()[1]
        break
last = []
threading.Thread(target=lambda: [last.append(l) for l in serve.stdout], daemon=True).start()
ipc = os.path.join(tempfile.mkdtemp(), "mpv")
began = time.time()
mpv = subprocess.Popen(["mpv", "--no-config", "--vo=null", "--ao=null", "--vd-lavc-threads=1", "--really-quiet", "--cache=yes", "--demuxer-max-bytes=32MiB", f"--input-ipc-server={ipc}", url])
while True:
    try:
        link_ = socket.socket(socket.AF_UNIX)
        link_.connect(ipc)
        break
    except OSError:
        time.sleep(0.005)
events = link_.makefile("r")


def until(event, limit=40):
    link_.settimeout(limit)
    for line in events:
        if json.loads(line).get("event") == event:
            return time.time()


print(engine, "first_frame_ms", round((until("playback-restart") - began) * 1000))
peak = (0, 0)
for place in places:
    time.sleep(3)
    peak = max(peak, tree(serve.pid), key=sum)
    now = time.time()
    link_.send(json.dumps({"command": ["seek", place, "absolute+exact"]}).encode() + b"\n")
    until("seek")
    print(engine, f"seek_{place}s_ms", round((until("playback-restart") - now) * 1000))
time.sleep(1)
print(engine, "memory_mb jvm+engine", *max(peak, tree(serve.pid), key=sum))
print(engine, "disk_mb", subprocess.check_output(["du", "-sm", work], text=True).split()[0], last[-1].strip())
mpv.kill()
serve.stdin.write("x\n")
serve.stdin.flush()
serve.wait(20)
print(engine, "left", os.path.exists(work))
