#!/bin/sh
# why: jpackage's MSI needs Windows and WiX, so wixl (msitools) builds it on Linux from the portable folder portable.sh stages.
# sh scripts/package/msi.sh <staged windows folder> <out.msi>
set -eu
cd "$(dirname "$0")/../.."
STAGE=$1 OUT=$2
command -v wixl >/dev/null || { echo "msi.sh: wixl not found; install msitools (sudo dnf install msitools)" >&2; exit 1; }

VERSION=$(sh scripts/release/version.sh)
MAIN=io.gitlab.marcosfariasdev.tyba.desktop.MainKt
. scripts/package/windows-jvm-args.sh
WORK=build/msi
ARGS="$(windows_jvm_args '[INSTALLDIR]' | sed 's/.*/"&"/' | tr '\n' ' ')-cp \"[INSTALLDIR]app\\*\" $MAIN"
rm -rf "$WORK" && mkdir -p "$WORK"

# why: Ubuntu's ImageMagick 6 (the CI image) has no magick command, only convert
$(command -v magick || echo convert) -background none packaging/flatpak/io.gitlab.marcosfariasdev.tyba.svg -define icon:auto-resize=256,64,48,32,16 "$WORK/tyba.ico"
# why: tyba.bat is the portable launcher; the MSI's Start menu shortcut runs javaw.exe itself
find "$STAGE" -type f ! -name tyba.bat | sort \
  | wixl-heat --win64 -p "$STAGE/" --var var.SourceDir --directory-ref INSTALLDIR --component-group AppFiles > "$WORK/files.wxs"
wixl -a x64 -o "$OUT" \
  -D SourceDir="$STAGE" -D Win64=yes -D Version="${VERSION%%-*}" -D JvmArgs="$ARGS" -D Icon="$WORK/tyba.ico" \
  packaging/windows/tyba.wxs "$WORK/files.wxs"
echo "$OUT"
