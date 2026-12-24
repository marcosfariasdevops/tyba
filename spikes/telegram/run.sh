#!/bin/sh
# Runs the spike, fetching and compiling it the first time: sh run.sh [-Dname=value ...] play|offline|signout ...
# (src/main/kotlin/trial/Main.kt lists the arguments). Needs a JDK 17 or later.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
[ -f "$here/work/fetched" ] || sh "$here/lab/fetch.sh"
[ -f "$here/work/spike.jar" ] || sh "$here/build.sh"
defines=
while [ $# -gt 0 ] && [ "${1#-}" != "$1" ]; do defines="$defines $1"; shift; done
command -v mpv > /dev/null 2>&1 && defines="$defines -Dspike.mpv=true"
# shellcheck disable=SC2086 # the options are words
exec env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS java -Xmx256m -Dspike.work="$here/work" -Dspike.properties="$here/../../local.properties" $defines -cp "$here/work/spike.jar:$here/tools/kotlinc/lib/kotlin-stdlib.jar:$here/libs/*" trial.MainKt "$@"
