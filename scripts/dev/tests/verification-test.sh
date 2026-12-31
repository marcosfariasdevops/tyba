#!/bin/sh
# why: a dependency change without gradle/verification-metadata.xml fails every Gradle build in CI; scripts/check/verification.sh names
# the fix first (#888)
# Usage: sh scripts/dev/tests/verification-test.sh
. "$(dirname "$0")/lib.sh"
check=$scripts/check/verification.sh

# change <file> <line> <message>: a commit on a branch off dev that appends the line to the file
change() {
    git checkout -q -B work dev
    mkdir -p "$(dirname "$1")"
    printf '%s\n' "$2" >> "$1"
    git add "$1"
    git commit -q -m "$3"
}

passes() { sh "$check" dev > /dev/null 2>&1; }

new_repo
mkdir -p gradle core/sharedLogic
printf '[versions]\nkotlin = "1"\n' > gradle/libs.versions.toml
echo 'plugins { }' > core/sharedLogic/build.gradle.kts
echo '<verification-metadata/>' > gradle/verification-metadata.xml
git add -A && git commit -q -m "chore: build" && git push -q origin dev

change gradle/libs.versions.toml 'ktor = "3"' "build: bump"
expect "a catalog change without the metadata fails" ! passes
expect "the failure names the script" has "$(sh "$check" dev 2>&1 || true)" "sh scripts/dev/verification.sh"
echo '<verification-metadata> </verification-metadata>' > gradle/verification-metadata.xml
git commit -qam "build: regenerate"
expect "a catalog change with the metadata passes" passes

change core/sharedLogic/build.gradle.kts '    implementation(libs.okio)' "build: add okio"
expect "a new dependency line fails" ! passes
change core/sharedLogic/build.gradle.kts '    implementation("com.example:lib:1.0")' "build: add lib"
expect "a coordinate string fails" ! passes
change core/sharedLogic/build.gradle.kts '    alias(libs.plugins.ksp)' "build: add ksp"
expect "a plugin alias fails" ! passes
change core/sharedLogic/build.gradle.kts '// why: implementation(libs.okio) is not needed' "docs: comment"
expect "a comment passes" passes
change core/sharedLogic/build.gradle.kts 'tasks.register("x")' "build: a task"
expect "a line with no dependency passes" passes
change core/sharedLogic/build.gradle.kts 'val version = 1' "build: x

Verification-Metadata: unchanged"
expect "the trailer passes a flagged line" passes
change README.md 'text' "docs: readme"
expect "a change outside the build passes" passes

finish_tests
