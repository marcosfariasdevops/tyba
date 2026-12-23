#!/bin/sh
# why: the JDK 25 AOT cache halves the time to the first window (ADR 0001). jpackage strips bin/java, which the one-step
# -XX:AOTCacheOutput needs, so the first session records, this launcher then assembles the cache with the app launcher
# itself (same classpath), and later sessions use it. The key changes with every build, so an update trains a new cache.
set -u
# why: the AppImage (packaging/appimage/AppRun) runs this launcher too, from where its image is mounted and with a cache folder outside a sandbox
root=${TYBA_APP:-/app/tyba}
app=$root/bin/tyba
dir="${TYBA_AOT:-${XDG_CACHE_HOME:-$HOME/.cache}/aot}"
key=$(cat "$root/lib/app/tyba.cfg" "$root/lib/runtime/release" | sha256sum | cut -c1-16)
cache="$dir/$key.aot"
user_opts="${JAVA_TOOL_OPTIONS:-}"
# why: Settings > About > Diagnostics > Memory leaves this file to ask for HotSpot's native memory tracking (docs/performance.md)
nmt=
if [ -f "${XDG_DATA_HOME:-$HOME/.local/share}/tyba/diagnostics/native-tracking" ]; then
  nmt=1
  user_opts="-XX:NativeMemoryTracking=summary $user_opts"
fi

if [ -f "$cache" ]; then
  JAVA_TOOL_OPTIONS="-XX:AOTCache=$cache $user_opts" exec "$app" "$@"
fi
# why: JDK 25 crashes in the NMT summary while it records AOT training data, so a session with tracking on trains nothing
if [ -n "$nmt" ]; then
  JAVA_TOOL_OPTIONS="$user_opts" exec "$app" "$@"
fi

mkdir -p "$dir"
find "$dir" -mindepth 1 -maxdepth 1 ! -name "$key.*" -exec rm -rf {} +
# why: in the sandbox every launcher is pid 2, so $$ cannot keep two first sessions apart
work=$(mktemp -d "$dir/$key.XXXXXX")
conf="$work/conf"
start=$(date +%s)
JAVA_TOOL_OPTIONS="-XX:AOTMode=record -XX:AOTConfiguration=$conf -Xlog:aot=error $user_opts" "$app" "$@"
status=$?
# why: a short run (a launch that only hands a URL to the open window) would train a cache that misses the UI
if [ -s "$conf" ] && [ $(( $(date +%s) - start )) -ge 20 ] && [ ! -f "$cache" ]; then
  JAVA_TOOL_OPTIONS="-XX:AOTMode=create -XX:AOTConfiguration=$conf -XX:AOTCache=$work/aot -Xlog:aot=error" "$app" >/dev/null 2>&1 \
    && mv "$work/aot" "$cache"
fi
rm -rf "$work"
exit "$status"
