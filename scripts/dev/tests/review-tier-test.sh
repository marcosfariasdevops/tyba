#!/bin/sh
# why: scripts/dev/review-tier.sh decides whether a pull request gets a model review and which one, and finish.sh merges a skip head
# without one, so a path that needs a review must never come out as skip (#998)
# Usage: sh scripts/dev/tests/review-tier-test.sh
. "$(dirname "$0")/lib.sh"
tier=$scripts/dev/review-tier.sh

# change <path> [<old line> <new line>]: a unified diff of one file, as git diff and gh pr diff print it
change() {
    printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +1 @@\n-%s\n+%s\n' "$1" "$1" "$1" "$1" "${2:-old}" "${3:-new}"
}

# add <path> <line>...: a unified diff that adds the lines to one file
add() {
    f=$1
    shift
    printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +1,%s @@\n' "$f" "$f" "$f" "$f" "$#"
    printf '+%s\n' "$@"
}

# tier_of <diff>: the tier= line review-tier.sh prints for the diff
tier_of() {
    printf '%s\n' "$1" | sh "$tier" - | sed -n 's/^tier=//p'
}

# is <name> <diff> <tier>
is() {
    expect "$1 is $3" [ "$(tier_of "$2")" = "$3" ]
}

is "an empty diff" "" skip
is "a topic doc" "$(change docs/testing.md)" skip
is "a translated README" "$(change README.pt-BR.md)" skip
is "the changelog" "$(change CHANGELOG.md)" skip
is "an issue template" "$(change .github/ISSUE_TEMPLATE/bug.yml)" skip
is "an English string" "$(change app/sharedUI/src/commonMain/composeResources/values/strings.xml '    <string name="a">Old</string>' '    <string name="a">New</string>')" skip
is "a translated string with the same placeholders" "$(change app/androidApp/src/main/res/values-pt/strings.xml '    <string name="a">%1$s de %2$d</string>' '    <string name="a">%1$s em %2$d</string>')" skip
zh=app/sharedUI/src/commonMain/composeResources/values-zh/strings.xml
is "a new string without a placeholder" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +1,2 @@\n+    <string name="b">B</string>\n' "$zh" "$zh" "$zh" "$zh")" skip
is "a new string with a placeholder" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +1,2 @@\n+    <string name="b">%%1$s</string>\n' "$zh" "$zh" "$zh" "$zh")" standard
is "a topic string file" "$(change app/sharedUI/src/commonMain/composeResources/values-pt/strings_about.xml '    <string name="a">Velho</string>' '    <string name="a">Novo</string>')" skip
is "a strings file below a values directory" "$(change app/sharedUI/src/commonMain/composeResources/values/x/strings.xml)" standard
is "a topic string file whose placeholder changed" "$(change app/sharedUI/src/commonMain/composeResources/values/strings_about.xml '    <string name="a">%1$s</string>' '    <string name="a">%2$s</string>')" standard
is "a string whose placeholder changed" "$(change app/sharedUI/src/commonMain/composeResources/values/strings.xml '    <string name="a">%1$s</string>' '    <string name="a">%1$d</string>')" standard
is "a string that lost a placeholder" "$(change app/androidApp/src/main/res/values-zh/strings.xml '    <string name="a">%1$s %2$s</string>' '    <string name="a">%1$s</string>')" standard

# Release notes and translations in the metainfo and the desktop file change nothing that runs, so they are not deep, but any other
# line of those files, or a block tag left unclosed, still is
meta=packaging/flatpak/io.gitlab.marcosfariasdev.tyba.metainfo.xml
desk=packaging/flatpak/io.gitlab.marcosfariasdev.tyba.desktop
is "a metainfo release line" "$(add $meta '    <release version="1.0.0" date="2026-12-15" />')" skip
is "a metainfo release with notes" "$(add $meta '    <release version="1.0.0" date="2026-12-15">' '      <description>' '        <p>Faster feed.</p>' '        <ul>' '          <li>Fixed the queue.</li>' '        </ul>' '      </description>' '    </release>')" skip
is "a translated metainfo summary" "$(add $meta '  <summary xml:lang="pt">Agregador de vídeo</summary>' '  <p xml:lang="zh">内容聚合器</p>')" skip
is "a metainfo launchable" "$(add $meta '  <launchable type="desktop-id">x.desktop</launchable>')" deep
is "a metainfo homepage" "$(add $meta '  <url type="homepage">https://example.org</url>')" deep
is "the metainfo app name" "$(change $meta '  <name>Tyba</name>' '  <name>Other</name>')" deep
is "a release line and a content rating" "$(add $meta '    <release version="1.0.0" date="2026-12-15" />' '  <content_rating type="oars-1.1" />')" deep
is "a translated desktop name" "$(add $desk 'Name[pt]=Tyba' 'Comment[zh_CN]=内容聚合器' 'Keywords[pt]=vídeo;')" skip
is "the desktop Exec line" "$(change $desk 'Exec=tyba' 'Exec=tyba --x')" deep
is "a translated desktop Exec" "$(add $desk 'Exec[pt]=sh')" deep
is "a lone closing description" "$(add $meta '  </description>')" deep
is "a removed releases tag" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +0,0 @@\n-  <releases>\n' $meta $meta $meta $meta)" deep
is "tags closed out of order" "$(add $meta '    <release version="1.0.0" date="2026-12-15">' '      <description>' '    </release>' '      </description>')" deep
is "a removed description tag" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +0,0 @@\n-  <description>\n' $meta $meta $meta $meta)" deep
is "an added releases block" "$(add $meta '  <releases>' '  </releases>')" deep
is "a description moved around its text" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1,3 +1,3 @@\n-  <description>\n+  </description>\n   <p>x</p>\n-  </description>\n+  <description>\n' $meta $meta $meta $meta)" deep
is "a release with notes and a changelog" "$(change CHANGELOG.md; add $meta '    <release version="1.0.0" date="2026-12-15">' '      <description>' '        <p>x</p>' '      </description>' '    </release>')" skip
is "a release line and a Gradle property" "$(add $meta '    <release version="1.0.0" date="2026-12-15" />'; change gradle.properties 'org.gradle.caching=true' 'org.gradle.caching=false')" deep
is "a metainfo moved" "$(printf 'diff --git a/%s b/packaging/x.metainfo.xml\nrename from %s\nrename to packaging/x.metainfo.xml\n' $meta $meta)" deep

# What changed decides, not only where (#1088): a migration test is a test, a pure move adds no tier unless one of its paths is deep, a
# module's dependency lines are code, and an ADR edit outside its decision and status is code
is "a migration test" "$(change core/sharedLogic/src/commonTest/kotlin/core/MigrationTest.kt)" light
is "a migration test by its name" "$(change core/sharedLogic/src/jvmTest/kotlin/a/Migration27To28Test.kt)" light
is "a schema in test resources" "$(change core/sharedLogic/src/commonTest/resources/schemas/a/1.json)" light
# move <from> <to> [<similarity>]: a rename as git diff --find-renames and gh pr diff print it
move() {
    printf 'diff --git a/%s b/%s\nsimilarity index %s\nrename from %s\nrename to %s\n' "$1" "$2" "${3:-100%}" "$1" "$2"
}
is "a pure move of code" "$(move core/sharedLogic/src/commonMain/kotlin/library/A.kt core/sharedLogic/src/commonMain/kotlin/feed/A.kt)" light
is "a pure move of a resource" "$(move app/sharedUI/src/commonMain/composeResources/drawable/a.xml app/sharedUI/src/commonMain/composeResources/drawable-night/a.xml)" light
is "a pure move and a code change" "$(move core/sharedLogic/src/commonMain/kotlin/library/A.kt core/sharedLogic/src/commonMain/kotlin/feed/A.kt; change core/sharedLogic/src/commonMain/kotlin/a/Foo.kt)" standard
is "a move that changes content" "$(move core/sharedLogic/src/commonMain/kotlin/library/A.kt core/sharedLogic/src/commonMain/kotlin/feed/A.kt 92%)" standard
is "a pure move into the workflows" "$(move docs/a.yml .github/workflows/a.yml)" deep
is "a pure move out of build-logic" "$(move build-logic/convention/src/main/kotlin/A.kt core/sharedLogic/src/commonMain/kotlin/A.kt)" deep
is "a module dependency line" "$(add core/sharedLogic/build.gradle.kts '            implementation(libs.ktor.client.core)' '            api(projects.extensionApi)')" standard
is "a removed module dependency line" "$(change app/sharedUI/build.gradle.kts '            implementation(libs.a)' '            implementation(libs.b)')" standard
is "a module plugin line" "$(add core/sharedLogic/build.gradle.kts '    alias(libs.plugins.kover)')" deep
is "a detekt plugin dependency" "$(add core/sharedLogic/build.gradle.kts '    detektPlugins(libs.detekt.formatting)')" deep
is "a dependency and another build line" "$(add core/sharedLogic/build.gradle.kts '            implementation(libs.a)' '    jvmToolchain(21)')" deep
is "a dependency line in the root build file" "$(add build.gradle.kts '    implementation(libs.a)')" deep
is "a dependency line of the extension API" "$(add extension-api/build.gradle.kts '    api(libs.kotlinx.coroutines.core)')" deep
is "a migration test in build-logic" "$(change build-logic/convention/src/test/kotlin/MigrationTest.kt)" deep
is "a dependency line in build-logic" "$(add build-logic/convention/build.gradle.kts '    implementation(libs.a)')" deep
# adr <section of the hunk header> <line>...: a diff of an ADR whose hunk lines follow the header as given (' ' context, '+', '-')
adr() {
    f=docs/adr/0017-github-forge.md
    s=$1
    shift
    printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -5,2 +5,2 @@%s\n' "$f" "$f" "$f" "$f" "${s:+ $s}"
    printf '%s\n' "$@"
}
is "an ADR context edit" "$(adr '## Context' '-Old words.' '+New words.')" standard
is "an ADR consequence edit" "$(adr '## Consequences' ' Kept.' '+Added.')" standard
is "an ADR decision edit" "$(adr '## Decision' '-- Old.' '+- New.')" deep
is "an ADR edit with no section" "$(adr '' '-Old.' '+New.')" deep
is "an ADR status line" "$(adr '# 0017: GitHub is the only forge' '-Status: accepted' '+Status: superseded')" deep
is "an ADR edit after the decision heading" "$(adr '## Context' ' Last context line.' ' ' ' ## Decision' '+- New.')" deep
is "an ADR heading renamed" "$(adr '## Context' '-## Consequences' '+## Results')" deep
is "a new ADR" "$(printf 'diff --git a/docs/adr/0030-x.md b/docs/adr/0030-x.md\nnew file mode 100644\n--- /dev/null\n+++ b/docs/adr/0030-x.md\n@@ -0,0 +1 @@ ## Context\n+x\n')" deep
is "a deleted ADR" "$(printf 'diff --git a/docs/adr/0017-github-forge.md b/docs/adr/0017-github-forge.md\ndeleted file mode 100644\n--- a/docs/adr/0017-github-forge.md\n+++ /dev/null\n@@ -1 +0,0 @@ ## Context\n-x\n')" deep
# A block tag open across an unchanged line or a hunk boundary wraps lines that are not release notes (round 3 of #1084)
is "a description removed around unchanged text" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1,3 +1,1 @@\n-      <description>\n         <p>x</p>\n-      </description>\n' $meta $meta $meta $meta)" deep
is "a list added around an unchanged url" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1,1 +1,3 @@\n+  <ul>\n   <url type="homepage">https://example.org</url>\n+  </ul>\n' $meta $meta $meta $meta)" deep
is "a block tag open across hunks" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +1,2 @@\n+  <ul>\n@@ -9 +10,2 @@\n+  </ul>\n' $meta $meta $meta $meta)" deep

is "the root AGENTS.md" "$(change AGENTS.md)" light
is "a nested AGENTS.md" "$(change app/sharedUI/AGENTS.md)" light
is "a skill" "$(change .agents/skills/tyba-flow/SKILL.md)" light
is "a dev script" "$(change scripts/dev/start.sh)" light
is "a test" "$(change core/sharedLogic/src/jvmTest/kotlin/a/FooTest.kt)" light
is "the testing module" "$(change testing/src/commonMain/kotlin/a/FakeFoo.kt)" light

is "shared code" "$(change core/sharedLogic/src/commonMain/kotlin/a/Foo.kt)" standard
is "a screen" "$(change app/sharedUI/src/commonMain/kotlin/a/FooScreen.kt)" standard
is "an unknown root file" "$(change foo.bin)" standard

is "an ADR" "$(change docs/adr/0017-github-forge.md)" deep
is "the extension API" "$(change extension-api/src/commonMain/kotlin/a/Api.kt)" deep
is "a Room schema" "$(change core/sharedLogic/schemas/a.TybaDatabase/28.json)" deep
is "a Room migration" "$(change core/sharedLogic/src/commonMain/kotlin/a/Migration27To28.kt)" deep
is "build-logic" "$(change build-logic/convention/src/main/kotlin/a.kt)" deep
is "the iOS app's permissions" "$(change app/iosApp/Tyba/Info.plist)" deep
is "the iOS player libraries" "$(change scripts/ios/libmpv.sh)" deep
is "a module build file" "$(change core/sharedLogic/build.gradle.kts)" deep
is "the version catalog" "$(change gradle/libs.versions.toml)" deep
is "a workflow" "$(change .github/workflows/ci.yml)" deep
is "a CI script" "$(change scripts/ci/affected.sh)" deep
is "a git hook" "$(change scripts/hooks/pre-push)" deep
is "a Claude Code hook" "$(change .claude/hooks/agent-guard.sh)" deep
is "the Claude Code settings" "$(change .claude/settings.json)" deep
is "the Codex hooks" "$(change .codex/hooks.json)" deep
is "an agent role" "$(change .agents/roles/reviewer.md)" deep
is "finish.sh" "$(change scripts/dev/finish.sh)" deep
is "pr.sh" "$(change scripts/dev/pr.sh)" deep
is "review-tier.sh itself" "$(change scripts/dev/review-tier.sh)" deep
is "a check threshold" "$(change config/detekt/detekt.yml)" deep
is "the Flatpak packaging" "$(change packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml)" deep
is "a check script, which CI runs" "$(change scripts/check/docs.sh)" deep
is "a release script, which runs with the signing secrets" "$(change scripts/release/version.sh)" deep
is "a packaging script" "$(change scripts/package/flatpak.sh)" deep

# A diff it cannot read is code, never skip
is "a coloured diff" "$(printf '\033[1;37mdiff --git a/docs/a.md b/docs/a.md\033[m\n')" standard
is "a path with a space" "$(printf 'diff --git a/core/sharedLogic/x.md docs/Y.kt b/core/sharedLogic/x.md docs/Y.kt\n')" standard
is "a quoted path" "$(printf 'diff --git "a/docs/a\\tb.md" "b/docs/a\\tb.md"\n')" standard
is "text with no diff header" "+ some line" standard

is "docs and code" "$(change docs/testing.md; change core/sharedLogic/src/commonMain/kotlin/a/Foo.kt)" standard
is "code and a workflow" "$(change core/sharedLogic/src/commonMain/kotlin/a/Foo.kt; change .github/workflows/ci.yml)" deep
is "a doc moved into code" "$(printf 'diff --git a/docs/a.md b/core/sharedLogic/src/commonMain/kotlin/a/A.kt\nrename from docs/a.md\nrename to core/sharedLogic/src/commonMain/kotlin/a/A.kt\n')" standard

out=$(printf '%s\n' "$(change .agents/skills/tyba-flow/SKILL.md; change docs/testing.md)" | sh "$tier" -)
expect "light names reviewer-light" has "$out" "agent=reviewer-light"
expect "the reason names the deciding path" has "$out" "reason=.agents/skills/tyba-flow/SKILL.md"
expect "standard names reviewer" has "$(printf '%s\n' "$(change core/sharedLogic/src/commonMain/kotlin/a/Foo.kt)" | sh "$tier" -)" "agent=reviewer
"
expect "deep names reviewer-deep" has "$(printf '%s\n' "$(change docs/adr/0001-a.md)" | sh "$tier" -)" "agent=reviewer-deep"
out=$(printf '%s\n' "$(change docs/testing.md)" | sh "$tier" -)
expect "skip names no agent" has "$out" "agent=
"

# A git range reads the diff from git
new_repo
mkdir -p docs && echo a > docs/a.md && git add docs && git commit -q -m "docs: a"
expect "a git range is read from git" [ "$(sh "$tier" HEAD~1..HEAD | sed -n 's/^tier=//p')" = skip ]

# --pr reads gh pr diff and labels the pull request with its tier; a failed label does not fail it
new_repo
gh_rule 0 'pr diff 9*' "printf '%s\n' '$(change core/sharedLogic/src/commonMain/kotlin/a/Foo.kt)'"
gh_rule 0 'pr edit 9 *' "true"
out=$(sh "$tier" --pr 9) && code=0 || code=$?
expect "--pr exits 0" [ "$code" = 0 ]
expect "--pr asks gh for a diff without colour" gh_called 'pr diff 9 --color=never'
expect "--pr prints the tier" has "$out" "tier=standard"
expect "--pr labels the pull request with its tier" gh_called 'pr edit 9 *--add-label review:standard*'
new_repo
gh_rule 0 'pr diff 9*' "printf '%s\n' '$(change docs/testing.md)'"
gh_rule 1 'pr edit 9 *' "echo 'label not found' >&2"
sh "$tier" --pr 9 > /dev/null 2>&1 && code=0 || code=$?
expect "a failed label still exits 0" [ "$code" = 0 ]
new_repo
gh_rule 0 'pr diff 9*' "true"
gh_rule 0 'pr edit 9 *' "true"
expect "an empty pull request diff is standard" has "$(sh "$tier" --pr 9)" "tier=standard"

# --label labels a pull request with the tier of a git range, for pr.sh right after a push, before GitHub has the new head
new_repo
mkdir -p docs && echo a > docs/a.md && git add docs && git commit -q -m "docs: a"
gh_rule 0 'pr edit 9 *' "true"
expect "--label prints the range's tier" has "$(sh "$tier" --label 9 HEAD~1..HEAD)" "tier=skip"
expect "--label labels the pull request" gh_called 'pr edit 9 *--add-label review:skip*'
expect "--label reads no pull request diff" ! gh_called 'pr diff*'

# --pr reads the pull request from git when origin has its head (#1059: gh pr diff refuses over 300 files), and a later round
# reviews what changed since the last review at the pull request's tier (#1088)
# pr_view <head> <reviews JSON>: gh pr view answers for pull request 9 into dev, opened by me
pr_view() {
    gh_rule 0 'pr view 9 *' "printf '%s\\n' '{\"baseRefName\":\"dev\",\"headRefOid\":\"$1\",\"author\":{\"login\":\"me\"},\"reviews\":$2}'"
}
# review_json <author> <tier> <commit the verdict names, empty for none> [<commit GitHub attaches>] [<state>]: one review whose first
# line is a verdict at the tier
review_json() {
    printf '{"author":{"login":"%s"},"state":"%s","body":"Verdict: request changes, reviewed by M (V), round 1, risk low, tier %s%s\\nsummary","commit":{"oid":"%s"}}' \
        "$1" "${5:-COMMENTED}" "$2" "${3:+, commit $3}" "${4:-$3}"
}
# commit_file <path>: commits a new file at the path and prints the commit
commit_file() {
    mkdir -p "$(dirname "$1")" && echo "$1" > "$1" && git add "$1" && git commit -q -m "chore: $1" && git rev-parse HEAD
}
# round <first path> <second path> <reviews JSON, with C1 for the first commit>: sets out to what review-tier.sh --pr 9 prints on a
# branch of two commits, c1 and c2
round() {
    new_repo
    git checkout -q -b feat/9-x
    c1=$(commit_file "$1")
    c2=$(commit_file "$2")
    git push -q origin HEAD:refs/pull/9/head
    git checkout -q dev
    pr_view "$c2" "$(printf '%s' "$3" | sed -e "s/C1/$c1/g" -e "s/C2/$c2/g")"
    gh_rule 0 'pr edit 9 *' "true"
    out=$(sh "$tier" --pr 9 2> /dev/null) || true
}
code=core/sharedLogic/src/commonMain/kotlin/a/Foo.kt
test=core/sharedLogic/src/jvmTest/kotlin/a/FooTest.kt
flow=.github/workflows/x.yml
round $code $test "[]"
expect "--pr reads the diff from git" ! gh_called 'pr diff*'
expect "--pr from git prints the tier" has "$out" "tier=standard"
expect "a first round reviews at the tier" has "$out" "review=standard"
expect "a first round names no commit" ! has "$out" "since="
round $code $test "[$(review_json me standard C1)]"
expect "a round after a review at the tier reviews the change since" has "$out" "review=light"
expect "that round names the reviewed commit" has "$out" "since=$c1"
expect "that round names its agent" has "$out" "agent=reviewer-light"
expect "that round keeps the pull request's tier" has "$out" "tier=standard"
round $flow $code "[$(review_json me deep C1)]"
expect "code after a deep review is a standard round" has "$out" "review=standard"
round $code $flow "[$(review_json me standard C1)]"
expect "a deep change after a standard review is a deep round" has "$out" "review=deep"
round $code docs/a.md "[$(review_json me standard C1)]"
expect "a docs change after a review is still a light round" has "$out" "review=light"
round $code $test "[$(review_json me light C1)]"
expect "a review below the tier does not count" has "$out" "review=standard"
round $code $test "[$(review_json other standard C1)]"
expect "a review by another account does not count" has "$out" "review=standard"
round $code $test "[$(review_json me standard 0000000000000000000000000000000000000000)]"
expect "a reviewed commit missing from the branch does not count" has "$out" "review=standard"
round $code $test "[$(review_json me standard '' C1)]"
expect "a verdict that names no commit does not count" has "$out" "review=standard"
round $code $test "[$(review_json me standard C1 0000000000000000000000000000000000000000)]"
expect "the commit the verdict names counts, not the one GitHub attaches" has "$out" "since=$c1"
round $code $test "[$(review_json me standard C1 C1 DISMISSED)]"
expect "a dismissed review does not count" has "$out" "review=standard"
round $code $test "[$(review_json me standard C1), $(review_json me standard C2)]"
expect "a review at the tier on the head needs the tier again" has "$out" "review=standard"
expect "a review on the head names no commit" ! has "$out" "since="
# A pull request whose diff names a path it cannot read gets no lighter round
new_repo
git checkout -q -b feat/9-x
c1=$(commit_file $code)
mkdir -p docs && echo a > 'docs/a b.md' && git add docs && git commit -q -m "docs: a b"
c2=$(git rev-parse HEAD)
git push -q origin HEAD:refs/pull/9/head
pr_view "$c2" "[$(review_json me standard "$c1")]"
gh_rule 0 'pr edit 9 *' "true"
out=$(sh "$tier" --pr 9 2> /dev/null) || true
expect "an unreadable path keeps the round at the tier" has "$out" "review=standard"
expect "an unreadable path names no commit" ! has "$out" "since="
# A force push: the reviewed commit exists, but is no longer on the branch
new_repo
git checkout -q -b feat/9-x
c1=$(commit_file $code)
git reset -q --hard dev
c2=$(commit_file $test)
git push -q origin HEAD:refs/pull/9/head
pr_view "$c2" "[$(review_json me standard "$c1")]"
gh_rule 0 'pr edit 9 *' "true"
out=$(sh "$tier" --pr 9 2> /dev/null) || true
expect "a reviewed commit no longer on the branch does not count" has "$out" "review=light"
expect "that force push names no commit" ! has "$out" "since="
# A merge of the base after the review brings in no one else's change
new_repo
git checkout -q -b feat/9-x
c1=$(commit_file $code)
git checkout -q dev
commit_file $flow > /dev/null
git push -q origin dev
git checkout -q feat/9-x
git merge -q --no-edit dev
c2=$(commit_file $test)
git push -q origin HEAD:refs/pull/9/head
pr_view "$c2" "[$(review_json me standard "$c1")]"
gh_rule 0 'pr edit 9 *' "true"
out=$(sh "$tier" --pr 9 2> /dev/null) || true
expect "a merge of the base after the review keeps the round light" has "$out" "review=light"
# The ADR rule through git's markdown driver
for case in "Context|standard" "Decision|deep"; do
    new_repo
    mkdir -p docs/adr
    printf '# 0001: A\n\nStatus: accepted\n\n## Context\nOne.\nTwo.\nThree.\nFour.\n\n## Decision\nFive.\nSix.\nSeven.\nEight.\n' > docs/adr/0001-a.md
    git add docs && git commit -q -m "docs: a" && git push -q origin dev
    git checkout -q -b feat/9-x
    if [ "${case%|*}" = Context ]; then sed -i 's/^Three\.$/Third./' docs/adr/0001-a.md; else sed -i 's/^Seven\.$/Seventh./' docs/adr/0001-a.md; fi
    git commit -q -am "docs: edit"
    expect "an ADR edit in its ${case%|*} section from git is ${case#*|}" [ "$(sh "$tier" dev...HEAD | sed -n 's/^tier=//p')" = "${case#*|}" ]
done
# --head: the commit pr.sh just pushed, before GitHub's head catches up
new_repo
git checkout -q -b feat/9-x
c1=$(commit_file $code)
c2=$(commit_file $flow)
git push -q origin HEAD:refs/pull/9/head
pr_view "$c1" "[]"
gh_rule 0 'pr edit 9 *' "true"
expect "--head classifies that commit" has "$(sh "$tier" --pr 9 --head HEAD 2> /dev/null || true)" "tier=deep"

finish_tests
