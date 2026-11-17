#!/bin/sh
# Repo gate: unit tests + lint.
set -eu
cd "$(dirname "$0")/.."
./gradlew check
