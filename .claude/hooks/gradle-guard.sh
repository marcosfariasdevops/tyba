#!/bin/sh
# PreToolUse hook on Bash for every Claude Code session: sh .claude/hooks/gradle-guard.sh
# CI is the only gate (AGENTS.md, ADR 0015): a local Gradle run of a test suite, check or a static analysis task spends the
# machine's memory on work CI repeats; one test task filtered with --tests passes. Reads the tool call as JSON on stdin and
# denies it (exit 2, reason on stderr) when a gradlew or tyba-gradle command names one of those tasks.
set -eu
command=$(jq -r '.tool_input.command // ""')
printf '%s' "$command" | grep -Eq '(gradlew|tyba-gradle)' || exit 0
# why: a task is a whole word, maybe with a :module: prefix, so compileTestKotlinJvm and :testing:compileKotlinJvm pass
blocked='(^|[[:space:]]|:)(build|check|test|allTests|jvmTest|desktopTest|testDebugUnitTest|testReleaseUnitTest|test[A-Za-z]*HostTest|spotlessCheck|detekt[A-Za-z]*|lint[A-Za-z]*|kover[A-Za-z]*Report|coverageRatchet|pitest)([[:space:]]|$|;|&|\|)'
# why: one test task filtered with --tests takes seconds to a minute and answers what a push would wait minutes for (#1022). Gradle
# applies --tests only to the task right before it, so the whole command must be one gradlew or tyba-gradle call of one
# :module:test task, its --tests filters and options; a second task, a chained command or an unfiltered suite stays in CI
opt="(--[A-Za-z-]+(=[^[:space:];&|\"'\\]+)?|-P[^[:space:];&|\"'\\]+|-q)"
# why: a filter names a class or method, so it holds a letter; '*' alone would run the whole suite
filter="--tests([[:space:]]+|=)('[^']*[A-Za-z][^']*'|\"[^\"\$]*[A-Za-z][^\"\$]*\"|[^[:space:];&|'\"]*[A-Za-z][^[:space:];&|'\"]*)"
single="^[[:space:]]*(cd [^;&|'\"]+ && )?(\./gradlew|tyba-gradle)([[:space:]]+$opt)*[[:space:]]+(:[A-Za-z0-9-]+)+:(jvmTest|test|testDebugUnitTest|test[A-Za-z]*HostTest)([[:space:]]+$filter)+([[:space:]]+$opt)*[[:space:]]*$"
# why: grep matches line by line, a quoted value may hold a command or process substitution, and a backslash can end a quote the
# pattern reads as closed, so a newline, $(, a backtick, <(, >( or a backslash takes the usual check below
nl='
'
case $command in
    *"$nl"* | *'$('* | *'`'* | *'\'* | *'<('* | *'>('*) ;;
    *) printf '%s' "$command" | grep -Eq -- "$single" && exit 0 ;;
esac
if printf '%s' "$command" | grep -Eq "$blocked"; then
    echo "gradle-guard: CI is the only gate, so build, test suites, check, spotless, detekt, lint and coverage tasks never run locally. Allowed: compile tasks, one test task filtered with --tests as the whole command, with no pipe, redirect, chain or second line (tyba-gradle :core:sharedLogic:jvmTest --tests '*FooTest'), sh scripts/check/compile.sh [--detekt]. Push to the draft pull request and read the result with sh scripts/dev/ci.sh <n> (docs/testing.md)." >&2
    exit 2
fi
