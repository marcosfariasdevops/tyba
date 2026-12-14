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
    ' "$workflow" | sed "s/^      - '\(.*\)'$/\1/; s/^!/!\//; /^[^!]/s|^|/|"
}

filters pull_request > "$tmp/.gitignore"
filters push > "$tmp/push-paths"
test -s "$tmp/.gitignore"
cmp "$tmp/.gitignore" "$tmp/push-paths"

expect() {
    expected=$1
    shift
    for path do
        actual=no
        if git -C "$tmp" -c core.excludesFile=/dev/null check-ignore --no-index -q "$path"; then
            actual=yes
        else
            status=$?
            [ "$status" -eq 1 ] || exit "$status"
        fi
        if [ "$actual" != "$expected" ]; then
            printf 'desktop paths: expected %s for %s, got %s\n' "$expected" "$path" "$actual" >&2
            exit 1
        fi
    done
}

expect no docs/testing.md desktopApp/AGENTS.md sharedLogic/AGENTS.md build-logic/AGENTS.md \
    desktopApp/src/test/kotlin/WindowTest.kt sharedUI/src/jvmTest/kotlin/ScreenTest.kt \
    sharedLogic/src/jvmSharedTest/kotlin/PlayerTest.kt sharedLogic/src/androidMain/kotlin/Engine.kt
expect yes desktopApp/src/main/kotlin/Window.kt sharedUI/src/jvmSharedMain/kotlin/Screen.kt \
    sharedLogic/src/commonMain/kotlin/Player.kt extension-api/src/commonMain/kotlin/Extension.kt \
    packaging/macos/tyba.icns gradle/wrapper/gradle-wrapper.properties CHANGELOG.md LICENSE
