#!/bin/sh
# why: sh scripts/check/fast.sh --fix regenerates what a script can (the ADR index, the agent files), so an agent never types those
# commands; a plain run must only report (#696)
# Usage: sh scripts/dev/tests/fast-fix-test.sh
. "$(dirname "$0")/lib.sh"
top=$(cd "$scripts/.." && pwd)

# copy <dir>: the tracked files of this tree as they are on disk, committed in a new repository
copy() {
    rm -rf "$1"
    mkdir -p "$1"
    (cd "$top" && git ls-files -z | xargs -0 cp -P --parents -t "$1" 2> /dev/null || true)
    git -C "$1" init -q -b dev
    git -C "$1" config commit.gpgsign false
    git -C "$1" config core.hooksPath /dev/null
    git -C "$1" add -A
    git -C "$1" commit -q -m "chore: copy"
}

copy "$tmp/c"
cd "$tmp/c"
echo "stale" >> docs/adr/README.md
rm .claude/skills/verify-tyba
git commit -qam "docs: break the generated files"

sh scripts/check/fast.sh HEAD > /dev/null 2>&1 && code=0 || code=$?
expect "a plain run fails on stale generated files" [ "$code" = 1 ]
expect "a plain run leaves the ADR index" has "$(cat docs/adr/README.md)" stale
expect "a plain run leaves the skill links" [ ! -e .claude/skills/verify-tyba ]

sh scripts/check/fast.sh --fix HEAD > /dev/null 2>&1 && code=0 || code=$?
expect "--fix passes" [ "$code" = 0 ]
expect "--fix regenerates the ADR index" [ "$(cat docs/adr/README.md)" = "$(sh scripts/check/adr-index.sh)" ]
expect "--fix restores the skill links" [ "$(readlink .claude/skills/verify-tyba)" = ../../.agents/skills/verify-tyba ]

# why: an agent runs fast.sh --fix before its first commit, so docs.sh must read the working tree, not only the committed range (#1047)
echo '[gone](no-such-file.md)' >> docs/README.md
sh scripts/check/docs.sh HEAD > /dev/null 2>&1 && code=0 || code=$?
expect "docs.sh checks an uncommitted doc" [ "$code" = 1 ]
git checkout -q docs/README.md

# why: the deny list is written in byte order, so a run under any locale leaves .claude/settings.json unchanged (#1047)
for l in en_US.UTF-8 C.UTF-8 C; do
    LC_ALL=$l sh scripts/check/agents.sh --write > /dev/null 2>&1 || true
    expect "agents.sh --write under $l keeps the deny list in byte order" \
        [ "$(jq -r '.permissions.deny[]' .claude/settings.json)" = "$(jq -r '.permissions.deny[]' .claude/settings.json | LC_ALL=C sort -u)" ]
done

# why: settings.gradle.kts includes iosApp only with -Pios, and its Kotlin reached review unformatted when this script missed it (#1750).
# A stand-in for java and for the ktlint jar records the files ktlint is given, so the test needs no download
mkdir -p "$tmp/bin" "$tmp/cache/tyba" app/iosApp/src/iosMain/kotlin
: > "$tmp/cache/tyba/ktlint-cli-$(sed -n 's/^ktlint = "\(.*\)"$/\1/p' gradle/libs.versions.toml)-all.jar"
printf '#!/bin/sh\nprintf "%%s\\n" "$@" >> "%s"\n' "$tmp/java-args" > "$tmp/bin/java"
chmod +x "$tmp/bin/java"
echo "val unchecked = 1" > app/iosApp/src/iosMain/kotlin/Unchecked.kt
PATH="$tmp/bin:$PATH" XDG_CACHE_HOME="$tmp/cache" sh scripts/check/fast.sh HEAD > /dev/null 2>&1 || true
expect "ktlint checks a Kotlin file of iosApp" grep -qx app/iosApp/src/iosMain/kotlin/Unchecked.kt "$tmp/java-args"

finish_tests
