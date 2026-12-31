#!/bin/sh
# Bundles the flag of every country (ISO 3166-1 alpha-2) as an Android vector drawable, from country-flag-icons (MIT,
# credited in About): downloads its npm tarball at a pinned version into a fresh temp directory, verifies the pinned
# checksum, and converts each 3x2 SVG to app/ui-core/src/commonMain/composeResources/drawable/flag_<cc>.xml.
# The package is untrusted data: it is only unpacked and read, never run. Needs curl, tar, sha256sum and python3.
#   sh scripts/dev/flags.sh
set -eu
cd "$(dirname "$0")/../.."
repo=$(pwd)

VERSION=1.6.20
SHA256=0b003c0984b53e12a870f0b9a2ccd9821c588c505cf18d7938dabec3ae669808
# why: the package also ships flags for codes that are not ISO 3166-1 assigned (the EU, Kosovo, Ascension, ...)
SKIP="AC EU IC TA XA XC XK XO"

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/dl" "$tmp/src"
curl -sSfL -o "$tmp/dl/pkg.tgz" "https://registry.npmjs.org/country-flag-icons/-/country-flag-icons-$VERSION.tgz"
(cd "$tmp/dl" && echo "$SHA256  pkg.tgz" | sha256sum -c -)
tar -xzf "$tmp/dl/pkg.tgz" -C "$tmp/src" package/3x2

out=$repo/app/ui-core/src/commonMain/composeResources/drawable
python3 -I - "$tmp/src/package/3x2" "$out" "$SKIP" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

src, out, skip = Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3].split()
NAMED = {"gold": "#FFD700", "green": "#008000", "red": "#FF0000", "black": "#000000", "white": "#FFFFFF"}
NS = "{http://www.w3.org/2000/svg}"


def num(v):
    s = ("%.3f" % v).rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def color(v):
    v = NAMED.get(v, v)
    if not v.startswith("#"):
        raise ValueError("unsupported colour " + v)
    h = v[1:]
    if len(h) == 3:
        h = "".join(c * 2 for c in h)
    return "#FF" + h.upper()


def shape(el):
    tag = el.tag.replace(NS, "")
    if tag == "path":
        return el.get("d")
    if tag in ("circle", "ellipse"):
        cx, cy = float(el.get("cx")), float(el.get("cy"))
        rx = float(el.get("r") or el.get("rx"))
        ry = float(el.get("r") or el.get("ry"))
        return "M%s %sa%s %s 0 1 0 %s 0 %s %s 0 1 0 %s 0" % (num(cx - rx), num(cy), num(rx), num(ry), num(2 * rx), num(rx), num(ry), num(-2 * rx))
    raise ValueError("unsupported element " + tag)


def walk(el, inherited, paths):
    for child in el:
        tag = child.tag.replace(NS, "")
        style = dict(inherited)
        for key in ("fill", "stroke", "stroke-width", "stroke-linejoin", "stroke-miterlimit", "opacity", "fill-rule"):
            if child.get(key) is not None:
                style[key] = child.get(key)
        if tag == "g":
            walk(child, style, paths)
        else:
            paths.append((shape(child), style))


def convert(svg):
    root = ET.parse(svg).getroot()
    minx, miny, w, h = [float(x) for x in root.get("viewBox").split()]
    paths = []
    walk(root, {}, paths)
    lines = ['<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             '    android:width="18dp"', '    android:height="12dp"',
             '    android:viewportWidth="%s"' % num(w), '    android:viewportHeight="%s">' % num(h)]
    indent = "    "
    if minx or miny:
        lines.append('    <group android:translateX="%s" android:translateY="%s">' % (num(-minx), num(-miny)))
        indent = "        "
    for d, st in paths:
        fill = st.get("fill", "#000")
        attrs = []
        if fill != "none":
            attrs.append('android:fillColor="%s"' % color(fill))
            if st.get("fill-rule") == "evenodd":
                attrs.append('android:fillType="evenOdd"')
        if st.get("stroke") not in (None, "none"):
            attrs.append('android:strokeColor="%s"' % color(st["stroke"]))
            attrs.append('android:strokeWidth="%s"' % num(float(st.get("stroke-width", "1"))))
            if st.get("stroke-linejoin") in ("round", "bevel"):
                attrs.append('android:strokeLineJoin="%s"' % st["stroke-linejoin"])
        if "opacity" in st:
            attrs.append('android:fillAlpha="%s"' % num(float(st["opacity"])))
        if not attrs:
            continue
        lines.append(indent + "<path")
        for a in attrs:
            lines.append(indent + "    " + a)
        lines.append(indent + '    android:pathData="%s"/>' % re.sub(r"\s+", " ", d.strip()))
    if indent != "    ":
        lines.append("    </group>")
    lines.append("</vector>")
    return "\n".join(lines) + "\n"


count = 0
for svg in sorted(src.glob("??.svg")):
    code = svg.stem
    if code in skip or not code.isalpha() or not code.isupper():
        continue
    (out / ("flag_%s.xml" % code.lower())).write_text(convert(svg))
    count += 1
print("wrote %d flags" % count)
PY
