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
is "an English string" "$(change sharedUI/src/commonMain/composeResources/values/strings.xml '    <string name="a">Old</string>' '    <string name="a">New</string>')" skip
is "a translated string with the same placeholders" "$(change androidApp/src/main/res/values-pt/strings.xml '    <string name="a">%1$s de %2$d</string>' '    <string name="a">%1$s em %2$d</string>')" skip
zh=sharedUI/src/commonMain/composeResources/values-zh/strings.xml
is "a new string without a placeholder" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +1,2 @@\n+    <string name="b">B</string>\n' "$zh" "$zh" "$zh" "$zh")" skip
is "a new string with a placeholder" "$(printf 'diff --git a/%s b/%s\n--- a/%s\n+++ b/%s\n@@ -1 +1,2 @@\n+    <string name="b">%%1$s</string>\n' "$zh" "$zh" "$zh" "$zh")" standard
is "a topic string file" "$(change sharedUI/src/commonMain/composeResources/values-pt/strings_about.xml '    <string name="a">Velho</string>' '    <string name="a">Novo</string>')" skip
is "a strings file below a values directory" "$(change sharedUI/src/commonMain/composeResources/values/x/strings.xml)" standard
is "a topic string file whose placeholder changed" "$(change sharedUI/src/commonMain/composeResources/values/strings_about.xml '    <string name="a">%1$s</string>' '    <string name="a">%2$s</string>')" standard
is "a string whose placeholder changed" "$(change sharedUI/src/commonMain/composeResources/values/strings.xml '    <string name="a">%1$s</string>' '    <string name="a">%1$d</string>')" standard
is "a string that lost a placeholder" "$(change androidApp/src/main/res/values-zh/strings.xml '    <string name="a">%1$s %2$s</string>' '    <string name="a">%1$s</string>')" standard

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

is "the root AGENTS.md" "$(change AGENTS.md)" light
is "a nested AGENTS.md" "$(change sharedUI/AGENTS.md)" light
is "a skill" "$(change .agents/skills/tyba-flow/SKILL.md)" light
is "a dev script" "$(change scripts/dev/start.sh)" light
is "a test" "$(change sharedLogic/src/jvmTest/kotlin/a/FooTest.kt)" light
is "the testing module" "$(change testing/src/commonMain/kotlin/a/FakeFoo.kt)" light

is "shared code" "$(change sharedLogic/src/commonMain/kotlin/a/Foo.kt)" standard
is "a screen" "$(change sharedUI/src/commonMain/kotlin/a/FooScreen.kt)" standard
is "an unknown root file" "$(change foo.bin)" standard

is "an ADR" "$(change docs/adr/0017-github-forge.md)" deep
is "the extension API" "$(change extension-api/src/commonMain/kotlin/a/Api.kt)" deep
is "a Room schema" "$(change sharedLogic/schemas/a.TybaDatabase/28.json)" deep
is "a Room migration" "$(change sharedLogic/src/commonMain/kotlin/a/Migration27To28.kt)" deep
is "build-logic" "$(change build-logic/convention/src/main/kotlin/a.kt)" deep
is "a module build file" "$(change sharedLogic/build.gradle.kts)" deep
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
is "a path with a space" "$(printf 'diff --git a/sharedLogic/x.md docs/Y.kt b/sharedLogic/x.md docs/Y.kt\n')" standard
is "a quoted path" "$(printf 'diff --git "a/docs/a\\tb.md" "b/docs/a\\tb.md"\n')" standard
is "text with no diff header" "+ some line" standard

is "docs and code" "$(change docs/testing.md; change sharedLogic/src/commonMain/kotlin/a/Foo.kt)" standard
is "code and a workflow" "$(change sharedLogic/src/commonMain/kotlin/a/Foo.kt; change .github/workflows/ci.yml)" deep
is "a doc moved into code" "$(printf 'diff --git a/docs/a.md b/sharedLogic/src/commonMain/kotlin/a/A.kt\nrename from docs/a.md\nrename to sharedLogic/src/commonMain/kotlin/a/A.kt\n')" standard

out=$(printf '%s\n' "$(change .agents/skills/tyba-flow/SKILL.md; change docs/testing.md)" | sh "$tier" -)
expect "light names reviewer-light" has "$out" "agent=reviewer-light"
expect "the reason names the deciding path" has "$out" "reason=.agents/skills/tyba-flow/SKILL.md"
expect "standard names reviewer" has "$(printf '%s\n' "$(change sharedLogic/src/commonMain/kotlin/a/Foo.kt)" | sh "$tier" -)" "agent=reviewer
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
gh_rule 0 'pr diff 9*' "printf '%s\n' '$(change sharedLogic/src/commonMain/kotlin/a/Foo.kt)'"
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

finish_tests
