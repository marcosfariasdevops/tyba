#!/bin/sh
# why: the release build has no signing config (androidApp/build.gradle.kts), so the APKs are signed here: with the debug key locally,
# with the key in the ANDROID_KEYSTORE_B64 secret on CI. The universal APK keeps the plain name; each ABI's own APK carries its ABI.
# sh scripts/package/apk.sh <out-dir>   (TYBA_APK_KS: keystore, default ~/.android/debug.keystore; TYBA_APK_PASS: its password, default android)
set -eu
cd "$(dirname "$0")/../.."
OUT=$1
mkdir -p "$OUT"
SDK=$(sed -n 's/^sdk.dir=//p' local.properties 2>/dev/null || true); SDK=${SDK:-$ANDROID_HOME}
KS=${TYBA_APK_KS:-$HOME/.android/debug.keystore}
export TYBA_APK_PASS="${TYBA_APK_PASS:-android}"
VERSION=$(sh scripts/release/version.sh)

./gradlew -q :androidApp:assembleRelease
apksigner=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)/apksigner
for apk in androidApp/build/outputs/apk/release/androidApp-*-release-unsigned.apk; do
  abi=$(basename "$apk" | sed 's/^androidApp-//; s/-release-unsigned.apk$//')
  name="tyba-$VERSION-android-$abi.apk"; [ "$abi" = universal ] && name="tyba-$VERSION-android.apk"
  "$apksigner" sign --ks "$KS" --ks-pass env:TYBA_APK_PASS --key-pass env:TYBA_APK_PASS --out "$OUT/$name" "$apk"
  rm -f "$OUT/$name.idsig"
done
