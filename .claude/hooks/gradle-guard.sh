#!/bin/sh
# PreToolUse hook on Bash for every Claude Code session: sh .claude/hooks/gradle-guard.sh
# CI is the only gate (AGENTS.md, ADR 0015): a local Gradle run of tests, check or a static analysis task spends the machine's memory
# on work CI repeats. Reads the tool call as JSON on stdin and denies it (exit 2, reason on stderr) when a gradlew or tyba-gradle
# command names one of those tasks. Compile, assemble, run, screenshot and other tasks pass.
set -eu
command=$(jq -r '.tool_input.command // ""')
printf '%s' "$command" | grep -Eq '(gradlew|tyba-gradle)' || exit 0
# why: a task is a whole word, maybe with a :module: prefix, so compileTestKotlinJvm and :testing:compileKotlinJvm pass
blocked='(^|[[:space:]]|:)(build|check|test|allTests|jvmTest|desktopTest|testDebugUnitTest|testReleaseUnitTest|test[A-Za-z]*HostTest|spotlessCheck|detekt[A-Za-z]*|lint[A-Za-z]*|kover[A-Za-z]*Report|coverageRatchet|pitest)([[:space:]]|$|;|&|\|)'
if printf '%s' "$command" | grep -Eq "$blocked"; then
    echo "gradle-guard: CI is the only gate, so build, tests, check, spotless, detekt, lint and coverage tasks never run locally. Push to the draft pull request and read the result with sh scripts/dev/ci.sh <n> (docs/testing.md). Compile tasks through tyba-gradle are allowed." >&2
    exit 2
fi
