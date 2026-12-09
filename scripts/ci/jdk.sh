#!/bin/sh
# why: jlink and ProGuard read the Temurin jmods of jdkBuild in desktopApp/build.gradle.kts, and jlink refuses jmods of another build,
# so every Gradle job runs that exact JDK. actions/setup-java's Temurin versions cannot name a respin such as 25.0.5.1+2, so this fetches
# Temurin's archive for setup-java's jdkfile mode, checked against the sha256 Temurin publishes beside it, as the Jmods task does.
# Usage: sh scripts/ci/jdk.sh <file>   (writes the Linux x64 JDK archive there and prints the build)
set -eu
out=$1
cd "$(dirname "$0")/../.."
build=$(sed -n 's/^val jdkBuild = "\(.*\)"$/\1/p' desktopApp/build.gradle.kts)
[ -n "$build" ] || { echo "no jdkBuild in desktopApp/build.gradle.kts" >&2; exit 1; }
major=${build%%.*}
url="https://github.com/adoptium/temurin${major}-binaries/releases/download/jdk-$(printf %s "$build" | sed 's/+/%2B/')/OpenJDK${major}U-jdk_x64_linux_hotspot_$(printf %s "$build" | tr + _).tar.gz"
curl -fsSL --retry 3 --retry-all-errors --connect-timeout 20 -o "$out" "$url"
want=$(curl -fsSL --retry 3 --retry-all-errors --connect-timeout 20 "$url.sha256.txt" | cut -d' ' -f1)
echo "$want  $out" | sha256sum -c --quiet -
echo "$build"
