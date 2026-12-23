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

expect no docs/testing.md desktopApp/AGENTS.md sharedLogic/AGENTS.md build-logic/AGENTS.md \
    scripts/ci/affected.sh scripts/ci/affected-test.sh scripts/ci/nightly.sh scripts/ci/android-sdk.sh \
    desktopApp/src/test/kotlin/WindowTest.kt sharedUI/src/jvmTest/kotlin/ScreenTest.kt \
    ui-core/src/androidMain/kotlin/Theme.android.kt ui-core/src/jvmTest/kotlin/ThemeTest.kt \
    feature-reader/src/androidMain/kotlin/reader/PageRequests.android.kt feature-reader/src/jvmTest/kotlin/ReaderTest.kt \
    feature-player/src/androidMain/kotlin/player/PlayerScreen.android.kt feature-player/src/jvmTest/kotlin/player/PlayerTest.kt \
    feature-subscriptions/src/androidMain/kotlin/subscriptions/SubscriptionsScreen.android.kt feature-subscriptions/src/jvmTest/kotlin/subscriptions/SubscriptionsTest.kt \
    feature-settings/src/androidMain/kotlin/settings/SettingsScreen.android.kt feature-settings/src/jvmTest/kotlin/settings/SettingsTest.kt \
    sharedLogic/src/jvmSharedTest/kotlin/PlayerTest.kt sharedLogic/src/androidMain/kotlin/Engine.kt
expect yes desktopApp/src/main/kotlin/Window.kt sharedUI/src/jvmSharedMain/kotlin/Screen.kt \
    ui-core/src/commonMain/kotlin/core/Theme.kt feature-reader/src/commonMain/kotlin/reader/ReaderScreen.kt \
    feature-player/src/commonMain/kotlin/player/PlayerScreen.kt \
    feature-subscriptions/src/commonMain/kotlin/subscriptions/SubscriptionsScreen.kt \
    feature-settings/src/commonMain/kotlin/settings/SettingsScreen.kt \
    sharedLogic/src/commonMain/kotlin/Player.kt extension-api/src/commonMain/kotlin/Extension.kt \
    packaging/macos/tyba.icns gradle/wrapper/gradle-wrapper.properties scripts/ci/jdk.sh scripts/package/VerifyJars.java \
    scripts/package/appimage.sh scripts/package/appimage-smoke.sh scripts/package/libmpv.sh CHANGELOG.md LICENSE
