#!/bin/sh
# Fetches what the spike runs with (any desktop) into libs/ and tools/, each checked by hash. Usage: sh fetch.sh
# MAVEN names another mirror of Maven Central.
set -eu
cd "$(dirname "$0")/.."
mkdir -p libs tools work
maven=${MAVEN:-https://repo1.maven.org/maven2}
get() {
    [ -f "$3" ] || curl -fL --retry 5 --retry-delay 1 -sS -o "$3" "$2"
    [ "$(sha256sum "$3" | cut -d ' ' -f 1)" = "$1" ] || { rm "$3"; echo "fetch.sh: $3 has another hash, removed" >&2; exit 1; }
}
get fa56a11c50544246956b69fcd3a885407124fd9e9ca9a984f3cd49eb22864279 "$maven/dev/g000sha256/tdl-coroutines-jvm/20.0.0/tdl-coroutines-jvm-20.0.0.jar" libs/tdl-coroutines.jar
get d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa "$maven/org/jetbrains/kotlinx/kotlinx-coroutines-core-jvm/1.11.0/kotlinx-coroutines-core-jvm-1.11.0.jar" libs/coroutines.jar
get f4a801c647d4351327cd9e1ac4113e2be9ea37a64ab0abae269c25a52e28f35d "$maven/org/jetbrains/kotlinx/kotlinx-serialization-core-jvm/1.11.0/kotlinx-serialization-core-jvm-1.11.0.jar" libs/serialization-core.jar
get 563a25b4eb5c9128ae9c2479f3d1a5c44dcd176112b91cf03682e906eba5c935 "$maven/org/jetbrains/kotlinx/kotlinx-serialization-json-jvm/1.11.0/kotlinx-serialization-json-jvm-1.11.0.jar" libs/serialization-json.jar
get 7cc140e76daf416a0424a5557f99afd7ca89ebd463ea1101261e3e01c33e75cd https://github.com/JetBrains/kotlin/releases/download/v2.4.21/kotlin-compiler-2.4.21.zip tools/kotlinc.zip
unzip -qo tools/kotlinc.zip -d tools
touch work/fetched
