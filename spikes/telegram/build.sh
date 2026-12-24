#!/bin/sh
# Compiles the spike with the kotlinc in tools/ (lab/fetch.sh gets it and the jars). Usage: sh build.sh
set -eu
cd "$(dirname "$0")"
mkdir -p work
JAVA_OPTS="-Xmx2g" tools/kotlinc/bin/kotlinc -nowarn -jvm-target 17 -cp "$(echo libs/*.jar | tr ' ' ':')" src/main/kotlin -d work/spike.jar
