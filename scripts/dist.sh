#!/bin/sh
# why: one folder with every package (Windows zip, macOS tar.gz, Linux Flatpak, Android APK universal and per ABI) and the extension repo
# signed with the local key (TYBA_EXT_KEY), to hand out or test; serve extensions/ and add <url>/index.json in the app,
# or pick the files in extension-zips/ in Install from files.
# sh scripts/dist.sh [out-dir]   (default <Downloads>/tyba-<version>)
set -eu
cd "$(dirname "$0")/.."
export PATH="$HOME/.local/bin:$PATH"
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$HOME/.local/bin/java")")")}"
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"
SDK=$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null || true); SDK=${SDK:-$ANDROID_HOME}

VERSION=$(sh scripts/version.sh)
DOWNLOADS=$(xdg-user-dir DOWNLOAD 2>/dev/null || echo "$HOME/Downloads")
OUT=${1:-$DOWNLOADS/tyba-$VERSION}
EXT_SRC=${TYBA_EXT_SRC:-../tyba-extensions}
EXT_KEY=${TYBA_EXT_KEY:-$HOME/.local/share/tyba-extensions/repo.key}
rm -rf "$OUT" && mkdir -p "$OUT/extensions" && OUT=$(cd "$OUT" && pwd)

echo "== windows, macos"
sh scripts/portable.sh
cp build/portable/tyba-"$VERSION"-* "$OUT/"

echo "== linux (flatpak)"
sh scripts/flatpak.sh --bundle
cp build/tyba.flatpak "$OUT/tyba-$VERSION-linux-x64.flatpak"

echo "== android"
./gradlew -q :androidApp:assembleRelease
# why: the release build has no signing config yet (androidApp/build.gradle.kts), so it is signed with the debug key to install.
# The universal APK keeps the plain name; each ABI's own APK carries its ABI.
apksigner=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/apksigner
for apk in androidApp/build/outputs/apk/release/androidApp-*-release-unsigned.apk; do
  abi=$(basename "$apk" | sed 's/^androidApp-//; s/-release-unsigned.apk$//')
  name="tyba-$VERSION-android-$abi.apk"; [ "$abi" = universal ] && name="tyba-$VERSION-android.apk"
  "$apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:androidApp --key-pass pass:androidApp --out "$OUT/$name" "$apk"
  rm -f "$OUT/$name.idsig"
done

echo "== extensions"
(cd "$EXT_SRC" && npm run -s build)
./gradlew -q :harness:installDist
harness/build/install/tyba-harness/bin/tyba-harness index "$OUT/extensions" "$EXT_KEY" "$EXT_SRC"/extensions/*/
# why: Settings > Extensions > Install from files takes .zip files (several at once), so each extension also ships as one
mkdir -p "$OUT/extension-zips"
for dir in "$EXT_SRC"/extensions/*/; do
  ver=$(sed -n 's/.*"version" *: *"\([^"]*\)".*/\1/p' "$dir/manifest.json" | head -1)
  (cd "$dir" && zip -qX "$OUT/extension-zips/$(basename "$dir")-$ver.zip" manifest.json dist/index.js)
done

# why: the whole folder also ships as one zip beside it, to hand out in one file
rm -f "$OUT.zip" && (cd "$(dirname "$OUT")" && zip -qr "$OUT.zip" "$(basename "$OUT")")

ls -1 "$OUT" "$OUT/extensions" "$OUT/extension-zips"
echo "$OUT"
echo "$OUT.zip"
