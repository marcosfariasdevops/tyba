#!/bin/sh
# why: scripts/release/translation-models.sh publishes files installed apps check by their SHA-256, so it must upload only what matches
# the manifest and never replace a published file (#2339)
# Usage: sh scripts/dev/tests/translation-models-test.sh
. "$(dirname "$0")/lib.sh"

# why: the upstream repository is a local one, which git takes for the real address through url.insteadOf
upstream=$tmp/upstream
git init -q "$upstream"
mkdir "$upstream/models"
echo licence > "$upstream/LICENSE"
echo one > "$upstream/models/core.ttpack.gz"
echo two > "$upstream/models/en_in.ttpack.gz"
git -C "$upstream" add .
git -C "$upstream" -c commit.gpgsign=false -c core.hooksPath=/dev/null commit -q -m models
commit=$(git -C "$upstream" rev-parse HEAD)
git -C "$upstream" config uploadpack.allowAnySHA1InWant true
export GIT_CONFIG_COUNT=1 GIT_CONFIG_KEY_0="url.file://$upstream.insteadOf" GIT_CONFIG_VALUE_0=https://github.com/dkaraush/tinytranslate

new_repo
dir=sharedLogic/src/commonMain/kotlin/translation/device
mkdir -p "$dir"
line() { echo "        $1 $(wc -c < "$upstream/models/$1") $(sha256sum < "$upstream/models/$1" | cut -d' ' -f1)"; }
{
    echo "internal const val MODEL_COMMIT = \"$commit\""
    echo 'internal const val MODEL_RELEASE = "translation-models-9"'
    line core.ttpack.gz
    line en_in.ttpack.gz
} > "$dir/ModelManifest.kt"
core=sha256:$(sha256sum < "$upstream/models/core.ttpack.gz" | cut -d' ' -f1)

gh_rule 0 'release view *' 'true'
gh_rule 0 'api repos/o/r/releases/tags/translation-models-9 *' 'cat "$FAKE_GH/published"'
gh_rule 0 'release upload *' 'true'

# run <published assets, one "name digest" a line>
run() {
    printf '%s' "$1" > "$FAKE_GH/published"
    : > "$FAKE_GH/calls"
    GH_REPO=o/r sh "$scripts/release/translation-models.sh" > "$tmp/log" 2>&1
}

expect "publishes into an empty release" run ""
expect "uploads the licence and every file" gh_called 'release upload translation-models-9 --clobber */LICENSE */core.ttpack.gz */en_in.ttpack.gz'
# why: a half-uploaded asset is not listed as published, so it goes up again
expect "completes a release" run "LICENSE sha256:0
core.ttpack.gz $core
"
expect "uploads only what is missing" gh_called 'release upload translation-models-9 --clobber */models/en_in.ttpack.gz'
expect "leaves a published file alone" ! gh_called 'release upload *core.ttpack.gz*'
expect "stops at a published file with other bytes" ! run "core.ttpack.gz sha256:0
"
expect "uploads nothing then" ! gh_called 'release upload *'
expect "says why" grep -q 'already holds another core.ttpack.gz' "$tmp/log"
echo changed > "$dir/changed"
sed -i 's/\(en_in.ttpack.gz [0-9]*\) .*/\1 '"$(printf '%064d' 0)"'/' "$dir/ModelManifest.kt"
expect "stops at an upstream file that does not match its line" ! run ""
expect "before looking at the release" ! gh_called 'release *'

finish_tests
