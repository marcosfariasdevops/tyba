#!/bin/sh
# Builds the WireGuard client the iOS app links (app/iosApp/tunnel, docs/network.md) as a static library for one Apple SDK: libtybatunnel.a and
# its header, tybatunnel.h. A build phase of app/iosApp/Tyba.xcodeproj runs it. Does nothing when <out dir> already holds this version.
# With "test" it checks the format, vets and tests the module instead, on any system; the checks job of ci.yml runs that.
# Needs Go 1.21 or later, which fetches the exact version go.mod names and checks it and the modules against go.sum and Go's checksum
# database; a build needs Xcode as well.
# Usage: sh scripts/ios/tunnel.sh iphoneos|iphonesimulator <out dir>
#        sh scripts/ios/tunnel.sh test
set -eu
usage="usage: tunnel.sh iphoneos|iphonesimulator <out dir> | test"
module=$(cd "$(dirname "$0")/../../app/iosApp/tunnel" && pwd)
script=$(cd "$(dirname "$0")" && pwd)/tunnel.sh
# why: Xcode gives its build phases a PATH without the places Go is installed in
PATH=$PATH:/usr/local/go/bin:/opt/homebrew/bin:/usr/local/bin
command -v go >/dev/null || { echo "tunnel.sh: Go is not installed (https://go.dev/dl)" >&2; exit 1; }
# why: Go takes the version in go.mod for the lowest that will do, and the licence text names this one
GOTOOLCHAIN=go$(sed -n 's/^go //p' "$module/go.mod")
export GOTOOLCHAIN

case "${1:-}" in
    test)
        cd "$module"
        unformatted=$(gofmt -l .)
        [ -z "$unformatted" ] || { echo "tunnel.sh: gofmt -w $unformatted" >&2; exit 1; }
        go vet ./...
        go test -race ./...
        exit 0
        ;;
    iphoneos) target=arm64-apple-ios17.0 ;;
    iphonesimulator) target=arm64-apple-ios17.0-simulator ;;
    *) echo "$usage" >&2; exit 2 ;;
esac
sdk=$1
[ -n "${2:-}" ] || { echo "$usage" >&2; exit 2; }
mkdir -p "$2"
out=$(cd "$2" && pwd)

# why: Go takes seconds to find that nothing changed, on every build of the app
version=$(cat "$script" "$module"/*.go "$module"/netstack/*.go "$module/go.mod" "$module/go.sum" | shasum -a 256 | cut -d' ' -f1)
if [ "$(cat "$out/version" 2>/dev/null || true)" = "$version" ]; then exit 0; fi

# why: Xcode sets these for its own compilers, and Go's build would take them for a tool that runs on the Mac
unset SDKROOT IPHONEOS_DEPLOYMENT_TARGET CC CFLAGS LDFLAGS
cc="$(xcrun --sdk "$sdk" --find clang) -target $target -isysroot $(xcrun --sdk "$sdk" --show-sdk-path)"
cd "$module"
CGO_ENABLED=1 GOOS=ios GOARCH=arm64 CC=$cc go build -buildmode=c-archive -trimpath -ldflags='-s -w' -o "$out/libtybatunnel.a" .
mkdir -p "$out/include"
mv "$out/libtybatunnel.h" "$out/include/tybatunnel.h"
echo "$version" > "$out/version"
