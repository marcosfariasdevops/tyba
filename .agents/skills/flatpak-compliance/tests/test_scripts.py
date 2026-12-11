"""One test class per check script: what it flags and what it lets pass."""

import unittest

from helpers import project

import appdata
import common
import fppage
import manifest
import quotes
import yamlish

APP = "org.example.Devices"
HEAD = f"id: {APP}\nruntime: org.kde.Platform\nruntime-version: '6.8'\nsdk: org.kde.Sdk\ncommand: devices\n"
GOOD_ARGS = "finish-args:\n  - --share=ipc\n  - --socket=wayland\n  - --socket=fallback-x11\n  - --device=dri\n"
GOOD_MODULES = ("modules:\n  - name: devices\n    buildsystem: meson\n    sources:\n      - type: git\n"
                "        url: https://example.org/devices.git\n        tag: v1.0\n        commit: 0123456789abcdef0123456789abcdef01234567\n")


def rules(module, files):
    return [(line, rule) for _, line, rule, _ in sorted(module.scan([project(files)]).findings)]


def yml(body, name=APP + ".yml", head=HEAD, extra=None):
    files = {name: head + body}
    files.update(extra or {})
    return rules(manifest, files)


def args(*lines):
    """Findings for a manifest whose finish-args are `lines`; line numbers count from the first arg (1)."""
    found = yml("finish-args:\n" + "".join(f"  {a}\n" if a.startswith("#") else f"  - {a}\n" for a in lines) + GOOD_MODULES)
    first = HEAD.count("\n") + 2
    return [(line - first + 1, rule) for line, rule in found]


class YamlTest(unittest.TestCase):
    def test_reads_what_manifests_use(self):
        doc = yamlish.Reader(
            "id: a.b.c  # trailing\nlist:\n- one\n- 'two # not a comment'\nflow: [x, \"y\", {k: v}]\n"
            "nested:\n  - name: m\n    opts:\n      - -Dx=1\n    cmd: |\n      echo a\n      echo b\n  - inc.json\n"
            "empty:\nquoted: \"a\\tb\"\nnum: 3\nyes: true\n").document()
        self.assertEqual(doc["id"], "a.b.c")
        self.assertEqual(doc["list"], ["one", "two # not a comment"])
        self.assertEqual(doc["flow"], ["x", "y", {"k": "v"}])
        self.assertEqual(doc["nested"], [{"name": "m", "opts": ["-Dx=1"], "cmd": "echo a\necho b\n"}, "inc.json"])
        self.assertEqual((doc["empty"], doc["quoted"], doc["num"], doc["yes"]), (None, "a\tb", 3, True))

    def test_block_scalar_in_a_sequence_and_folded(self):
        doc = yamlish.Reader("cmds:\n  - |\n    a\n    b\n  - >-\n    c\n    d\nnext: 1\n").document()
        self.assertEqual(doc, {"cmds": ["a\nb\n", "c d"], "next": 1})

    def test_json_with_comments(self):
        self.assertEqual(yamlish.load_json('{\n  // c\n  "a": "x//y", /* b */ "b": 1\n}'), {"a": "x//y", "b": 1})

    def test_unsupported_yaml_raises(self):
        with self.assertRaises(ValueError):
            yamlish.Reader("a: *ref\n").document()


class AppIdTest(unittest.TestCase):
    def test_clean_manifest(self):
        self.assertEqual(yml(GOOD_ARGS + GOOD_MODULES), [])

    def test_missing_id(self):
        self.assertIn((1, "ID-01"), yml(GOOD_ARGS + GOOD_MODULES, name="x.yml", head=HEAD.replace(f"id: {APP}\n", "")))

    def test_syntax(self):
        for bad in ("org.example", "org.ex-ample.App", "org.2example.App", "a.b.c.d.e.f"):
            found = yml(GOOD_ARGS + GOOD_MODULES, name=bad + ".yml", head=HEAD.replace(APP, bad))
            self.assertIn("ID-02", [r for _, r in found], bad)
        ok = "org.example.My-App"
        self.assertEqual(yml(GOOD_ARGS + GOOD_MODULES, name=ok + ".yml", head=HEAD.replace(APP, ok)), [])

    def test_code_hosting(self):
        for bad in ("com.github.user.App", "io.github.App"):
            found = yml(GOOD_ARGS + GOOD_MODULES, name=bad + ".yml", head=HEAD.replace(APP, bad))
            self.assertIn("ID-03", [r for _, r in found], bad)
        ok = "io.github.user.App"
        self.assertEqual(yml(GOOD_ARGS + GOOD_MODULES, name=ok + ".yml", head=HEAD.replace(APP, ok)), [])

    def test_file_name_generic_end_and_case(self):
        self.assertIn((1, "ID-04"), yml(GOOD_ARGS + GOOD_MODULES, name="manifest.yml"))
        bad = "org.example.desktop"
        self.assertIn("ID-05", [r for _, r in yml(GOOD_ARGS + GOOD_MODULES, name=bad + ".yml", head=HEAD.replace(APP, bad))])
        bad = "org.Example.App"
        self.assertIn("ID-06", [r for _, r in yml(GOOD_ARGS + GOOD_MODULES, name=bad + ".yml", head=HEAD.replace(APP, bad))])


class TopLevelTest(unittest.TestCase):
    def test_command(self):
        self.assertIn("MAN-01", [r for _, r in yml(GOOD_ARGS + GOOD_MODULES, head=HEAD.replace("command: devices", "command: /app/bin/devices"))])
        self.assertIn("MAN-01", [r for _, r in yml(GOOD_ARGS + GOOD_MODULES, head=HEAD.replace("command: devices\n", ""))])

    def test_modules_branch_finish_args(self):
        self.assertIn("MAN-02", [r for _, r in yml(GOOD_ARGS)])
        self.assertIn("MAN-03", [r for _, r in yml("branch: stable\n" + GOOD_ARGS + GOOD_MODULES)])
        self.assertIn("MAN-06", [r for _, r in yml(GOOD_MODULES)])

    def test_build_network_and_debug_cleanup(self):
        body = GOOD_ARGS + "build-options:\n  build-args:\n    - --share=network\ncleanup:\n  - /lib/debug\n" + GOOD_MODULES
        self.assertEqual(sorted({r for _, r in yml(body)}), ["MAN-04", "MAN-05"])

    def test_extension_needs_no_command_or_finish_args(self):
        head = "id: org.example.Devices.Plugin\nbuild-extension: true\nruntime: org.example.Devices\n"
        self.assertEqual(yml(GOOD_MODULES, name="org.example.Devices.Plugin.yml", head=head), [])

    def test_json_manifest(self):
        text = ('{\n  "app-id": "%s",\n  "runtime": "org.gnome.Platform",\n  "command": "devices",\n'
                '  "finish-args": ["--share=ipc", "--socket=x11"],\n  "modules": [{"name": "m", "sources": [\n'
                '    {"type": "archive", "url": "https://x/y.tar.xz", "md5": "abc"}]}]\n}\n' % APP)
        self.assertEqual(rules(manifest, {APP + ".json": text}), [(7, "MOD-03")])


class SourcesTest(unittest.TestCase):
    def mod(self, sources, extra=""):
        return [r for _, r in yml(GOOD_ARGS + "modules:\n  - name: m\n" + extra + "    sources:\n" + sources)]

    def test_git_pinning(self):
        self.assertIn("MOD-01", self.mod("      - type: git\n        url: https://x/y.git\n        branch: main\n"))
        self.assertIn("MOD-01", self.mod("      - type: git\n        url: https://x/y.git\n"))
        self.assertIn("MOD-01", self.mod("      - type: git\n        url: git@x:y.git\n        commit: abc\n"))
        self.assertEqual(self.mod("      - type: git\n        url: https://x/y.git\n        tag: v1\n"), ["MOD-02"])

    def test_checksums_dest_filename_and_dir(self):
        self.assertEqual(self.mod("      - type: archive\n        url: https://x/y.tar.xz\n"), ["MOD-03"])
        self.assertEqual(self.mod("      - type: file\n        url: https://x/y\n        sha1: abc\n"), ["MOD-03"])
        self.assertEqual(self.mod("      - type: file\n        url: https://x/y\n        sha256: abc\n        dest-filename: a/b\n"), ["MOD-04"])
        self.assertEqual(self.mod("      - type: dir\n        path: ..\n"), ["MOD-05"])

    def test_stacked_git_and_autotools_debug(self):
        git = "      - type: git\n        url: https://x/{0}.git\n        commit: abc\n"
        self.assertEqual(self.mod(git.format("a") + git.format("b")), ["MOD-06"])
        self.assertEqual(self.mod(git.format("a") + git.format("b") + "        dest: sub\n"), [])
        self.assertEqual(self.mod(git.format("a"), "    config-opts:\n      - --enable-debug=no\n"), ["MOD-07"])
        self.assertEqual(self.mod(git.format("a"), "    buildsystem: meson\n    config-opts:\n      - --enable-debug=no\n"), [])

    def test_included_module_file_is_checked_in_its_own_file(self):
        found = manifest.scan([project({
            APP + ".yml": HEAD + GOOD_ARGS + "modules:\n  - libs/lib.json\n",
            "libs/lib.json": '{\n  "name": "lib",\n  "sources": [\n    {"type": "dir", "path": "."}\n  ]\n}\n'})]).findings
        self.assertEqual([(p.rsplit("/", 2)[-2:], ln, r) for p, ln, r, _ in found], [(["libs", "lib.json"], 4, "MOD-05")])


class FinishArgsTest(unittest.TestCase):
    def test_display_sockets(self):
        self.assertEqual(args("--share=ipc", "--socket=x11", "--socket=fallback-x11", "--socket=wayland"), [(2, "SOCK-03"), (3, "SOCK-01")])
        self.assertEqual(args("--share=ipc", "--socket=fallback-x11"), [(2, "SOCK-02")])
        self.assertEqual(args("--socket=wayland"), [(1, "SOCK-03")])
        self.assertEqual(args("--socket=x11"), [(1, "SOCK-04")])
        self.assertEqual(args("--share=ipc", "--socket=x11"), [])

    def test_buses_and_denials(self):
        self.assertEqual(args("--socket=session-bus", "--socket=system-bus"), [(1, "SOCK-05"), (2, "SOCK-05")])
        self.assertEqual(args("--nosocket=x11", "--nodevice=dri", "--unshare=ipc"), [(1, "SOCK-06"), (2, "SOCK-06"), (3, "SOCK-06")])

    def test_devices(self):
        self.assertEqual(args("--device=all"), [(1, "DEV-01")])
        self.assertEqual(args("--device=dri", "# why: webcams and DVD drives", "--device=all"), [])
        self.assertEqual(args("--device=input"), [(1, "DEV-02")])
        self.assertEqual(args("--device=input", "--require-version=1.16.0"), [])
        self.assertEqual(args("--device=usb", "--device-if=all:!has-usb-device"), [])

    def test_filesystem(self):
        self.assertEqual(args("--filesystem=host-root:ro"), [(1, "FS-01")])
        self.assertEqual(args("--filesystem=home"), [(1, "FS-02")])
        self.assertEqual(args("--filesystem=home  # why: a file manager"), [])
        self.assertEqual(args("--filesystem=home:ro", "--filesystem=host:ro"), [(1, "FS-02"), (1, "FS-03"), (2, "FS-02")])
        self.assertEqual(args("--filesystem=/home/me/x"), [(1, "FS-04")])
        self.assertEqual(args("--filesystem=/run/media/me", "--filesystem=/run/media:ro"), [(1, "FS-05")])
        self.assertEqual(args("--filesystem=/usr/share/x:ro"), [(1, "FS-06")])
        self.assertEqual(args("--filesystem=xdg-config", "--filesystem=~/.local/share:ro", "--filesystem=xdg-config/kdeglobals:ro"),
                         [(1, "FS-07"), (2, "FS-07")])
        self.assertEqual(args("--filesystem=~/.themes:ro", "--filesystem=xdg-config/systemd"), [(1, "FS-08"), (2, "FS-09")])
        self.assertEqual(args("--filesystem=xdg-download", "--filesystem=xdg-run/pipewire-0"), [])

    def test_dbus(self):
        self.assertEqual(args("--talk-name=org.freedesktop.portal.Desktop"), [(1, "DBUS-01")])
        self.assertEqual(args(f"--own-name={APP}", f"--own-name=org.mpris.MediaPlayer2.{APP}", f"--talk-name={APP}.Helper"),
                         [(1, "DBUS-02"), (2, "DBUS-02"), (3, "DBUS-02")])
        self.assertEqual(args("--talk-name=org.freedesktop.Flatpak"), [(1, "DBUS-03")])
        self.assertEqual(args("--talk-name=org.kde.*", "--system-talk-name=org.freedesktop.*"), [(1, "DBUS-04"), (2, "DBUS-04")])
        self.assertEqual(args("--talk-name=org.freedesktop.DBus"), [(1, "DBUS-05")])
        self.assertEqual(args("--talk-name=org.freedesktop.Secrets", "--talk-name=org.freedesktop.secrets"), [(1, "DBUS-06")])
        self.assertEqual(args("--talk-name=org.gtk.vfs", "--talk-name=org.gtk.vfs.*"), [(1, "DBUS-07")])
        self.assertEqual(args("--system-own-name=org.example.X", "--no-talk-name=org.x.Y"), [(1, "DBUS-08"), (2, "DBUS-09")])
        self.assertEqual(args("--system-talk-name=org.freedesktop.impl.portal.Desktop"), [(1, "DBUS-10")])
        self.assertEqual(args("--talk-name=org.kde.plasmashell"), [(1, "DBUS-11")])
        self.assertEqual(args("--talk-name=org.kde.StatusNotifierWatcher", "--system-talk-name=org.freedesktop.UPower"), [])

    def test_metadata(self):
        self.assertEqual(args("--metadata=X-DConf=migrate-path=/org/example/Devices/"), [])
        self.assertEqual(args("--metadata=X-Foo=bar"), [(1, "PERM-01")])


GOOD_META = f"""<?xml version="1.0" encoding="UTF-8"?>
<component type="desktop-application">
  <id>{APP}</id>
  <metadata_license>CC0-1.0</metadata_license>
  <project_license>GPL-3.0-or-later</project_license>
  <developer id="org.example"><name>Example</name></developer>
  <launchable type="desktop-id">{APP}.desktop</launchable>
  <screenshots><screenshot type="default"><image>https://example.org/s.png</image></screenshot></screenshots>
  <content_rating type="oars-1.1"/>
  <releases><release version="1.0" date="2026-01-01"/></releases>
</component>
"""
DESKTOP = f"[Desktop Entry]\nType=Application\nName=Devices\nExec=devices %U\nIcon={APP}\n"


class AppDataTest(unittest.TestCase):
    def files(self, **over):
        files = {f"{APP}.yml": HEAD + GOOD_ARGS + GOOD_MODULES, f"data/{APP}.metainfo.xml": GOOD_META, f"data/{APP}.desktop": DESKTOP}
        files.update(over)
        return files

    def test_clean(self):
        self.assertEqual(rules(appdata, self.files()), [])

    def test_desktop_file(self):
        bad = DESKTOP.replace("Exec=devices", "Exec=flatpak run org.example.Devices").replace(f"Icon={APP}", "Icon=devices") + "NoDisplay=true\n"
        self.assertEqual(rules(appdata, self.files(**{f"data/{APP}.desktop": bad})), [(4, "DESK-01"), (5, "DESK-02"), (6, "DESK-03")])
        ok = DESKTOP.replace(f"Icon={APP}", f"Icon={APP}-symbolic.svg") + "NoDisplay=true\nTerminal=true\n"
        self.assertEqual(rules(appdata, self.files(**{f"data/{APP}.desktop": ok})), [])

    def test_metainfo_missing_for_the_manifest(self):
        files = self.files()
        del files[f"data/{APP}.metainfo.xml"]
        self.assertEqual(rules(appdata, files), [(1, "META-01")])

    def test_metainfo_contents(self):
        bare = f'<?xml version="1.0"?>\n<component type="desktop-application">\n  <id>{APP}</id>\n  <releases><release version="1"/></releases>\n</component>\n'
        found = [r for _, r in rules(appdata, self.files(**{f"data/{APP}.metainfo.xml": bare}))]
        self.assertEqual(sorted(found), ["META-02", "META-03", "META-04", "META-05", "META-06", "META-06", "META-07"])

    def test_svg_screenshot_and_proprietary_licence(self):
        meta = GOOD_META.replace("s.png", "s.svg").replace("GPL-3.0-or-later", "LicenseRef-proprietary")
        self.assertEqual(rules(appdata, self.files(**{f"data/{APP}.metainfo.xml": meta})), [(5, "META-06"), (8, "META-03")])


class HelpersTest(unittest.TestCase):
    def test_documented(self):
        lines = ["finish-args:", "  # why: reason", "  # more", "  - --filesystem=home", "  - --x  # why: inline", "  - --y"]
        self.assertTrue(common.documented(lines, 4))
        self.assertTrue(common.documented(lines, 5))
        self.assertFalse(common.documented(lines, 6))

    def test_line_of_matches_whole_tokens(self):
        lines = ["- --filesystem=home:ro", "- --filesystem=home"]
        self.assertEqual(common.line_of(lines, "--filesystem=home"), 2)

    def test_quote_normalization(self):
        self.assertEqual(quotes.normalize("Use ``--socket=x11`` and [the guide](https://x/y) — *now*"), "use --socket=x11 and the guide — now")

    def test_page_urls(self):
        self.assertEqual(fppage.resolve("https://docs.flatpak.org/en/latest/sandbox-permissions.html#d-bus-access"),
                         ("https://docs.flatpak.org/en/latest/_sources/sandbox-permissions.rst.txt", False))
        self.assertEqual(fppage.resolve("https://flatpak.github.io/xdg-desktop-portal/docs/doc-org.freedesktop.portal.Usb.html")[0],
                         "https://flatpak.github.io/xdg-desktop-portal/docs/_sources/doc-org.freedesktop.portal.Usb.rst.txt")
        self.assertEqual(fppage.resolve("https://docs.flathub.org/docs/for-app-authors/linter"), ("https://docs.flathub.org/docs/for-app-authors/linter", True))


if __name__ == "__main__":
    unittest.main()
