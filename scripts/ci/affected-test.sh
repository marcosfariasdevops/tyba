#!/bin/sh
# why: affected.sh decides what CI builds, so a wrong mapping silently skips a module's checks; CI runs this before it (#451)
# Usage: sh scripts/ci/affected-test.sh
set -eu
cd "$(dirname "$0")/../.."
failed=0

# expect <changed paths, one per line> <expected check= value>
expect() {
    got=$(printf '%s\n' "$1" | sh scripts/ci/affected.sh - | sed -n 's/^check=//p')
    if [ "$got" != "$2" ]; then
        printf 'FAIL %s\n  want: %s\n  got:  %s\n' "$(echo "$1" | tr '\n' ' ')" "$2" "$got"
        failed=1
    fi
}

all="check coverageRatchet"
# why: build-logic is its own build, so its tests (and spotless and detekt) run only when a path it reads changes (#756, #758)
bl="check coverageRatchet :build-logic:convention:test"

# Nothing Gradle reads
expect "docs/testing.md" ""
expect "README.md
AGENTS.md
sharedUI/AGENTS.md
iosApp/AGENTS.md
build-logic/AGENTS.md
.codex/agents/reviewer.toml
.codex/hooks.json
docs/adr/0001-stack-and-platforms.md" ""
expect "scripts/check/docs.sh
design/README.md
scripts/release/tag.sh
packaging/flatpak/x.yml
.github/workflows/nightly.yml
.github/workflows/nightly-report.yml
.github/workflows/ios.yml
.github/workflows/release.yml
.github/workflows/tag-release.yml
.github/workflows/pr-agent.yml
.github/workflows/review.yml
.github/workflows/record-screenshots.yml
.github/workflows/device-libraries.yml
.github/workflows/benchmark.yml
.pr_agent.toml
.antigravityignore
.agents/skills/a/SKILL.md
.claude/skills/a/SKILL.md" ""
expect ".github/ISSUE_TEMPLATE/bug_report.yml
.github/ISSUE_TEMPLATE/config.yml
.github/pull_request_template.md
CODE_OF_CONDUCT.md" ""

# Global files run everything; the ones build-logic reads also run its tests
expect "build.gradle.kts" "$bl"
expect "settings.gradle.kts" "$all"
expect "gradle.properties" "$all"
expect "gradle/libs.versions.toml" "$bl"
expect "gradle/dependency-floors.txt" "$bl"
expect "gradle/wrapper/gradle-wrapper.properties" "$bl"
expect "build-logic/convention/src/main/kotlin/Conventions.kt" "$bl"
expect "build-logic/convention/src/test/kotlin/JmodsTest.kt" "$bl"
expect "build-logic/convention/build.gradle.kts" "$bl"
expect "scripts/package/VerifyJars.java" "$bl"
expect "config/lint/lint.xml" "$all"
expect ".editorconfig" "$bl"
expect ".github/workflows/ci.yml" "$all"
expect ".github/actions/gradle/action.yml" "$all"
expect "scripts/ci/affected.sh" "$all"
expect "some-new-dir/file" "$all"
expect "docs/a.md
gradle/libs.versions.toml" "$bl"

# A module, the modules that depend on it, and :architecture for ArchitectureTest
expect "desktopApp/src/main/kotlin/Main.kt" ":architecture:check :desktopApp:check coverageRatchet"
expect "iosApp/src/iosMain/kotlin/MainViewController.kt" ":architecture:check coverageRatchet"
expect "desktop-webview/src/main/kotlin/A.kt" ":architecture:check :desktop-webview:check :desktopApp:check :harness:check coverageRatchet"
expect "harness/src/main/kotlin/A.kt" ":architecture:check :harness:check coverageRatchet"
expect "harness/fixtures/fake-channel/manifest.json" ":architecture:check :desktopApp:check :harness:check coverageRatchet"
expect "androidApp/src/main/AndroidManifest.xml" ":architecture:check :androidApp:check :baselineprofile:check coverageRatchet"
expect "baselineprofile/build.gradle.kts" ":architecture:check :androidApp:check :baselineprofile:check coverageRatchet"
ui=":architecture:check :sharedUI:check :androidApp:check :desktopApp:check :baselineprofile:check coverageRatchet"
expect "sharedUI/src/commonMain/kotlin/App.kt" "$ui"
expect "CHANGELOG.md" "$ui"
expect "LICENSE" "$ui"
expect "scripts/release/changelog.sh" "$ui"
core=":architecture:check :ui-core:check :feature-reader:check :feature-player:check :feature-subscriptions:check :feature-settings:check :sharedUI:check :androidApp:check :desktopApp:check :baselineprofile:check coverageRatchet"
expect "ui-core/src/commonMain/kotlin/core/Theme.kt" "$core"
expect "feature-reader/src/commonMain/kotlin/reader/ReaderScreen.kt" ":architecture:check :feature-reader:check :sharedUI:check :androidApp:check :desktopApp:check :baselineprofile:check coverageRatchet"
expect "feature-player/src/commonMain/kotlin/player/PlayerScreen.kt" ":architecture:check :feature-player:check :sharedUI:check :androidApp:check :desktopApp:check :baselineprofile:check coverageRatchet"
expect "feature-subscriptions/src/commonMain/kotlin/subscriptions/SubscriptionsScreen.kt" ":architecture:check :feature-subscriptions:check :sharedUI:check :androidApp:check :desktopApp:check :baselineprofile:check coverageRatchet"
expect "feature-settings/src/commonMain/kotlin/settings/SettingsScreen.kt" ":architecture:check :feature-settings:check :sharedUI:check :androidApp:check :desktopApp:check :baselineprofile:check coverageRatchet"
logic=":sharedLogic:check :testing:check :architecture:check :ui-core:check :feature-reader:check :feature-player:check :feature-subscriptions:check :feature-settings:check :sharedUI:check :androidApp:check :desktop-webview:check :desktopApp:check :harness:check :baselineprofile:check coverageRatchet"
expect "sharedLogic/src/commonMain/kotlin/A.kt" "$logic"
expect "testing/src/jvmMain/kotlin/Fakes.kt" "$logic"
expect "extension-api/src/commonMain/kotlin/A.kt" ":extension-api:check $logic"
expect "desktopApp/x.kt
docs/a.md" ":architecture:check :desktopApp:check coverageRatchet"

# Files one root task reads: the floors only coverageRatchet, the detekt config only the detekt tasks
out=$(printf 'settings.gradle.kts\nconfig/detekt/detekt.yml\n' | sh scripts/ci/affected.sh - | grep -v -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=spotlessCheck :build-logic:convention:spotlessCheck|static=detektChecks :build-logic:convention:detektChecks :extension-api:checkKotlinAbi|check=$bl|lint=lint|" ] || { echo "FAIL detekt config and a global file: $out"; failed=1; }
expect "config/coverage/floors.properties" "coverageRatchet"
expect "config/coverage/floors.properties
desktopApp/x.kt" ":architecture:check :desktopApp:check coverageRatchet"
out=$(printf 'config/detekt/detekt.yml\n' | sh scripts/ci/affected.sh - | grep -v -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=|static=detektChecks :build-logic:convention:detektChecks|check=|lint=|" ] || { echo "FAIL detekt config: $out"; failed=1; }
out=$(printf 'config/detekt/detekt.yml\nconfig/coverage/floors.properties\n' | sh scripts/ci/affected.sh - | grep -v -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=|static=detektChecks :build-logic:convention:detektChecks|check=coverageRatchet|lint=|" ] || { echo "FAIL detekt config and floors: $out"; failed=1; }
out=$(printf 'config/detekt/detekt.yml\ndesktopApp/x.kt\n' | sh scripts/ci/affected.sh - | grep -v -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=:architecture:spotlessCheck :desktopApp:spotlessCheck|static=detektChecks :build-logic:convention:detektChecks|check=:architecture:check :desktopApp:check coverageRatchet|lint=|" ] || { echo "FAIL detekt config and a module: $out"; failed=1; }

# Unconditional --all (push to master, or fallback when dev's base commit is unavailable)
out=$(sh scripts/ci/affected.sh --all | grep -v -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=spotlessCheck :build-logic:convention:spotlessCheck|static=detektChecks :build-logic:convention:detektChecks :extension-api:checkKotlinAbi|check=check coverageRatchet :build-logic:convention:test|lint=lint|" ] || { echo "FAIL --all: $out"; failed=1; }

# A path with a space is one path
expect "docs/a b.md" ""

# A move lists both modules (git diff --no-renames)
tmp=$(mktemp -d)
git init -q "$tmp" && mkdir -p "$tmp/harness" "$tmp/desktopApp" && echo x > "$tmp/harness/A.kt"
git -C "$tmp" add . && git -C "$tmp" -c user.name=t -c user.email=t@t commit -qm a --no-verify
git -C "$tmp" mv harness/A.kt desktopApp/A.kt && git -C "$tmp" -c user.name=t -c user.email=t@t commit -qm b --no-verify
moved=$(git -C "$tmp" diff --no-renames --name-only HEAD~1 HEAD | sh scripts/ci/affected.sh - | sed -n 's/^check=//p')
rm -rf "$tmp"
[ "$moved" = ":architecture:check :desktopApp:check :harness:check coverageRatchet" ] || { echo "FAIL move: $moved"; failed=1; }

# The spotless and static steps name the same modules
out=$(printf 'desktopApp/x.kt\n' | sh scripts/ci/affected.sh - | grep -v -e '^check=' -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=:architecture:spotlessCheck :desktopApp:spotlessCheck|static=:architecture:detektChecks :desktopApp:detektChecks|lint=|" ] || { echo "FAIL static: $out"; failed=1; }
out=$(printf 'build.gradle.kts\n' | sh scripts/ci/affected.sh - | grep -v -e '^check=' -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=spotlessCheck :build-logic:convention:spotlessCheck|static=detektChecks :build-logic:convention:detektChecks :extension-api:checkKotlinAbi|lint=lint|" ] || { echo "FAIL static all: $out"; failed=1; }
out=$(printf 'docs/a.md\n' | sh scripts/ci/affected.sh - | grep -v -e '^compile=' -e '^android=' -e '^goldens=' -e '^ios=' | tr '\n' '|')
[ "$out" = "spotless=|static=|check=|lint=|" ] || { echo "FAIL none: $out"; failed=1; }
out=$(printf 'site/src/pages/index.astro\nsite/package-lock.json\n.github/workflows/site.yml\n' | sh scripts/ci/affected.sh - | tr '\n' '|')
[ "$out" = "spotless=|static=|check=|lint=|compile=|android=|goldens=|ios=|" ] || { echo "FAIL site: $out"; failed=1; }

# The extension contract's ABI dumps are checked whenever extension-api is touched, the light gate included (#2397)
out=$(printf 'extension-api/api/jvm/extension-api.api\n' | sh scripts/ci/affected.sh - | sed -n 's/^static=//p')
case " $out " in *" :extension-api:checkKotlinAbi "*) ;; *) echo "FAIL ABI check: $out"; failed=1 ;; esac
out=$(printf 'extension-api/build.gradle.kts\nconfig/detekt/detekt.yml\n' | sh scripts/ci/affected.sh - | sed -n 's/^static=//p')
[ "$out" = "detektChecks :build-logic:convention:detektChecks :extension-api:checkKotlinAbi" ] || { echo "FAIL ABI check beside detekt config: $out"; failed=1; }

# Android lint only for the affected modules that have it (the Android library and app conventions)
out=$(printf 'sharedLogic/src/commonMain/kotlin/A.kt\n' | sh scripts/ci/affected.sh - | sed -n 's/^lint=//p')
[ "$out" = ":sharedLogic:lint :ui-core:lint :feature-reader:lint :feature-player:lint :feature-subscriptions:lint :feature-settings:lint :sharedUI:lint :androidApp:lint" ] || { echo "FAIL lint logic: $out"; failed=1; }
out=$(printf 'extension-api/src/commonMain/kotlin/A.kt\n' | sh scripts/ci/affected.sh - | sed -n 's/^lint=//p')
[ "$out" = ":extension-api:lint :sharedLogic:lint :ui-core:lint :feature-reader:lint :feature-player:lint :feature-subscriptions:lint :feature-settings:lint :sharedUI:lint :androidApp:lint" ] || { echo "FAIL lint api: $out"; failed=1; }

# The light gate's compile tasks (#964): the affected modules' main and test compilations, by each module's convention plugin
out=$(printf 'desktopApp/x.kt\n' | sh scripts/ci/affected.sh - | sed -n 's/^compile=//p')
[ "$out" = ":architecture:compileKotlin :architecture:compileTestKotlin :desktopApp:compileKotlin :desktopApp:compileTestKotlin" ] ||
    { echo "FAIL compile jvm: $out"; failed=1; }
out=$(printf 'sharedUI/src/commonMain/kotlin/A.kt\n' | sh scripts/ci/affected.sh - | sed -n 's/^compile=//p')
want=":architecture:compileKotlin :architecture:compileTestKotlin :sharedUI:compileKotlinJvm :sharedUI:compileTestKotlinJvm"
want="$want :sharedUI:compileAndroidMain :sharedUI:compileAndroidHostTest :androidApp:compileDebugKotlin :androidApp:compileDebugUnitTestKotlin"
want="$want :desktopApp:compileKotlin :desktopApp:compileTestKotlin :baselineprofile:compileNonMinifiedReleaseKotlin"
[ "$out" = "$want" ] || { echo "FAIL compile ui: $out"; failed=1; }
out=$(printf 'docs/a.md\nconfig/detekt/detekt.yml\n' | sh scripts/ci/affected.sh - | sed -n 's/^compile=//p')
[ -z "$out" ] || { echo "FAIL compile none: $out"; failed=1; }
out=$(printf 'extension-api/src/commonMain/kotlin/A.kt\n' | sh scripts/ci/affected.sh - | sed -n 's/^compile=//p')
case "$out" in ":extension-api:compileKotlinJvm :extension-api:compileTestKotlinJvm :extension-api:compileAndroidMain :sharedLogic:"*) ;;
    *) echo "FAIL compile without an Android host test: $out"; failed=1 ;; esac
# why: every module compiles in a global change, so a module of a kind compile_tasks does not know fails here rather than going unchecked
out=$(sh scripts/ci/affected.sh --all | sed -n 's/^compile=//p')
for m in $(sed -n 's/^include(\(.*\))/\1/p' settings.gradle.kts | tr -d '": ' | tr ',' ' '); do
    case " $out " in *" :$m:compile"*) ;; *) echo "FAIL compile --all misses $m"; failed=1 ;; esac
done
case " $out " in *" :build-logic:convention:compileTestKotlin "*) ;; *) echo "FAIL compile --all misses build-logic"; failed=1 ;; esac

# The tests job leaves the Android unit tests and the goldens to jobs of their own (#1505), so every module whose check holds them must name them
# split <changed paths> <expected android=> <expected goldens=>
split() {
    out=$(printf '%s\n' "$1" | sh scripts/ci/affected.sh - | grep -e '^android=' -e '^goldens=' | tr '\n' '|')
    [ "$out" = "android=$2|goldens=$3|" ] || { echo "FAIL split $1: $out"; failed=1; }
}
split "sharedLogic/src/commonMain/kotlin/A.kt" ":sharedLogic:testAndroidHostTest :sharedUI:testAndroidHostTest :androidApp:test" ":sharedUI:verifyScreenshots"
split "sharedUI/src/commonMain/kotlin/A.kt" ":sharedUI:testAndroidHostTest :androidApp:test" ":sharedUI:verifyScreenshots"
split "androidApp/src/main/AndroidManifest.xml" ":androidApp:test" ""
split "desktopApp/x.kt" "" ""
split "config/coverage/floors.properties" "" ""
split "docs/a.md" "" ""
split "site/src/pages/index.astro" "" ""
split "build.gradle.kts" ":sharedLogic:testAndroidHostTest :sharedUI:testAndroidHostTest :androidApp:test" ":sharedUI:verifyScreenshots"
out=$(sh scripts/ci/affected.sh --all | grep -e '^android=' -e '^goldens=' | tr '\n' ' ')
for f in $(git grep -l -e 'enableAndroidHostTest(' -- '*/build.gradle.kts'); do
    case $out in *":${f%%/*}:testAndroidHostTest "*) ;; *) echo "FAIL split --all misses $f"; failed=1 ;; esac
done

# ios <changed path> <work|detekt|none>: the iOS check runs for iosApp and every module it is built from, its detekt alone for the detekt
# config, and nothing for any other
ios() {
    got=$(printf '%s\n' "$1" | sh scripts/ci/affected.sh - | sed -n 's/^ios=//p')
    case $2 in
        work) want="-Pios :iosApp:spotlessCheck detektIosChecks :iosApp:compileKotlinIosArm64 :extension-api:compileTestKotlinIosArm64 :sharedLogic:compileTestKotlinIosArm64 :extension-api:checkKotlinAbi" ;;
        detekt) want="-Pios detektIosChecks" ;;
        *) want= ;;
    esac
    [ "$got" = "$want" ] || { echo "FAIL ios $1: $got"; failed=1; }
}
ios "iosApp/src/iosMain/kotlin/MainViewController.kt" work
ios "iosApp/build.gradle.kts" work
ios "sharedLogic/src/commonMain/kotlin/A.kt" work
ios "sharedLogic/src/iosMain/kotlin/A.kt" work
ios "sharedLogic/src/iosTest/kotlin/A.kt" work
ios "testing/src/commonMain/kotlin/A.kt" work
ios "extension-api/src/commonMain/kotlin/A.kt" work
ios "feature-reader/src/commonMain/kotlin/A.kt" work
ios "sharedUI/src/commonMain/kotlin/A.kt" work
ios "gradle/libs.versions.toml" work
ios "config/detekt/detekt.yml" detekt
ios "config/detekt/detekt.yml
desktopApp/x.kt" detekt
ios "config/detekt/detekt.yml
iosApp/x.kt" work
ios "desktopApp/x.kt" none
ios "androidApp/src/main/AndroidManifest.xml" none
ios "config/coverage/floors.properties" none
ios "iosApp/AGENTS.md" none
ios "docs/a.md" none

# A tree from before iosApp, as the benchmark's fixed commits are, has none of the ios job's tasks
old=$(mktemp -d)
trap 'rm -rf "$old"' EXIT
git ls-files '*.gradle.kts' scripts/ci | grep -v '^iosApp/' | tar -cf - -T - | tar -xf - -C "$old"
for paths in "sharedUI/x.kt" "iosApp/x.kt" "config/detekt/detekt.yml"; do
    got=$(cd "$old" && printf '%s\n' "$paths" | sh scripts/ci/affected.sh - | grep '^ios=')
    [ "$got" = "ios=" ] || { echo "FAIL ios without iosApp, $paths: $got"; failed=1; }
done
got=$(cd "$old" && sh scripts/ci/affected.sh --all | grep '^ios=')
[ "$got" = "ios=" ] || { echo "FAIL ios without iosApp, --all: $got"; failed=1; }

# A push to dev (--all-if-affected): non-Gradle paths or empty diff skip Gradle (including compile=); any Gradle-relevant path expands to --all (#1265)
all_out=$(sh scripts/ci/affected.sh --all | tr '\n' '|')
empty_out="spotless=|static=|check=|lint=|compile=|android=|goldens=|ios=|"
out=$(printf '' | sh scripts/ci/affected.sh --all-if-affected - | tr '\n' '|')
[ "$out" = "$empty_out" ] || { echo "FAIL --all-if-affected empty: $out"; failed=1; }
out=$(printf 'docs/testing.md\n.github/workflows/review.yml\nscripts/check/scopes.py\n' | sh scripts/ci/affected.sh --all-if-affected - | tr '\n' '|')
[ "$out" = "$empty_out" ] || { echo "FAIL --all-if-affected none: $out"; failed=1; }
out=$(printf 'docs/testing.md\ndesktopApp/x.kt\n' | sh scripts/ci/affected.sh --all-if-affected - | tr '\n' '|')
[ "$out" = "$all_out" ] || { echo "FAIL --all-if-affected mixed: $out"; failed=1; }
for p in "desktopApp/x.kt" "config/coverage/floors.properties" "config/detekt/detekt.yml" ".github/workflows/ci.yml"; do
    out=$(printf '%s\n' "$p" | sh scripts/ci/affected.sh --all-if-affected - | tr '\n' '|')
    [ "$out" = "$all_out" ] || { echo "FAIL --all-if-affected $p: $out"; failed=1; }
done

[ $failed = 0 ] && echo "affected.sh: all cases pass"
exit $failed
