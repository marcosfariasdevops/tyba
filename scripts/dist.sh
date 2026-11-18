#!/bin/sh
# why: one folder with every package (Windows zip, macOS tar.gz, Linux Flatpak, Android APK) and the extension repo
# signed with the local key (TYBA_EXT_KEY), to hand out or test; serve extensions/ and add <url>/index.json in the app.
# sh scripts/dist.sh [out-dir]   (default <Downloads>/tyba-<version>)
set -eu
cd "$(dirname "$0")/.."
export PATH="$HOME/.local/bin:$PATH"
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$HOME/.local/bin/java")")")}"
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"
SDK=$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null || true); SDK=${SDK:-$ANDROID_HOME}

VERSION=$(sed -n 's/^version=//p' gradle.properties)
DOWNLOADS=$(xdg-user-dir DOWNLOAD 2>/dev/null || echo "$HOME/Downloads")
OUT=${1:-$DOWNLOADS/tyba-$VERSION}
EXT_SRC=${TYBA_EXT_SRC:-../tyba-extensions}
EXT_KEY=${TYBA_EXT_KEY:-$HOME/.local/share/tyba-extensions/repo.key}
rm -rf "$OUT" && mkdir -p "$OUT/extensions"

echo "== windows, macos"
sh scripts/portable.sh
cp build/portable/tyba-"$VERSION"-* "$OUT/"

echo "== linux (flatpak)"
sh scripts/flatpak.sh --bundle
cp build/tyba.flatpak "$OUT/tyba-$VERSION-linux-x64.flatpak"

echo "== android"
./gradlew -q :android:assembleRelease
# why: the release build has no signing config yet (android/build.gradle.kts), so it is signed with the debug key to install
apksigner=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/apksigner
"$apksigner" sign --ks "$HOME/.android/debug.keystore" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT/tyba-$VERSION-android.apk" android/build/outputs/apk/release/android-release-unsigned.apk
rm -f "$OUT/tyba-$VERSION-android.apk.idsig"

echo "== extensions"
(cd "$EXT_SRC" && npm run -s build)
./gradlew -q :harness:installDist
harness/build/install/tyba-harness/bin/tyba-harness index "$OUT/extensions" "$EXT_KEY" "$EXT_SRC"/extensions/*/

ls -1 "$OUT" "$OUT/extensions"
echo "$OUT"
