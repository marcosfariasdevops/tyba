#!/bin/sh
# why: jpackage (MSI/DMG) runs only on its own OS, so this Linux host builds portable packages instead: the app's jars with the
# target's Skia, a Temurin JRE and a launcher (Windows also gets libmpv, and an MSI from the same files: scripts/msi.sh). sh scripts/portable.sh [windows-x64|macos-arm64|macos-x64]...
set -eu
cd "$(dirname "$0")/.."
export PATH="$HOME/.local/bin:$PATH"
export JAVA_HOME="${JAVA_HOME:-$(dirname "$(dirname "$(readlink -f "$HOME/.local/bin/java")")")}"
[ -f local.properties ] || export ANDROID_HOME="${ANDROID_HOME:-$HOME/.local/opt/android-sdk}"

TARGETS="${*:-windows-x64 macos-arm64 macos-x64}"
VERSION=$(sed -n 's/^version=//p' gradle.properties)
MAIN=io.gitlab.marcosfariasdev.tyba.desktop.MainKt
JRE=25.0.5.1+2
# why: shinchiro's build is the usual libmpv for Windows; pinned by hash so a re-tagged release cannot slip in
MPV_WIN=https://github.com/shinchiro/mpv-winbuild-cmake/releases/download/20261111/mpv-dev-x86_64-20261111-git-bcde6b93cc.7z
MPV_WIN_SHA=273c079b11ea5575822f972756f4c9a71149a5c10130353abeb8586738938452
OUT=build/portable
CACHE=$OUT/cache
mkdir -p "$CACHE"

download_once() {
  url=$1 file=$CACHE/$2 sha=${3:-}
  if [ ! -s "$file" ]; then curl -fsSL -o "$file.part" "$url" && mv "$file.part" "$file"; fi
  [ -z "$sha" ] || echo "$sha  $file" | sha256sum -c --quiet -
}

unpacked_jre() {
  os=$1 arch=$2 ext=$3 dir=$CACHE/jre-$1-$2
  download_once "https://api.adoptium.net/v3/binary/version/jdk-$(echo "$JRE" | sed 's/+/%2B/')/$os/$arch/jre/hotspot/normal/eclipse" "jre-$os-$arch-$JRE.$ext"
  if [ ! -d "$dir" ]; then
    rm -rf "$dir.tmp" && mkdir -p "$dir.tmp"
    case "$ext" in zip) unzip -q "$CACHE/jre-$os-$arch-$JRE.$ext" -d "$dir.tmp" ;; *) tar -xzf "$CACHE/jre-$os-$arch-$JRE.$ext" -C "$dir.tmp" ;; esac
    mv "$dir.tmp"/* "$dir" && rmdir "$dir.tmp"
  fi
  echo "$dir"
}

./gradlew -q $(for t in $TARGETS; do printf ':desktop:portableJars-%s ' "$t"; done)

for t in $TARGETS; do
  name="tyba-$VERSION-$t"
  stage="$OUT/$name"
  rm -rf "$stage" && mkdir -p "$stage"
  case "$t" in
    windows-*)
      cp -r "desktop/build/portable/$t/app" "$stage/app"
      cp -r "$(unpacked_jre windows x64 zip)" "$stage/runtime"
      download_once "$MPV_WIN" mpv-dev-win.7z "$MPV_WIN_SHA"
      mkdir -p "$stage/lib"
      7z e -y -bso0 -o"$stage/lib" "$CACHE/mpv-dev-win.7z" libmpv-2.dll
      # why: mpv-kmp looks for mpv-2.dll, libmpv.dll or mpv.dll, not shinchiro's libmpv-2.dll
      mv "$stage/lib/libmpv-2.dll" "$stage/lib/mpv-2.dll"
      printf '@echo off\r\nstart "" "%%~dp0runtime\\bin\\javaw.exe" "--enable-native-access=ALL-UNNAMED" "-Xmx768m" "-XX:G1PeriodicGCInterval=60000" "-XX:MinHeapFreeRatio=10" "-XX:MaxHeapFreeRatio=30" "-Djna.library.path=%%~dp0lib" "-Dmpv.kmp.native.dir=%%~dp0lib" -cp "%%~dp0app\\*" %s\r\n' "$MAIN" > "$stage/tyba.bat"
      (cd "$OUT" && rm -f "$name.zip" && zip -qr "$name.zip" "$name")
      echo "$OUT/$name.zip"
      sh scripts/msi.sh "$stage" "$OUT/$name.msi" ;;
    macos-*)
      arch=${t#macos-}; [ "$arch" = arm64 ] && arch=aarch64
      app="$stage/Tyba.app/Contents"
      mkdir -p "$app/MacOS"
      cp -r "desktop/build/portable/$t/app" "$app/app"
      cp -r "$(unpacked_jre mac "$arch" tar.gz)/Contents/Home" "$app/runtime"
      cat > "$app/Info.plist" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>CFBundleName</key><string>Tyba</string>
  <key>CFBundleIdentifier</key><string>io.gitlab.marcosfariasdev.tyba</string>
  <key>CFBundleExecutable</key><string>tyba</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>$VERSION</string>
  <key>CFBundleVersion</key><string>$VERSION</string>
  <key>LSMinimumSystemVersion</key><string>11.0</string>
  <key>NSHighResolutionCapable</key><true/>
</dict></plist>
EOF
      # why: there is no portable libmpv build for macOS to bundle, so the player loads Homebrew's (brew install mpv)
      cat > "$app/MacOS/tyba" <<EOF
#!/bin/sh
c="\$(cd "\$(dirname "\$0")/.." && pwd)"
brew=\$( [ -d /opt/homebrew/lib ] && echo /opt/homebrew/lib || echo /usr/local/lib )
exec "\$c/runtime/bin/java" -Dapple.awt.application.name=Tyba --enable-native-access=ALL-UNNAMED -Xmx768m -XX:G1PeriodicGCInterval=60000 -XX:MinHeapFreeRatio=10 -XX:MaxHeapFreeRatio=30 "-Djna.library.path=\$brew" "-Dmpv.kmp.native.dir=\$brew" -cp "\$c/app/*" $MAIN
EOF
      chmod +x "$app/MacOS/tyba"
      tar -czf "$OUT/$name.tar.gz" -C "$stage" Tyba.app
      echo "$OUT/$name.tar.gz" ;;
    *) echo "unknown target: $t" >&2; exit 2 ;;
  esac
  rm -rf "$stage"
done
