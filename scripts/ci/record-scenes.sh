#!/bin/sh
# Records the screen goldens in the job of .github/workflows/record-screenshots.yml: every scene, or the named ones alone (#1548).
# Usage: [SCENES='<scene>...'] sh scripts/ci/record-scenes.sh
# A scene is the name of a test function of ScreenshotTest, such as feedManageViews. The other goldens keep their PNGs.
# why: the names come from whoever may start a workflow, so each must be one of the functions in the source
set -euf
export LC_ALL=C
cd "$(dirname "$0")/../.."
# shellcheck disable=SC2086 # one name per word
set -- ${SCENES:-}
SCENES=$*
# why: one part's failed scene must not keep the other parts from recording, hence --continue
[ -n "$SCENES" ] || exec ./gradlew :sharedUI:recordScreenshots --continue

# One line per part of the recording, its name and the prefixes of its scenes, from the map in the build file: "Library library series"
parts=$(sed -n 's/^val screenshotParts = mapOf(\(.*\))$/\1/p' sharedUI/build.gradle.kts | grep -o '"[A-Za-z]*" to listOf([^)]*)' |
    tr -d '",()' | sed 's/ to listOf/ /') || true
[ -n "$parts" ] || { echo "record-scenes.sh: found no one-line screenshotParts in sharedUI/build.gradle.kts" >&2; exit 1; }

# part_of <scene>: the part that records it; Rest takes what no prefix names
part_of() {
    printf '%s\n' "$parts" | while read -r part prefixes; do
        for prefix in $prefixes; do case $1 in "$prefix"*) echo "$part" ;; esac; done
    done | grep . || echo Rest
}

for scene in $SCENES; do
    case $scene in *[!A-Za-z0-9]*) known='' ;; *) known=1 ;; esac
    if [ -z "$known" ] || ! grep -rqE "@Test fun $scene\(" sharedUI/src/jvmTest/kotlin/screenshots; then
        echo "record-scenes.sh: '$scene' is no test function of ScreenshotTest" >&2
        exit 2
    fi
done
args=''
for part in $(printf '%s\n' "$parts" | cut -d' ' -f1) Rest; do
    tests=''
    for scene in $SCENES; do [ "$(part_of "$scene")" != "$part" ] || tests="$tests --tests *ScreenshotTest.$scene"; done
    # why: a part with no scene of its own would fail, since a filter that matches nothing fails its task
    [ -z "$tests" ] || args="$args :sharedUI:recordScreenshots$part$tests"
done
echo "record-scenes.sh:$args"
# shellcheck disable=SC2086 # one argument per word; the names are letters and digits
exec ./gradlew --continue $args
