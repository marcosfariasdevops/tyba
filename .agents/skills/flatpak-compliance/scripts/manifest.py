#!/usr/bin/env python3
"""Flatpak manifest checks, per manifest (a `.json`, `.yaml` or `.yml` file
whose top level has `id` or `app-id`, or `runtime` and `modules`). Modules and
sources included by file name are followed and checked in their own file.

  ID-01..06   the app ID: set, its syntax, code-hosting prefixes, the file
              name, generic endings, a lower-case domain
  MAN-01..06  `command`, `modules`, `branch`, network in `build-args`,
              `/lib/debug` in `cleanup`, `finish-args`
  MOD-01..07  sources: git pinning, `tag` without `commit`, checksums,
              `dest-filename`, `type: dir`, stacked git sources, autotools
              `--enable-debug=no`
  SOCK, DEV, FS, DBUS, PERM   `finish-args` (references/permissions.md)

A finish-arg Flathub grants on a stated reason (`should` rules: DEV-01, FS-02,
FS-07, FS-08, FS-09, DBUS-03, DBUS-11) passes when a `why:` comment is on its
line or directly above it.

    manifest.py [paths...]
"""

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import common
import yamlish

EXTS = (".json", ".yaml", ".yml")
HOSTING = {"com.github.": "io.github.", "com.gitlab.": "io.gitlab.", "org.codeberg.": "page.codeberg.", "org.framagit.": "io.frama."}
HOSTED = ("io.github.", "io.gitlab.", "page.codeberg.", "io.frama.")
RESERVED = ("/.flatpak-info", "/app", "/bin", "/dev", "/etc", "/lib", "/lib32", "/lib64", "/proc", "/root", "/run/flatpak", "/run/host", "/sbin", "/usr")
JUSTIFIABLE = {"DEV-01", "FS-02", "FS-07", "FS-08", "FS-09", "DBUS-03", "DBUS-11"}


class File:
    def __init__(self, path):
        self.path = path
        self.text = common.read(path)
        self.lines = self.text.splitlines()
        self.data = yamlish.load(self.text, not path.endswith(".json"))

    def line(self, needle, start=1):
        return common.line_of(self.lines, needle, start)


def load(path):
    try:
        return File(path)
    except (ValueError, OSError):
        return None


def is_manifest(data):
    return isinstance(data, dict) and ("id" in data or "app-id" in data or ("runtime" in data and "modules" in data))


def manifests(paths):
    for path in common.files(paths, EXTS):
        if common.is_test(path) or os.path.basename(path) in ("package.json", "package-lock.json", "flathub.json"):
            continue
        f = load(path)
        if f and is_manifest(f.data):
            yield f


def fs_matches(value, prefix):
    """`--filesystem=value` names `prefix` or a path under it (any :mode)."""
    path = value.split(":", 1)[0].rstrip("/")
    return path == prefix or path.startswith(prefix + "/")


def fs_is(value, path):
    return value.split(":", 1)[0].rstrip("/") == path


class Check:
    def __init__(self, report):
        self.report = report

    def add(self, f, line, rule, msg):
        if rule in JUSTIFIABLE and common.documented(f.lines, line):
            return
        self.report.add(f.path, line, rule, msg)

    # the manifest as a whole

    def manifest(self, f):
        d = f.data
        app_id = d.get("id") or d.get("app-id")
        top = 1
        is_app = not d.get("build-extension") and not d.get("build-runtime")
        if not isinstance(app_id, str) or not app_id:
            self.add(f, top, "ID-01", "no `id` (or `app-id`)")
        else:
            self.app_id(f, app_id)
        if is_app:
            cmd = d.get("command")
            if not cmd:
                self.add(f, top, "MAN-01", "no `command`")
            elif "/" in str(cmd):
                self.add(f, f.line("command"), "MAN-01", f"`command` is a path ({cmd}); name the binary in /app/bin")
            if "branch" in d:
                self.add(f, f.line("branch"), "MAN-03", "top-level `branch` in an app manifest; Flathub sets it")
            if not d.get("finish-args"):
                self.add(f, top, "MAN-06", "no `finish-args`")
        if not d.get("modules"):
            self.add(f, top, "MAN-02", "no `modules`")
        self.build_options(f, d, "the manifest")
        self.cleanup(f, d, "the manifest")
        self.finish_args(f, d.get("finish-args") or [], app_id if isinstance(app_id, str) else None)
        self.modules(f, d.get("modules") or [], set())

    def app_id(self, f, app_id):
        line = f.line(app_id)
        comps = app_id.split(".")
        if len(app_id) > 255 or not 3 <= len(comps) <= 5:
            self.add(f, line, "ID-02", f"`{app_id}` has {len(comps)} components; use 3 to 5 (and at most 255 characters)")
        for i, c in enumerate(comps):
            ok = r"[A-Za-z_][A-Za-z0-9_-]*" if i == len(comps) - 1 else r"[A-Za-z_][A-Za-z0-9_]*"
            if not re.fullmatch(ok, c):
                self.add(f, line, "ID-02", f"component `{c}` of `{app_id}`: only [A-Za-z0-9_], no leading digit, a dash only in the last component")
        for bad, good in HOSTING.items():
            if app_id.startswith(bad):
                self.add(f, line, "ID-03", f"`{bad}` is reserved for the platform's own projects; use `{good}`")
        if app_id.startswith(HOSTED) and len(comps) < 4:
            self.add(f, line, "ID-03", f"a code-hosting ID needs at least 4 components: `{app_id}`")
        stem = re.sub(r"\.(json|ya?ml)$", "", os.path.basename(f.path))
        if stem != app_id:
            self.add(f, line, "ID-04", f"file name `{os.path.basename(f.path)}` does not match the app ID `{app_id}`")
        if comps[-1] in ("desktop", "app", "linux") and len(comps) > 1:
            self.add(f, line, "ID-05", f"`{app_id}` ends in the generic `.{comps[-1]}`")
        domain = comps[:3] if app_id.startswith(HOSTED) else comps[:2]
        for c in domain:
            if c != c.lower():
                self.add(f, line, "ID-06", f"domain component `{c}` of `{app_id}` is not lower case")

    def build_options(self, f, holder, where):
        opts = holder.get("build-options") or {}
        if not isinstance(opts, dict):
            return
        sets = [opts] + [v for v in (opts.get("arch") or {}).values() if isinstance(v, dict)]
        for o in sets:
            for a in o.get("build-args") or []:
                if a == "--share=network":
                    self.add(f, f.line("--share=network"), "MAN-04", f"`--share=network` in the build-args of {where}")

    def cleanup(self, f, holder, where):
        for c in holder.get("cleanup") or []:
            if isinstance(c, str) and (c.rstrip("/") == "/lib/debug" or c.startswith("/lib/debug/")):
                self.add(f, f.line(c), "MAN-05", f"`{c}` in the cleanup of {where}")

    # modules and sources

    def modules(self, f, modules, seen, start=1):
        for m in modules:
            if isinstance(m, str):
                self.include(f, m, seen, self.modules_of_file)
                continue
            if not isinstance(m, dict):
                continue
            name = m.get("name", "?")
            where = f"module `{name}`"
            mline = f.line(str(name), start) if name != "?" else start
            self.build_options(f, m, where)
            self.cleanup(f, m, where)
            if m.get("buildsystem", "autotools") == "autotools":
                for o in m.get("config-opts") or []:
                    if o == "--enable-debug=no":
                        self.add(f, f.line("--enable-debug=no", mline), "MOD-07", f"{where} passes `--enable-debug=no`")
            self.sources(f, m.get("sources") or [], where, mline, seen)
            self.modules(f, m.get("modules") or [], seen, mline)

    def modules_of_file(self, inc):
        d = inc.data
        if isinstance(d, dict):
            self.modules(inc, [d], set())
        elif isinstance(d, list):
            self.modules(inc, d, set())

    def include(self, f, rel, seen, then):
        path = os.path.normpath(os.path.join(os.path.dirname(f.path), rel))
        if path in seen or not os.path.isfile(path):
            return
        seen.add(path)
        inc = load(path)
        if inc:
            then(inc)

    def sources(self, f, sources, where, mline, seen):
        gits = []
        for s in sources:
            if isinstance(s, str):
                self.include(f, s, seen, lambda inc: self.sources(inc, inc.data if isinstance(inc.data, list) else [inc.data], where, 1, set()))
                continue
            if not isinstance(s, dict):
                continue
            kind = s.get("type")
            anchor = s.get("url") or s.get("path") or kind or ""
            line = f.line(str(anchor), mline) if anchor else mline
            if kind == "git":
                gits.append(s.get("dest"))
                self.git(f, s, where, line)
            if kind in ("archive", "file"):
                if "md5" in s or "sha1" in s:
                    algo = "md5" if "md5" in s else "sha1"
                    self.add(f, f.line(algo, line), "MOD-03", f"{where}: `{algo}` checksum; use sha256 or sha512")
                elif s.get("url") and not (s.get("sha256") or s.get("sha512")):
                    self.add(f, line, "MOD-03", f"{where}: remote {kind} source without sha256 or sha512")
            dest_name = s.get("dest-filename")
            if isinstance(dest_name, str) and "/" in dest_name:
                self.add(f, f.line(dest_name, line), "MOD-04", f"{where}: `dest-filename` is a path ({dest_name})")
            if kind == "dir":
                self.add(f, line, "MOD-05", f"{where} has a `type: dir` source")
        dests = [d.rstrip("/") if isinstance(d, str) else "" for d in gits]
        if len(dests) != len(set(dests)):
            self.add(f, mline, "MOD-06", f"{where} stacks git sources in the same `dest`")

    def git(self, f, s, where, line):
        url = s.get("url")
        if not url:
            self.add(f, line, "MOD-01", f"{where}: git source without `url`")
        elif not re.match(r"https?://", str(url)):
            self.add(f, line, "MOD-01", f"{where}: git `url` is not http(s): {url}")
        commit, tag, branch = s.get("commit"), s.get("tag"), s.get("branch")
        hashlike = isinstance(branch, str) and re.fullmatch(r"[0-9a-f]{40}", branch)
        if branch and not hashlike:
            self.add(f, f.line(str(branch), line), "MOD-01", f"{where}: git source follows branch `{branch}`; pin a `commit` (and `tag`)")
        elif not commit and not tag and not hashlike:
            self.add(f, line, "MOD-01", f"{where}: git source without `commit` or `tag`")
        if tag and not commit:
            self.add(f, f.line(str(tag), line), "MOD-02", f"{where}: git `tag: {tag}` without its `commit`")

    # finish-args

    def finish_args(self, f, args, app_id):
        perms = {}
        for a in args:
            if not isinstance(a, str):
                continue
            m = re.match(r"--([a-z-]+)(?:=(.*))?$", a)
            if m:
                perms.setdefault(m.group(1), []).append((m.group(2) or "", f.line(a)))

        def vals(kind):
            return [v for v, _ in perms.get(kind, [])]

        def at(kind, value):
            return next((ln for v, ln in perms.get(kind, []) if v == value), 1)

        sockets = vals("socket")
        if "x11" in sockets and "fallback-x11" in sockets:
            self.add(f, at("socket", "fallback-x11"), "SOCK-01", "both `--socket=x11` and `--socket=fallback-x11`")
        if "fallback-x11" in sockets and "wayland" not in sockets:
            self.add(f, at("socket", "fallback-x11"), "SOCK-02", "`--socket=fallback-x11` without `--socket=wayland`")
        if "x11" in sockets and "wayland" in sockets:
            self.add(f, at("socket", "x11"), "SOCK-03", "`--socket=x11` with `--socket=wayland`; use `--socket=fallback-x11`")
        if "wayland" in sockets and "x11" not in sockets and "fallback-x11" not in sockets:
            self.add(f, at("socket", "wayland"), "SOCK-03", "Wayland only; add `--socket=fallback-x11` if the app runs on X11")
        if ("x11" in sockets or "fallback-x11" in sockets) and "ipc" not in vals("share"):
            self.add(f, at("socket", "x11" if "x11" in sockets else "fallback-x11"), "SOCK-04", "an X11 socket without `--share=ipc`")
        for bus in ("session-bus", "system-bus"):
            if bus in sockets:
                self.add(f, at("socket", bus), "SOCK-05", f"`--socket={bus}` gives the whole bus")
        for kind in ("nosocket", "nodevice", "unshare"):
            for v, ln in perms.get(kind, []):
                self.add(f, ln, "SOCK-06", f"`--{kind}={v}` in finish-args")

        devices = vals("device")
        conds = vals("device-if")
        if "all" in devices:
            self.add(f, at("device", "all"), "DEV-01", "`--device=all`; ask for the device class or use the USB portal")
        for dev in ("input", "usb"):
            fallback = (dev == "input" and "all:!has-input-device" in conds) or (dev == "usb" and ("all:!has-usb-device" in conds or "usb:!has-usb-portal" in conds))
            if dev in devices and not fallback:
                req = vals("require-version")
                if not req or not version_at_least(req[0], (1, 16, 0)):
                    self.add(f, at("device", dev), "DEV-02", f"`--device={dev}` without `--require-version=1.16.0` (or newer) or a conditional fallback")

        fs = perms.get("filesystem", [])
        values = [v for v, _ in fs]
        for v, ln in fs:
            path = v.split(":", 1)[0].rstrip("/")
            if path == "host-root":
                self.add(f, ln, "FS-01", f"`--filesystem={v}`")
            elif path in ("host", "host-os", "host-etc", "home"):
                self.add(f, ln, "FS-02", f"`--filesystem={v}`; use a portal, an XDG directory or a narrow path")
            if fs_matches(v, "/home") or fs_matches(v, "/var/home"):
                self.add(f, ln, "FS-04", f"`--filesystem={v}`; write it as `~/...` or `home/...`")
            if re.match(r"^/run/media/\w", path) or re.match(r"^/media/\w", path):
                self.add(f, ln, "FS-05", f"`--filesystem={v}` names one device's mount point")
            for r in RESERVED:
                if fs_matches(v, r):
                    self.add(f, ln, "FS-06", f"`--filesystem={v}` is a reserved path")
            if path in ("xdg-config", "xdg-cache", "xdg-data") or any(fs_is(v, p) for p in ("~/.config", "~/.cache", "~/.local", "~/.local/share", "home/.config", "home/.cache", "home/.local", "home/.local/share")):
                self.add(f, ln, "FS-07", f"`--filesystem={v}` grants a whole XDG base directory")
            for legacy in (".icons", ".fonts", ".themes"):
                if fs_matches(v, "~/" + legacy) or fs_matches(v, "home/" + legacy):
                    self.add(f, ln, "FS-08", f"`--filesystem={v}` is a legacy path")
            if fs_matches(v, "~/.config/systemd") or fs_matches(v, "home/.config/systemd") or fs_matches(v, "xdg-config/systemd"):
                self.add(f, ln, "FS-09", f"`--filesystem={v}`")
        for a, b in (("home", "host"), ("home:ro", "host:ro"), ("home:rw", "host:rw")):
            if a in values and b in values:
                self.add(f, next(ln for v, ln in fs if v == a), "FS-03", f"`--filesystem={a}` with `--filesystem={b}`, which includes it")

        own = lambda name: app_id and (name == app_id or name.startswith(app_id + "."))  # noqa: E731
        mpris = lambda name: app_id and (name == f"org.mpris.MediaPlayer2.{app_id}" or name.startswith(f"org.mpris.MediaPlayer2.{app_id}."))  # noqa: E731
        for v, ln in perms.get("own-name", []):
            if own(v) or mpris(v):
                self.add(f, ln, "DBUS-02", f"`--own-name={v}` is granted by default")
        for v, ln in perms.get("talk-name", []):
            if v.startswith("org.freedesktop.portal."):
                self.add(f, ln, "DBUS-01", f"`--talk-name={v}`: portals are allowed by default")
            if own(v) or mpris(v):
                self.add(f, ln, "DBUS-02", f"`--talk-name={v}` is granted by default")
            if v in ("org.freedesktop.Flatpak", "org.freedesktop.Flatpak.*") or v.startswith("org.freedesktop.Flatpak."):
                self.add(f, ln, "DBUS-03", f"`--talk-name={v}` runs commands on the host")
            if v in ("org.freedesktop.*", "org.gnome.*", "org.kde.*"):
                self.add(f, ln, "DBUS-04", f"`--talk-name={v}` is a wildcard over a desktop namespace")
            if v == "org.freedesktop.DBus" or v.startswith("org.freedesktop.DBus."):
                self.add(f, ln, "DBUS-05", f"`--talk-name={v}`")
            if v == "org.freedesktop.Secrets":
                self.add(f, ln, "DBUS-06", "`org.freedesktop.Secrets`: the name is `org.freedesktop.secrets`")
            if v == "org.gtk.vfs":
                self.add(f, ln, "DBUS-07", "`--talk-name=org.gtk.vfs` names no service; use `org.gtk.vfs.*`")
            if v == "org.kde.plasmashell" or v.startswith("org.kde.plasmashell.") or v.startswith("org.kde.KWin"):
                self.add(f, ln, "DBUS-11", f"`--talk-name={v}` talks to the desktop shell")
        for v, ln in perms.get("system-talk-name", []):
            if v in ("org.freedesktop.*", "org.gnome.*", "org.kde.*"):
                self.add(f, ln, "DBUS-04", f"`--system-talk-name={v}` is a wildcard over a desktop namespace")
            if v == "org.freedesktop.DBus" or v.startswith("org.freedesktop.DBus."):
                self.add(f, ln, "DBUS-05", f"`--system-talk-name={v}`")
            if v.startswith("org.freedesktop.impl.portal."):
                self.add(f, ln, "DBUS-10", f"`--system-talk-name={v}` is a portal backend")
            if mpris(v):
                self.add(f, ln, "DBUS-02", f"`--system-talk-name={v}`")
            if v.startswith("org.kde.KWin") or v.startswith("org.kde.plasmashell"):
                self.add(f, ln, "DBUS-11", f"`--system-talk-name={v}` talks to the desktop shell")
        for v, ln in perms.get("system-own-name", []):
            self.add(f, ln, "DBUS-08", f"`--system-own-name={v}`")
        for kind in ("no-talk-name", "no-system-talk-name"):
            for v, ln in perms.get(kind, []):
                self.add(f, ln, "DBUS-09", f"`--{kind}={v}`")
        for v, ln in perms.get("metadata", []):
            if not v.startswith("X-DConf=migrate-path=/"):
                self.add(f, ln, "PERM-01", f"`--metadata={v}`; only `X-DConf=migrate-path=` is allowed")


def version_at_least(v, want):
    try:
        return tuple(int(x) for x in v.split(".")[:3]) >= want
    except ValueError:
        return False


def scan(paths):
    report = common.Report()
    check = Check(report)
    for f in manifests(paths):
        check.manifest(f)
    return report


def main(argv):
    return scan(common.main_paths(argv)).emit()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
