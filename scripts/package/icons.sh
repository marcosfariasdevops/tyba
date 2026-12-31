#!/bin/sh
# Regenerates the Windows and macOS app icons that nativeDistributions in app/desktopApp/build.gradle.kts packages, and the iOS app's, from the
# Flatpak's SVG.
# Run it after the SVG changes and commit the output. Needs ImageMagick 7 (magick).
# Usage: sh scripts/package/icons.sh
set -eu
cd "$(dirname "$0")/../.."
SVG=packaging/flatpak/io.gitlab.marcosfariasdev.tyba.svg
WORK=$(mktemp -d)
trap 'rm -rf "$WORK"' EXIT
mkdir -p packaging/windows packaging/macos

magick -background none "$SVG" -define icon:auto-resize=256,64,48,32,16 -strip packaging/windows/tyba.ico

# why: ImageMagick writes no ICNS, and macOS's iconutil does not run here; an ICNS is a header and PNG entries, each a type and a length
be32() { printf '%b' "$(printf '\\0%03o\\0%03o\\0%03o\\0%03o' $(($1 >> 24 & 255)) $(($1 >> 16 & 255)) $(($1 >> 8 & 255)) $(($1 & 255)))"; }
: > "$WORK/body"
for entry in ic07:128 ic08:256 ic09:512 ic10:1024; do
  type=${entry%%:*} size=${entry#*:}
  magick -background none -density 384 "$SVG" -resize "${size}x${size}" -strip "PNG32:$WORK/$size.png"
  { printf %s "$type"; be32 $(($(wc -c < "$WORK/$size.png") + 8)); cat "$WORK/$size.png"; } >> "$WORK/body"
done
{ printf icns; be32 $(($(wc -c < "$WORK/body") + 8)); cat "$WORK/body"; } > packaging/macos/tyba.icns
# why: iOS cuts the corners itself and takes no transparency, so the SVG's rounded corners are filled with its own colour
IOS=app/iosApp/Tyba/Assets.xcassets/AppIcon.appiconset/icon.png
magick -background '#7B2FF7' -density 768 "$SVG" -resize 1024x1024 -flatten -alpha off -strip "PNG24:$IOS"
echo packaging/windows/tyba.ico packaging/macos/tyba.icns "$IOS"
