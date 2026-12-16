"""Spike #1178: run Tyba's WireGuard tunnel through sing-box and through wireproxy, and compare them.

Both engines get the config Tyba would give them (sharedLogic's WireGuardConfig.wireproxyConfig for wireproxy, the sing-box
equivalent below) and serve a SOCKS5 listener with a username and password on 127.0.0.1, as WireproxyTunnel expects. The WireGuard
server is a second sing-box process on 127.0.0.1 (a userspace peer that forwards what it receives to the host), so no root, TUN
device or provider account is needed. A local HTTP server on the host's address is the destination.

Usage: python3 -I measure.py --sing-box [LABEL=]BIN [--sing-box ...] --wireproxy BIN [--runs N] [--client-timeout S] [--peer BIN]

Prints the size, start, memory and failure-reporting results as Markdown.
"""

import argparse
import http.server
import json
import os
import secrets
import socket
import statistics
import struct
import subprocess
import sys
import tempfile
import threading
import time

BLOB = 16 * 1024 * 1024
USER = "tyba"


def free_port(kind=socket.SOCK_STREAM):
    with socket.socket(socket.AF_INET, kind) as s:
        s.bind(("127.0.0.1", 0))
        return s.getsockname()[1]


def host_address():
    # why: the peer forwards to the host, and a loopback destination never leaves the client's userspace stack
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as s:
        s.connect(("192.0.2.1", 9))
        return s.getsockname()[0]


class Handler(http.server.BaseHTTPRequestHandler):
    blob = os.urandom(BLOB)

    def do_GET(self):
        body = self.blob if self.path == "/blob" else b""
        self.send_response(200 if body else 204)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *args):
        pass


def keypair(sing_box):
    out = subprocess.run([sing_box, "generate", "wg-keypair"], capture_output=True, text=True, check=True).stdout
    fields = dict(line.split(": ", 1) for line in out.strip().splitlines())
    return fields["PrivateKey"], fields["PublicKey"]


def peer_config(private_key, client_public, port):
    return {
        "log": {"level": "warn"},
        "endpoints": [{
            "type": "wireguard", "tag": "wg", "address": ["10.66.0.1/32"], "private_key": private_key, "listen_port": port,
            "peers": [{"public_key": client_public, "allowed_ips": ["10.66.0.2/32"]}],
        }],
        "outbounds": [{"type": "direct", "tag": "direct"}],
        "route": {"final": "direct"},
    }


def sing_box_config(private_key, server_public, endpoint_port, socks_port, password, level="info"):
    """What Tyba would write for sing-box: the same interface and peer as wireproxyConfig, a mixed inbound instead of [Socks5]."""
    return {
        "log": {"level": level, "timestamp": True},
        "dns": {
            # why: like wireproxy's DNS line, names resolve inside the tunnel; ipv4_only matches ResolveStrategy = ipv4
            "servers": [{"type": "udp", "tag": "tunnel", "server": "1.1.1.1", "detour": "wg"}],
            "strategy": "ipv4_only",
        },
        "endpoints": [{
            "type": "wireguard", "tag": "wg", "address": ["10.66.0.2/32"], "private_key": private_key, "mtu": 1280,
            "peers": [{
                "address": "127.0.0.1", "port": endpoint_port, "public_key": server_public,
                "allowed_ips": ["0.0.0.0/0", "::/0"], "persistent_keepalive_interval": 25,
            }],
        }],
        "inbounds": [{
            "type": "mixed", "tag": "in", "listen": "127.0.0.1", "listen_port": socks_port,
            "users": [{"username": USER, "password": password}],
        }],
        "route": {"final": "wg", "default_domain_resolver": {"server": "tunnel", "strategy": "ipv4_only"}},
    }


def wireproxy_config(private_key, server_public, endpoint_port, socks_port, password):
    """WireGuardConfig.wireproxyConfig's output for the same server."""
    return "\n".join([
        "[Interface]", f"PrivateKey = {private_key}", "Address = 10.66.0.2/32", "DNS = 1.1.1.1", "MTU = 1280",
        "CheckAlive = 1.1.1.1", "",
        "[Peer]", f"PublicKey = {server_public}", f"Endpoint = 127.0.0.1:{endpoint_port}", "AllowedIPs = 0.0.0.0/0, ::/0",
        "PersistentKeepalive = 25", "",
        "[Socks5]", f"BindAddress = 127.0.0.1:{socks_port}", f"Username = {USER}", f"Password = {password}", "",
        "[Resolve]", "ResolveStrategy = ipv4", "",
    ])


SOCKS_REPLIES = {
    1: "general failure", 2: "not allowed", 3: "network unreachable", 4: "host unreachable", 5: "connection refused",
    6: "TTL expired", 7: "command not supported", 8: "address type not supported",
}


def socks_get(port, password, host, dest_port, path, timeout):
    """An HTTP GET through the SOCKS5 listener with username and password, as Tyba's clients make it. Returns (status, bytes)."""
    with socket.create_connection(("127.0.0.1", port), timeout=timeout) as s:
        s.settimeout(timeout)
        s.sendall(b"\x05\x01\x02")
        if s.recv(2) != b"\x05\x02":
            raise OSError("no username/password method")
        s.sendall(bytes([1, len(USER)]) + USER.encode() + bytes([len(password)]) + password.encode())
        if s.recv(2)[1:] != b"\x00":
            raise OSError("login refused")
        s.sendall(b"\x05\x01\x00\x03" + bytes([len(host)]) + host.encode() + struct.pack(">H", dest_port))
        reply = s.recv(4)
        if len(reply) < 2:
            raise OSError("listener closed before replying")
        if reply[1] != 0:
            raise OSError(f"SOCKS reply {reply[1]} ({SOCKS_REPLIES.get(reply[1], '?')})")
        bound = {1: 6, 4: 18}.get(reply[3]) if len(reply) == 4 else None
        s.recv(bound if bound else s.recv(1)[0] + 2)
        s.sendall(f"GET {path} HTTP/1.0\r\nHost: {host}\r\n\r\n".encode())
        data = b""
        while chunk := s.recv(1 << 16):
            data += chunk
        if not data:
            raise OSError("tunnel closed the connection with no answer")
        return int(data.split(b" ", 2)[1]), len(data)


def http_ok(port, path, timeout=1.0):
    try:
        with socket.create_connection(("127.0.0.1", port), timeout=timeout) as s:
            s.settimeout(timeout)
            s.sendall(f"GET {path} HTTP/1.0\r\n\r\n".encode())
            return s.recv(64).split(b" ", 2)[1] == b"200"
    except (OSError, IndexError):
        return False


def listening(port):
    try:
        socket.create_connection(("127.0.0.1", port), timeout=0.2).close()
        return True
    except OSError:
        return False


def proc_kib(pid, field):
    with open(f"/proc/{pid}/status") as f:
        for line in f:
            if line.startswith(field + ":"):
                return int(line.split()[1])
    return 0


class Engine:
    def __init__(self, name, binary, kind, work, level="info"):
        self.name, self.binary, self.kind, self.work, self.level = name, binary, kind, work, level

    def launch(self, private_key, server_public, endpoint_port, info_port=None):
        self.socks = free_port()
        self.password = secrets.token_urlsafe(18)
        if self.kind == "sing-box":
            path = os.path.join(self.work, f"{self.name}.json")
            with open(path, "w") as f:
                json.dump(sing_box_config(private_key, server_public, endpoint_port, self.socks, self.password, self.level), f)
            cmd = [self.binary, "run", "-c", path, "--disable-color"]
        else:
            path = os.path.join(self.work, f"{self.name}.conf")
            with open(path, "w") as f:
                f.write(wireproxy_config(private_key, server_public, endpoint_port, self.socks, self.password))
            self.info = info_port or free_port()
            cmd = [self.binary, "-c", path, "-i", f"127.0.0.1:{self.info}"]
        self.log = open(os.path.join(self.work, f"{self.name}.log"), "w+")
        self.started = time.monotonic()
        self.proc = subprocess.Popen(cmd, stdout=self.log, stderr=subprocess.STDOUT)
        return self

    def ready(self):
        """Tyba's readiness: wireproxy's /readyz, which pings through the tunnel (CheckAlive). sing-box has none, so a request."""
        if self.kind == "wireproxy":
            return http_ok(self.info, "/readyz")
        return self.get("cp.cloudflare.com", 80, "/generate_204", 2.0, ok=204)

    def get(self, host, port, path, timeout, ok=204):
        try:
            return socks_get(self.socks, self.password, host, port, path, timeout)[0] == ok
        except OSError:
            return False

    def output(self, lines=4):
        self.log.flush()
        self.log.seek(0)
        return [line.rstrip() for line in self.log.read().splitlines() if line.strip()][-lines:]

    def stop(self):
        if self.proc.poll() is None:
            self.proc.terminate()
            try:
                self.proc.wait(5)
            except subprocess.TimeoutExpired:
                self.proc.kill()
        self.log.close()


def wait(predicate, deadline):
    while time.monotonic() < deadline:
        if predicate():
            return True
        time.sleep(0.005)
    return False


def startup(engine, keys, peer_port, host, http_port):
    """Times from spawn to listening, to Tyba's readiness and to the first answer through the tunnel; then memory under load."""
    e = engine.launch(keys["client"][0], keys["server"][1], peer_port)
    try:
        limit = e.started + 20
        row = {}
        row["listen"] = (time.monotonic() - e.started) * 1000 if wait(lambda: listening(e.socks), limit) else None
        row["first"] = (time.monotonic() - e.started) * 1000 if wait(lambda: e.get(host, http_port, "/", 1.0), limit) else None
        row["ready"] = (time.monotonic() - e.started) * 1000 if wait(e.ready, limit) else None
        row["rss_idle"] = proc_kib(e.proc.pid, "VmRSS")
        status, size = socks_get(e.socks, e.password, host, http_port, "/blob", 30)
        row["blob_ok"] = status == 200 and size > BLOB
        row["rss_load"] = proc_kib(e.proc.pid, "VmRSS")
        row["hwm"] = proc_kib(e.proc.pid, "VmHWM")
        return row
    finally:
        e.stop()


def failure(engine, scenario, keys, peer_port, host, http_port, closed_port, client_timeout):
    """What Tyba could tell the user: whether the process lives, what it printed, and what the client got and when."""
    client_private = keys["client"][0]
    server_public = keys["server"][1]
    endpoint = peer_port
    if scenario == "silent endpoint (nothing on the port)":
        endpoint = free_port(socket.SOCK_DGRAM)
    elif scenario == "wrong server public key":
        server_public = keys["other"][1]
    elif scenario == "malformed private key":
        client_private = "not-a-key"
    e = engine.launch(client_private, server_public, endpoint)
    try:
        wait(lambda: listening(e.socks) or e.proc.poll() is not None, e.started + 10)
        target = {"closed port behind the tunnel": (host, closed_port), "unknown name": ("nonexistent.invalid", 80)}
        dest = target.get(scenario, (host, http_port))
        t0 = time.monotonic()
        if e.proc.poll() is not None:
            client = f"process exited with {e.proc.returncode}"
        else:
            try:
                status, _ = socks_get(e.socks, e.password, dest[0], dest[1], "/", client_timeout)
                client = f"HTTP {status}"
            except OSError as err:
                client = str(err) or type(err).__name__
        took = (time.monotonic() - t0) * 1000
        ready = "n/a"
        if e.kind == "wireproxy" and e.proc.poll() is None:
            ready = "200" if http_ok(e.info, "/readyz") else "not ready"
        alive = "running" if e.proc.poll() is None else f"exited {e.proc.returncode}"
        return {"client": client, "ms": took, "alive": alive, "readyz": ready, "log": e.output(3)}
    finally:
        e.stop()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--sing-box", action="append", required=True, dest="sing_box", help="BIN or LABEL=BIN, repeatable")
    ap.add_argument("--wireproxy", required=True)
    ap.add_argument("--peer", help="sing-box binary for the local WireGuard server (default: the first --sing-box)")
    ap.add_argument("--runs", type=int, default=10)
    ap.add_argument("--failures-only", action="store_true", help="skip the start and memory runs")
    ap.add_argument("--log-level", default="info", help="sing-box's log level (debug shows handshake retries)")
    ap.add_argument("--client-timeout", type=float, default=30, help="seconds a client waits in a failure (200 shows the engine's own)")
    args = ap.parse_args()
    peer_bin = args.peer or args.sing_box[0].split("=", 1)[-1]
    work = tempfile.mkdtemp(prefix="sb1178-")
    keys = {k: keypair(peer_bin) for k in ("server", "client", "other")}
    host = host_address()
    server = http.server.ThreadingHTTPServer((host, 0), Handler)
    http_port = server.server_address[1]
    threading.Thread(target=server.serve_forever, daemon=True).start()
    closed_port = free_port()
    peer_port = free_port(socket.SOCK_DGRAM)
    with open(os.path.join(work, "peer.json"), "w") as f:
        json.dump(peer_config(keys["server"][0], keys["client"][1], peer_port), f)
    peer_log = open(os.path.join(work, "peer.log"), "w")
    peer = subprocess.Popen([peer_bin, "run", "-c", os.path.join(work, "peer.json")], stdout=peer_log, stderr=subprocess.STDOUT)
    time.sleep(1)
    labelled = [b.split("=", 1) if "=" in b else (f"sing-box-{i}", b) for i, b in enumerate(args.sing_box)]
    engines = [Engine(label, b, "sing-box", work, args.log_level) for label, b in labelled]
    engines.append(Engine("wireproxy", args.wireproxy, "wireproxy", work))
    try:
        runs = "failures only" if args.failures_only else f"{args.runs} runs per engine, medians"
        print(f"Host {host}, {os.cpu_count()} CPUs, {runs}; client timeout {args.client_timeout:.0f} s, "
              f"sing-box log level {args.log_level}.\n")
        if not args.failures_only:
            print("| Engine | Binary | Listening (ms) | First answer through the tunnel (ms) | Tyba readiness (ms) | RSS idle (MiB) "
                  "| RSS after 16 MiB (MiB) | Peak RSS (MiB) |")
            print("|---|---|---|---|---|---|---|---|")
            for e in engines:
                rows = [startup(e, keys, peer_port, host, http_port) for _ in range(args.runs)]

                def med(key, scale=1.0):
                    values = [r[key] for r in rows if r[key] is not None]
                    missing = len(rows) - len(values)
                    text = f"{statistics.median(values) / scale:.1f}" if values else "never"
                    return text + (f" ({missing} timed out)" if missing and values else "")

                size = os.path.getsize(e.binary) / 1e6
                ok = all(r["blob_ok"] for r in rows)
                print(f"| {e.name} | {size:.1f} MB | {med('listen')} | {med('first')} | {med('ready')} | {med('rss_idle', 1024)} | "
                      f"{med('rss_load', 1024)} | {med('hwm', 1024)}{'' if ok else ' (download failed)'} |")
            print()
        scenarios = [
            "silent endpoint (nothing on the port)", "wrong server public key", "malformed private key",
            "closed port behind the tunnel", "unknown name",
        ]
        for e in engines:
            print(f"### {e.name}\n")
            print("| Failure | Process | /readyz | Client sees | After (ms) | Last output |")
            print("|---|---|---|---|---|---|")
            for s in scenarios:
                r = failure(e, s, keys, peer_port, host, http_port, closed_port, args.client_timeout)
                log = "<br>".join(line.replace("|", "/")[-160:] for line in r["log"]) or "(none)"
                print(f"| {s} | {r['alive']} | {r['readyz']} | {r['client']} | {r['ms']:.0f} | {log} |")
            print()
    finally:
        peer.terminate()
        peer.wait(5)
        server.shutdown()
        print(f"Configs and logs: {work}", file=sys.stderr)


if __name__ == "__main__":
    main()
