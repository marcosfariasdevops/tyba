#!/bin/sh
# Runs the spike: sh run.sh [-Dname=value ...] seed|check|serve|leak ... (src/main/kotlin/trial/Main.kt lists the arguments)
here=$(cd "$(dirname "$0")" && pwd)
defines=
while [ "${1#-}" != "$1" ]; do defines="$defines $1"; shift; done
# shellcheck disable=SC2086 # the options are words
exec env -u JAVA_TOOL_OPTIONS -u _JAVA_OPTIONS java -Xmx256m -Djava.library.path="$here/libs/native" -Dspike.torrserver="${TORRSERVER:-$here/tools/TorrServer}" $defines -cp "$here/work/spike.jar:$here/tools/kotlinc/lib/kotlin-stdlib.jar:$here/libs/*" trial.MainKt "$@"
