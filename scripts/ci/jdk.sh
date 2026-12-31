#!/bin/sh
# why: jlink and ProGuard read the Temurin jmods of jdkBuild in app/desktopApp/build.gradle.kts, and jlink refuses jmods of another build,
# so every Gradle job runs that exact JDK. actions/setup-java's Temurin versions cannot name a respin such as 25.0.5.1+2, so this fetches
# Temurin's archive for setup-java's jdkfile mode, checked against the sha256 Temurin publishes beside it, as the Jmods task does.
# Usage: sh scripts/ci/jdk.sh <file>   (writes the JDK archive for the runner's RUNNER_OS and RUNNER_ARCH there, Linux x64 when unset,
# and prints the build; Windows gets a .zip, the others a .tar.gz)
set -eu
out=$1
cd "$(dirname "$0")/../.."
# why: the benchmark runs this script on commits from before the module moved into app/ (#2396)
file=app/desktopApp/build.gradle.kts
[ -f $file ] || file=desktopApp/build.gradle.kts
build=$(sed -n 's/^val jdkBuild = "\(.*\)"$/\1/p' $file)
[ -n "$build" ] || { echo "no jdkBuild in $file" >&2; exit 1; }
major=${build%%.*}
case ${RUNNER_OS:-Linux} in Windows) os=windows ext=zip ;; macOS) os=mac ext=tar.gz ;; *) os=linux ext=tar.gz ;; esac
case ${RUNNER_ARCH:-X64} in ARM64) arch=aarch64 ;; *) arch=x64 ;; esac
url="https://github.com/adoptium/temurin${major}-binaries/releases/download/jdk-$(printf %s "$build" | sed 's/+/%2B/')/OpenJDK${major}U-jdk_${arch}_${os}_hotspot_$(printf %s "$build" | tr + _).$ext"
curl -fsSL --retry 3 --retry-all-errors --connect-timeout 20 -o "$out" "$url"
want=$(curl -fsSL --retry 3 --retry-all-errors --connect-timeout 20 "$url.sha256.txt" | cut -d' ' -f1)
# why: macOS has shasum but no sha256sum
if command -v sha256sum >/dev/null; then echo "$want  $out" | sha256sum -c --quiet -; else echo "$want  $out" | shasum -a 256 -c --quiet -; fi
echo "$build"
