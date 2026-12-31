#!/bin/sh
# Verify the ordered inclusion and exclusion patterns for both desktop events.
set -eu
workflow=${1:-.github/workflows/desktop.yml}
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
git init -q "$tmp"

filters() {
    awk -v event="$1" '
        $0 == "  " event ":" { inside=1; next }
        inside && /^  [^ ]/ { exit }
        inside && /^    paths:$/ { paths=1; next }
        paths && /^      - / { print; next }
        paths { exit }
    ' "$workflow" | sed "s/^      - '\(.*\)'$/\1/"
}

filters pull_request > "$tmp/pr-paths"
filters push > "$tmp/push-paths"
test -s "$tmp/pr-paths"
cmp "$tmp/pr-paths" "$tmp/push-paths"

expect() {
    expected=$1
    shift
    for path do
        actual=no
        while IFS= read -r pattern; do
            case $pattern in
                '!'*) candidate=no; pattern=${pattern#!} ;;
                *) candidate=yes ;;
            esac
            # Apply each positive glob independently so an ignored parent cannot mask an exclusion.
            printf '/%s\n' "$pattern" > "$tmp/.gitignore"
            if git -C "$tmp" -c core.excludesFile=/dev/null check-ignore --no-index -q "$path"; then
                actual=$candidate
            else
                status=$?
                [ "$status" -eq 1 ] || exit "$status"
            fi
        done < "$tmp/pr-paths"
        if [ "$actual" != "$expected" ]; then
            printf 'desktop paths: expected %s for %s, got %s\n' "$expected" "$path" "$actual" >&2
            exit 1
        fi
    done
}

# why: a Kotlin change alone starts no macOS or Windows runner (#1549); the nightly run builds it
expect no docs/testing.md app/desktopApp/AGENTS.md core/sharedLogic/AGENTS.md build-logic/AGENTS.md CHANGELOG.md LICENSE \
    scripts/ci/affected.sh scripts/ci/affected-test.sh scripts/ci/nightly.sh scripts/ci/android-sdk.sh \
    .github/workflows/ci.yml .github/workflows/release.yml .github/actions/gradle/action.yml \
    app/desktop-webview/src/main/kotlin/WebKitGtkDriver.kt app/desktop-webview/AGENTS.md \
    app/desktopApp/src/main/kotlin/Window.kt app/desktopApp/src/test/kotlin/WindowTest.kt \
    app/sharedUI/build.gradle.kts app/sharedUI/src/jvmSharedMain/kotlin/Screen.kt app/sharedUI/src/jvmTest/kotlin/ScreenTest.kt \
    app/ui-core/src/commonMain/kotlin/core/Theme.kt app/feature/reader/src/commonMain/kotlin/reader/ReaderScreen.kt \
    app/feature/player/src/commonMain/kotlin/player/PlayerScreen.kt app/feature/settings/src/commonMain/kotlin/settings/SettingsScreen.kt \
    app/feature/subscriptions/src/commonMain/kotlin/subscriptions/SubscriptionsScreen.kt \
    core/sharedLogic/src/commonMain/kotlin/Player.kt extension-api/src/commonMain/kotlin/Extension.kt \
    build-logic/convention/src/test/kotlin/JmodsTest.kt packaging/flatpak/io.gitlab.marcosfariasdev.tyba.yml
expect yes scripts/package/WebViewSmoke.java app/desktopApp/build.gradle.kts app/desktop-webview/build.gradle.kts app/desktopApp/proguard-rules.pro packaging/macos/tyba.icns packaging/windows/tyba.ico \
    build-logic/convention/src/main/kotlin/Conventions.kt gradle/libs.versions.toml gradle/wrapper/gradle-wrapper.properties \
    build.gradle.kts settings.gradle.kts gradle.properties scripts/ci/jdk.sh scripts/release/version.sh .github/workflows/desktop.yml \
    scripts/package/VerifyJars.java scripts/package/appimage.sh scripts/package/appimage-smoke.sh scripts/package/libmpv.sh \
    scripts/package/metainfo.sh scripts/package/msi-smoke.sh scripts/package/device-library.sh scripts/package/SpeechSmoke.java scripts/package/TranslationSmoke.java core/sharedLogic/speech/src/lib.rs core/sharedLogic/translation/src/lib.rs packaging/appimage/AppRun packaging/flatpak/tyba.sh packaging/flatpak/io.gitlab.marcosfariasdev.tyba.desktop \
    packaging/flatpak/io.gitlab.marcosfariasdev.tyba.svg packaging/flatpak/io.gitlab.marcosfariasdev.tyba.metainfo.xml

# why: a milestone's draft builds no packages, so without this event its pull request would never build them (#1546)
grep -q '^    types: .*ready_for_review' "$workflow" || {
    echo 'desktop.yml: pull_request does not run on ready_for_review' >&2
    exit 1
}

# why: the paths above leave Kotlin changes to the nightly run and the release to its own call and the check
# before it to a run by hand, so losing one would go unseen
for trigger in schedule workflow_call workflow_dispatch; do
    awk -v key="  $trigger:" '/^on:$/ { on=1; next } on && /^[^ ]/ { exit } on && $0 == key { found=1 } END { exit !found }' "$workflow" || {
        printf 'desktop.yml: the %s trigger is missing\n' "$trigger" >&2
        exit 1
    }
done
