#!/bin/sh
# why: jpackage (MSI/DMG) runs only on its own OS, so this Linux host builds portable packages instead: the app's release jars with
# the target's Skia, a runtime jlinked from the target's Temurin jmods and a launcher (Windows also gets libmpv, and an MSI from the same files: scripts/package/msi.sh). sh scripts/package/portable.sh [windows-x64|macos-arm64|macos-x64]...
set -eu
cd "$(dirname "$0")/../.."
export PATH="$HOME/.local/bin:$PATH"
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$HOME/.local/bin/java")")")}"
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"

TARGETS="${*:-windows-x64 macos-arm64 macos-x64}"
VERSION=$(sh scripts/release/version.sh)
MAIN=io.gitlab.marcosfariasdev.tyba.desktop.MainKt
. scripts/package/windows-jvm-args.sh
# why: shinchiro's build is the usual libmpv for Windows; pinned by hash so a re-tagged release cannot slip in
MPV_WIN=https://github.com/shinchiro/mpv-winbuild-cmake/releases/download/20261111/mpv-dev-x86_64-20261111-git-bcde6b93cc.7z
MPV_WIN_SHA=273c079b11ea5575822f972756f4c9a71149a5c10130353abeb8586738938452
# why: the WireGuard helper (ADR 0009), prebuilt and pinned by hash like libmpv
WIREPROXY_VERSION=v1.1.3
WIREPROXY_URL=https://github.com/windtf/wireproxy/releases/download/$WIREPROXY_VERSION/wireproxy_
WIREPROXY_WIN_SHA=bce041ea9fe0f8a3351301dcbe29cdf6a523bb25cf9c62f17ebb5699a8051d0f
WIREPROXY_MAC_ARM64_SHA=28d34342c48c309b628d9c06ab4efc05b82fba49821f360605c02139c02547a5
WIREPROXY_MAC_AMD64_SHA=5d89742a0f381d9508d3ad828a0d300dceee24fa49015427eaff42a23f7a50bd
OUT=build/portable
CACHE=$OUT/cache
mkdir -p "$CACHE"

download_once() {
  url=$1 file=$CACHE/$2 sha=${3:-}
  if [ ! -s "$file" ]; then curl -fsSL --retry 3 --retry-all-errors --connect-timeout 20 --speed-limit 1024 --speed-time 60 -o "$file.part" "$url" && mv "$file.part" "$file"; fi
  if [ -n "$sha" ] && ! echo "$sha  $file" | sha256sum -c --quiet -; then
    # why: a cached file with a bad hash would fail every later run, so drop it and download again next time
    rm -f "$file"
    echo "portable.sh: sha256 mismatch, deleted $file; run again to download it afresh" >&2
    exit 1
  fi
}

./gradlew -q -PappVersion="$VERSION" $(for t in $TARGETS; do printf ':desktopApp:portableJars-%s :desktopApp:portableRuntime-%s ' "$t" "$t"; done)

for t in $TARGETS; do
  name="tyba-$VERSION-$t"
  stage="$OUT/$name"
  rm -rf "$stage" && mkdir -p "$stage"
  case "$t" in
    windows-*)
      cp -r "desktopApp/build/portable/$t/app" "$stage/app"
      cp -r "desktopApp/build/portable/$t/runtime" "$stage/runtime"
      download_once "$MPV_WIN" mpv-dev-win.7z "$MPV_WIN_SHA"
      mkdir -p "$stage/lib"
      7z e -y -bso0 -o"$stage/lib" "$CACHE/mpv-dev-win.7z" libmpv-2.dll
      # why: mpv-kmp looks for mpv-2.dll, libmpv.dll or mpv.dll, not shinchiro's libmpv-2.dll
      mv "$stage/lib/libmpv-2.dll" "$stage/lib/mpv-2.dll"
      download_once "${WIREPROXY_URL}windows_amd64.tar.gz" wireproxy-windows_amd64.tar.gz "$WIREPROXY_WIN_SHA"
      tar -xzf "$CACHE/wireproxy-windows_amd64.tar.gz" -C "$stage/lib" wireproxy.exe
      jvm_args=$(windows_jvm_args '%~dp0' | sed 's/.*/"&"/' | tr '\n' ' ')
      printf '@echo off\r\nset NMT=\r\nif exist "%%USERPROFILE%%\\.local\\share\\tyba\\diagnostics\\native-tracking" set NMT=-XX:NativeMemoryTracking=summary\r\nstart "" "%%~dp0runtime\\bin\\javaw.exe" %%NMT%% %s-cp "%%~dp0app\\*" %s\r\n' "$jvm_args" "$MAIN" > "$stage/tyba.bat"
      (cd "$OUT" && rm -f "$name.zip" && zip -qr "$name.zip" "$name")
      echo "$OUT/$name.zip"
      sh scripts/package/msi.sh "$stage" "$OUT/$name.msi" ;;
    macos-*)
      app="$stage/Tyba.app/Contents"
      mkdir -p "$app/MacOS"
      case "$t" in
        macos-arm64) wp=darwin_arm64 wpsha=$WIREPROXY_MAC_ARM64_SHA ;;
        *) wp=darwin_amd64 wpsha=$WIREPROXY_MAC_AMD64_SHA ;;
      esac
      download_once "${WIREPROXY_URL}$wp.tar.gz" "wireproxy-$wp.tar.gz" "$wpsha"
      tar -xzf "$CACHE/wireproxy-$wp.tar.gz" -C "$app/MacOS" wireproxy
      chmod +x "$app/MacOS/wireproxy"
      cp -r "desktopApp/build/portable/$t/app" "$app/app"
      cp -r "desktopApp/build/portable/$t/runtime" "$app/runtime"
      cat > "$app/Info.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>CFBundleName</key><string>Tyba</string>
  <key>CFBundleIdentifier</key><string>io.gitlab.marcosfariasdev.tyba</string>
  <key>CFBundleExecutable</key><string>tyba</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>${VERSION%%-*}</string>
  <key>CFBundleVersion</key><string>${VERSION%%-*}</string>
  <key>LSMinimumSystemVersion</key><string>11.0</string>
  <key>NSHighResolutionCapable</key><true/>
</dict></plist>
EOF
      # why: there is no portable libmpv build for macOS to bundle, so the player loads Homebrew's (brew install mpv)
      cat > "$app/MacOS/tyba" <<EOF
#!/bin/sh
c="\$(cd "\$(dirname "\$0")/.." && pwd)"
brew=\$( [ -d /opt/homebrew/lib ] && echo /opt/homebrew/lib || echo /usr/local/lib )
# why: Settings > About > Diagnostics > Memory leaves this file to ask for HotSpot's native memory tracking (docs/performance.md)
nmt=; [ -f "\${XDG_DATA_HOME:-\$HOME/.local/share}/tyba/diagnostics/native-tracking" ] && nmt=-XX:NativeMemoryTracking=summary
exec "\$c/runtime/bin/java" \$nmt -Dapple.awt.application.name=Tyba --enable-native-access=ALL-UNNAMED -Xmx768m -XX:G1PeriodicGCInterval=60000 -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=30 -XX:+UseCompactObjectHeaders "-Djna.library.path=\$brew" "-Dmpv.kmp.native.dir=\$brew" "-Dtyba.wireproxy=\$c/MacOS/wireproxy" -cp "\$c/app/*" $MAIN
EOF
      chmod +x "$app/MacOS/tyba"
      tar -czf "$OUT/$name.tar.gz" -C "$stage" Tyba.app
      echo "$OUT/$name.tar.gz" ;;
    *) echo "unknown target: $t" >&2; exit 2 ;;
  esac
  rm -rf "$stage"
done
