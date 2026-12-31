#!/bin/sh
# why: scripts/dev/feature-modules.sh tells the owner which sharedUI packages could move to their own module (#2399), so an import
# that would stop the move must never be missed, and the report must never fail
# Usage: sh scripts/dev/tests/feature-modules-test.sh
. "$(dirname "$0")/lib.sh"
report=$scripts/dev/feature-modules.sh
base=io.gitlab.marcosfariasdev.tyba.sharedui

# source_file <path> <imported name>...: a Kotlin file that imports each name from sharedUI's base package
source_file() {
    mkdir -p "$(dirname "$1")"
    f=$1
    shift
    printf 'package p\n' > "$f"
    for name; do printf 'import %s.%s\n' "$base" "$name" >> "$f"; done
}

new_repo
source_file app/ui-core/src/commonMain/kotlin/core/Core.kt
source_file app/sharedUI/src/commonMain/kotlin/App.kt feed.Feed
source_file app/sharedUI/src/commonMain/kotlin/shell/Frame.kt feed.Feed
source_file app/sharedUI/src/commonMain/kotlin/tag/Tag.kt core.Core resources.Res tag.Other
source_file app/sharedUI/src/commonMain/kotlin/feed/Feed.kt tag.Tag player.Player uiModule
source_file app/sharedUI/src/jvmMain/kotlin/feed/FeedJvm.kt tag.Tag
source_file app/sharedUI/src/jvmTest/kotlin/tag/TagTest.kt feed.Feed
git add -A
git commit -q -m "feat: packages"

out=$(sh "$report")
# row <package>: its line of the report, with single spaces
row() { printf '%s\n' "$out" | grep "^$1 " | tr -s ' ' | sed 's/ $//'; }

expect "shared packages, resources, its own and tests do not count" [ "$(row tag)" = "tag 1 4 1 none" ]
expect "imports of features and of the root package count, in every source set" \
    [ "$(row feed)" = "feed 2 6 1 (app):1 player:1 tag:2" ]
expect "the shell has no row" [ -z "$(row shell)" ]
expect "the larger package comes first" \
    [ "$(printf '%s\n' "$out" | grep -E '^(feed|tag) ' | head -1 | cut -c1-4)" = feed ]
expect "a bad argument does not fail" sh "$report" nonsense

finish_tests
