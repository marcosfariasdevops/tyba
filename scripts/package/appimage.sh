#!/bin/sh
# Builds the AppImage of the desktop app for this machine's architecture: the app folder jpackage makes (Compose's own "AppImage" format is
# that folder and not a file one can run), the natives of libmpv.sh and the AppImage runtime in front of a squashfs.
# Usage: sh scripts/package/appimage.sh <file>   (Ubuntu 24.04; TYBA_APPIMAGE_DEPS=1 installs what it needs with sudo apt-get)
set -eu
cd "$(dirname "$0")/../.."
out=$1
APP=io.gitlab.marcosfariasdev.tyba
if [ "${TYBA_APPIMAGE_DEPS:-}" = 1 ]; then
  sudo apt-get update -qq
  sudo DEBIAN_FRONTEND=noninteractive apt-get install -y -qq --no-install-recommends cmake meson ninja-build nasm pkg-config python3-jinja2 squashfs-tools \
    libssl-dev zlib1g-dev libvulkan-dev libfreetype-dev libfribidi-dev libharfbuzz-dev libfontconfig-dev libpulse-dev libasound2-dev >/dev/null
fi
# why: the runtime of the machine that runs the file, which needs no libfuse2 on it; pinned by hash like every other download
case $(uname -m) in
  aarch64) arch=aarch64 sha=00cbdfcf917cc6c0ff6d3347d59e0ca1f7f45a6df1a428a0d6d8a78664d87444 ;;
  *) arch=x86_64 sha=2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d ;;
esac

./gradlew --console=plain --profile -PappVersion="$(sh scripts/release/version.sh)" :desktopApp:createReleaseDistributable
build=build/appimage
dir=$build/AppDir
# why: a local build keeps the natives until the script that makes them changes
cmp -s scripts/package/libmpv.sh "$build/natives/licenses/libmpv.sh" || { rm -rf "$build/natives"; sh scripts/package/libmpv.sh "$build/natives"; }
rm -rf "$dir" && mkdir -p "$dir/usr/share/metainfo"
cp -a desktopApp/build/compose/binaries/main-release/app/tyba "$dir/tyba"
cp -a "$build/natives" "$dir/natives"
mkdir -p "$dir/usr/share/licenses"
mv "$dir/natives/licenses" "$dir/usr/share/licenses/tyba"
cp packaging/appimage/AppRun packaging/flatpak/tyba.sh "packaging/flatpak/$APP.desktop" "packaging/flatpak/$APP.svg" "$dir/"
ln -s "$APP.svg" "$dir/.DirIcon"
sh scripts/package/metainfo.sh > "$dir/usr/share/metainfo/$APP.metainfo.xml"
# why: the launcher's options name the Flatpak's library folder; jpackage's launcher expands $APPDIR to the folder of this file
cfg=$dir/tyba/lib/app/tyba.cfg
sed -i 's#=/app/lib$#=$APPDIR/../../../natives#' "$cfg"
[ "$(grep -c '=$APPDIR/../../../natives$' "$cfg")" = 2 ] || { echo "$cfg does not name the library folder twice" >&2; exit 1; }

curl -fsSL --retry 5 -o "$build/runtime" "https://github.com/AppImage/type2-runtime/releases/download/20251108/runtime-$arch"
echo "$sha  $build/runtime" | sha256sum -c --quiet
rm -f "$build/image.squashfs"
mksquashfs "$dir" "$build/image.squashfs" -root-owned -noappend -no-progress -comp zstd -Xcompression-level 19 -quiet
mkdir -p "$(dirname "$out")"
cat "$build/runtime" "$build/image.squashfs" > "$out"
chmod +x "$out"
