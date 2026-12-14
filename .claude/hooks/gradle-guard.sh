#!/bin/sh
# PreToolUse hook on Bash for every Claude Code session: sh .claude/hooks/gradle-guard.sh
# CI is the only gate (AGENTS.md, ADR 0015): a local Gradle run of a test suite, check or a static analysis task spends the machine's
# memory on work CI repeats; one module's tests filtered with --tests pass. Reads the tool call as JSON on stdin and denies it (exit 2, reason on stderr) when a gradlew or tyba-gradle
# command names one of those tasks. Compile, assemble, run, screenshot and other tasks pass.
set -eu
command=$(jq -r '.tool_input.command // ""')
printf '%s' "$command" | grep -Eq '(gradlew|tyba-gradle)' || exit 0
# why: a task is a whole word, maybe with a :module: prefix, so compileTestKotlinJvm and :testing:compileKotlinJvm pass
blocked='(^|[[:space:]]|:)(build|check|test|allTests|jvmTest|desktopTest|testDebugUnitTest|testReleaseUnitTest|test[A-Za-z]*HostTest|spotlessCheck|detekt[A-Za-z]*|lint[A-Za-z]*|kover[A-Za-z]*Report|coverageRatchet|pitest)([[:space:]]|$|;|&|\|)'
# why: one module's tests filtered with --tests take seconds to a minute and answer what a push would wait minutes for (#1022); a whole
# suite, check, coverage and the static tasks stay in CI
single='(^|[[:space:]]):[A-Za-z0-9-]+:(jvmTest|test|testDebugUnitTest|test[A-Za-z]*HostTest)([[:space:]]|$)'
others='(^|[[:space:]]|:)(build|check|allTests|desktopTest|testReleaseUnitTest|spotlessCheck|detekt[A-Za-z]*|lint[A-Za-z]*|kover[A-Za-z]*Report|coverageRatchet|pitest)([[:space:]]|$|;|&|\|)'
if printf '%s' "$command" | grep -Eq -- '--tests[[:space:]=]' && printf '%s' "$command" | grep -Eq "$single" &&
    ! printf '%s' "$command" | grep -Eq "$others" && ! printf '%s' "$command" | grep -Eq '(^|[[:space:]])(test|jvmTest)([[:space:]]|$)'; then
    exit 0
fi
if printf '%s' "$command" | grep -Eq "$blocked"; then
    echo "gradle-guard: CI is the only gate, so build, test suites, check, spotless, detekt, lint and coverage tasks never run locally. Allowed: compile tasks, one module's tests filtered with --tests (tyba-gradle :sharedLogic:jvmTest --tests '*FooTest'), sh scripts/check/compile.sh and sh scripts/check/detekt.sh. Push to the draft pull request and read the result with sh scripts/dev/ci.sh <n> (docs/testing.md)." >&2
    exit 2
fi
