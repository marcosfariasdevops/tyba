#!/bin/sh
# Fetches what the spike runs with (Linux x86_64) into libs/ and tools/, each checked by hash. Usage: sh fetch.sh
set -eu
cd "$(dirname "$0")/.."
mkdir -p libs/native libs/native-android tools
get() { curl -sfL --retry 9 --retry-all-errors --retry-delay 1 -o "$3" "$2" && echo "$1  $3" | sha256sum -c -; }
jlib=https://github.com/frostwire/frostwire-jlibtorrent/releases/download/release%2F2.1.3.5
maven=https://repo1.maven.org/maven2/org/jetbrains/kotlinx
get fab28d84e88b8b691c9aaa1d2a19e1d12eea7dabd9b7644ca323a8319a818a9d $jlib/jlibtorrent-2.1.3.5.jar libs/jlibtorrent.jar
get 71e25cd122dcccfddcf40f5f10e50804d0bb8fa3eb5618137cf32c50c618e86f $jlib/jlibtorrent-linux-x86_64-2.1.3.5.jar tools/native.jar
get e80a9b365071e9b1cbb75cfa8dfd4d30d81a3fcd5380b161f9d1693b5f8be9eb $jlib/jlibtorrent-android-x86_64-2.1.3.5.jar tools/native-android.jar
get d1d75aa01dffbb4d1c520e67e4c4e7f5f6174718e7cb4632412503f2f0e604fa $maven/kotlinx-coroutines-core-jvm/1.11.0/kotlinx-coroutines-core-jvm-1.11.0.jar libs/coroutines.jar
get 1f0afa172110e45a7231ef1b44ae8fd84c1ebaff96f3fc3ad68ef8c48120b59c $maven/kotlinx-serialization-core-jvm/1.9.0/kotlinx-serialization-core-jvm-1.9.0.jar libs/serialization-core.jar
get d94cc34cae39246a1af74fda63f9c4812ce12216ef641d5fa3bbbb539a6922d8 $maven/kotlinx-serialization-json-jvm/1.9.0/kotlinx-serialization-json-jvm-1.9.0.jar libs/serialization-json.jar
get 7cc140e76daf416a0424a5557f99afd7ca89ebd463ea1101261e3e01c33e75cd https://github.com/JetBrains/kotlin/releases/download/v2.4.21/kotlin-compiler-2.4.21.zip tools/kotlinc.zip
get 47c166cbf1abcd35d20ab4d6cee46ff18d28973593ee158b49ea9001b39ea090 https://github.com/YouROK/TorrServer/releases/download/MatriX.149/TorrServer-linux-amd64 tools/TorrServer
curl -sfL https://github.com/windtf/wireproxy/releases/download/v1.1.3/wireproxy_linux_amd64.tar.gz | tar xz -C tools wireproxy
echo "70ae5e52223dac7974af8d98a321f14a0e1689d2b14655ebc8dadfa1ec69466d  tools/wireproxy" | sha256sum -c -
unzip -qo tools/kotlinc.zip -d tools
unzip -qoj tools/native.jar 'lib/x86_64/*.so' -d libs/native
unzip -qoj tools/native-android.jar 'lib/x86_64/*.so' -d libs/native-android
chmod +x tools/TorrServer tools/wireproxy
