#!/usr/bin/env python3
"""The desktop file and the MetaInfo file, as Flathub's linter reads them:

  DESK-01  `Exec` holds `flatpak run`
  DESK-02  `Icon` is not the app ID (`$ID`, `$ID.foo`, `$ID-foo`, with an
           optional .svg/.svgz/.png)
  DESK-03  `Hidden=true`, or `NoDisplay=true` without `Terminal=true`
  META-01  a manifest's app ID has no MetaInfo file with that `<id>`
           (reported for the project)
  META-02  no `<launchable type="desktop-id">` naming `<id>.desktop`
  META-03  no screenshot image, or an SVG one
  META-04  no `<content_rating>`
  META-05  no `<release>`, or one without `version` or `date`/`timestamp`
  META-06  no `<project_license>` or `<metadata_license>`, or
           `LicenseRef-proprietary` without `=<URL>`
  META-07  no `<developer>` with a `<name>`

A desktop file's app ID is its file name; a MetaInfo file's is its `<id>`.
`.in` templates are read too. MetaInfo checks apply to
`desktop-application` (and the older `desktop`) components.

    appdata.py [paths...]
"""

import os
import re
import sys
import xml.parsers.expat

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))  # python3 -I drops the script directory

import common
import manifest


def desktop_files(paths):
    for path in common.files(paths, (".desktop", ".desktop.in")):
        if not common.is_test(path):
            yield path


def metainfo_files(paths):
    for path in common.files(paths, (".xml", ".in")):
        if re.search(r"\.(?:metainfo|appdata)\.xml(?:\.in)*$", os.path.basename(path)) and not common.is_test(path):
            yield path


def desktop_entry(text):
    """{key: (value, line)} of the [Desktop Entry] group."""
    out, group = {}, None
    for n, line in enumerate(text.splitlines(), 1):
        s = line.strip()
        if s.startswith("["):
            group = s
        elif group == "[Desktop Entry]" and "=" in s and not s.startswith("#"):
            k, v = s.split("=", 1)
            out.setdefault(k.strip().lstrip("_"), (v.strip(), n))
    return out


def icon_ok(icon, app_id):
    icon = re.sub(r"\.(svgz?|png)$", "", icon)
    return icon == app_id or icon.startswith(app_id + ".") or icon.startswith(app_id + "-")


def parse_xml(text):
    """[(path of tags, attrs, text, line)] for every element; None when not XML."""
    out, stack = [], []
    p = xml.parsers.expat.ParserCreate()

    def start(tag, attrs):
        stack.append([tag.lstrip("_"), attrs, [], p.CurrentLineNumber])

    def end(_tag):
        tag, attrs, buf, line = stack.pop()
        out.append(("/".join([s[0] for s in stack] + [tag]), attrs, "".join(buf).strip(), line))

    def data(d):
        if stack:
            stack[-1][2].append(d)

    p.StartElementHandler, p.EndElementHandler, p.CharacterDataHandler = start, end, data
    try:
        p.Parse(text, True)
    except xml.parsers.expat.ExpatError:
        return None
    return out


def check_desktop(report, path):
    app_id = re.sub(r"\.desktop(\.in)?$", "", os.path.basename(path))
    e = desktop_entry(common.read(path))
    if e.get("Type", ("Application",))[0] != "Application":
        return
    if "Exec" in e and re.search(r"\bflatpak\s+run\b", e["Exec"][0]):
        report.add(path, e["Exec"][1], "DESK-01", f"`Exec={e['Exec'][0]}`; Flatpak adds `flatpak run` itself")
    if "Icon" in e and not icon_ok(e["Icon"][0], app_id):
        report.add(path, e["Icon"][1], "DESK-02", f"`Icon={e['Icon'][0]}` is not the app ID `{app_id}`")
    if e.get("Hidden", ("",))[0] == "true":
        report.add(path, e["Hidden"][1], "DESK-03", "`Hidden=true`")
    if e.get("NoDisplay", ("",))[0] == "true" and e.get("Terminal", ("",))[0] != "true":
        report.add(path, e["NoDisplay"][1], "DESK-03", "`NoDisplay=true` on a graphical app")


def check_metainfo(report, path, els):
    comp = next((e for e in els if e[0] == "component"), None)
    if comp is None or comp[1].get("type") not in ("desktop-application", "desktop"):
        return None
    top = comp[3]

    def find(tag):
        return [e for e in els if e[0] == "component/" + tag]

    ids = [e[2] for e in find("id")]
    app_id = ids[0] if ids else None
    launch = [e[2] for e in find("launchable") if e[1].get("type") == "desktop-id"]
    if not launch:
        report.add(path, top, "META-02", "no <launchable type=\"desktop-id\">")
    elif app_id and f"{app_id}.desktop" not in launch:
        line = next(e[3] for e in find("launchable") if e[1].get("type") == "desktop-id")
        report.add(path, line, "META-02", f"<launchable> is {launch[0]}, not {app_id}.desktop")
    images = find("screenshots/screenshot/image")
    if not images:
        report.add(path, top, "META-03", "no <screenshot> with an <image>")
    for e in images:
        if re.search(r"\.svgz?(\?.*)?$", e[2]):
            report.add(path, e[3], "META-03", f"SVG screenshot {e[2]}")
    if not find("content_rating"):
        report.add(path, top, "META-04", "no <content_rating type=\"oars-1.1\">")
    releases = find("releases/release")
    if not releases and not any(e[1].get("type") == "external" for e in find("releases")):
        report.add(path, top, "META-05", "no <release> in <releases>")
    for e in releases:
        if not e[1].get("version") or not (e[1].get("date") or e[1].get("timestamp")):
            report.add(path, e[3], "META-05", "<release> without `version` and `date`")
    lic = find("project_license")
    if not lic:
        report.add(path, top, "META-06", "no <project_license>")
    elif "LicenseRef-proprietary" in lic[0][2] and not re.search(r"LicenseRef-proprietary=https?://", lic[0][2]):
        report.add(path, lic[0][3], "META-06", "`LicenseRef-proprietary` without `=<URL>` of the licence")
    if not find("metadata_license"):
        report.add(path, top, "META-06", "no <metadata_license>")
    if not find("developer/name"):
        report.add(path, top, "META-07", "no <developer> with a <name>")
    return app_id


def scan(paths):
    report = common.Report()
    for path in desktop_files(paths):
        check_desktop(report, path)
    ids = set()
    for path in metainfo_files(paths):
        els = parse_xml(common.read(path))
        if els:
            app_id = check_metainfo(report, path, els)
            if app_id:
                ids.add(app_id)
    for f in manifest.manifests(paths):
        app_id = f.data.get("id") or f.data.get("app-id")
        if isinstance(app_id, str) and not f.data.get("build-extension") and app_id not in ids:
            report.add(f.path, common.line_of(f.lines, app_id), "META-01", f"no MetaInfo file with <id>{app_id}</id> in the project")
    return report


def main(argv):
    return scan(common.main_paths(argv)).emit()


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
