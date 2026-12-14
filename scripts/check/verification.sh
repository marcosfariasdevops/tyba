#!/bin/sh
# Fails a change that adds, removes or bumps a dependency without gradle/verification-metadata.xml changing (Gradle dependency
# verification, ADR 0022): Gradle would fail every build that resolves the new artifact, so this names the fix before CI spends a
# Gradle run on it. A dependency change is one of
# - gradle/libs.versions.toml, gradle/dependency-floors.txt or gradle/wrapper/gradle-wrapper.properties changed
# - a changed line (not a comment) of a *.gradle.kts or of build-logic's Kotlin names a dependency or a plugin: libs., a
#   "group:name:version" string, a dependency configuration call, id(...), alias(...), a version, findLibrary, dependencies.create
# A line it flags wrongly (regenerating leaves the file as it is) passes with a "Verification-Metadata: unchanged" trailer in a commit
# of the change.
# Usage: sh scripts/check/verification.sh <base ref>
set -eu
cd "$(git rev-parse --show-toplevel)"
[ $# -eq 1 ] || { echo "usage: $0 <base ref>" >&2; exit 2; }
base=$(git merge-base "$1" HEAD) || { echo "verification.sh: no merge base with $1; run git fetch origin, or pass a base ref" >&2; exit 1; }
changed=$(git diff --no-renames --name-only "$base" HEAD)

case "
$changed
" in *"
gradle/verification-metadata.xml
"*) echo "verification.sh: gradle/verification-metadata.xml changed with the build"; exit 0 ;; esac

why=$(printf '%s\n' "$changed" | grep -xE 'gradle/libs\.versions\.toml|gradle/dependency-floors\.txt|gradle/wrapper/gradle-wrapper\.properties' | head -n 1 || true)
if [ -z "$why" ]; then
    conf='implementation|api|compileOnly|runtimeOnly|classpath|ksp|kover|detektPlugins|lintChecks|coreLibraryDesugaring|baselineProfile'
    why=$(git diff -U0 --no-renames "$base" HEAD -- '*.gradle.kts' 'build-logic/*.kt' | grep -E '^[+-]' | grep -vE '^(\+\+\+|---) ' |
        grep -vE '^[+-][[:space:]]*(//|\*|/\*)' |
        grep -E "libs\.|\"[A-Za-z0-9_.-]+:[A-Za-z0-9_.-]+:[^\"]*\"|(^|[^A-Za-z0-9_])($conf|[a-z][A-Za-z0-9]*(Implementation|Api|CompileOnly|RuntimeOnly))\(|(^|[^A-Za-z0-9_])(id|alias)\(|[Vv]ersion[[:space:]]*(=|\(|\")|findLibrary|dependencies\.create" |
        head -n 1 || true)
fi
[ -n "$why" ] || { echo "verification.sh: no dependency change"; exit 0; }

if git log --format=%B "$base..HEAD" | grep -qx 'Verification-Metadata: unchanged'; then
    echo "verification.sh: a commit says the dependencies did not change (Verification-Metadata: unchanged)"
    exit 0
fi
echo "verification.sh: the dependencies changed ($why), but gradle/verification-metadata.xml did not." >&2
echo "Run sh scripts/dev/verification.sh and commit gradle/verification-metadata.xml and gradle/verification-keyring.keys" >&2
echo "(if the file comes out the same, add the trailer Verification-Metadata: unchanged to the commit)." >&2
exit 1
