#!/bin/sh
# why: what a person types here becomes a Gradle command on a runner, and a flaky test counted as green ends a hunt too early (#1548)
# Usage: sh scripts/dev/tests/probe-test.sh
. "$(dirname "$0")/lib.sh"
export PROBE_INTERVAL=0 XDG_CACHE_HOME="$tmp/cache"
unset GITHUB_STEP_SUMMARY TASKS TESTS TIMES SCENES

# project: a repository with the scripts under test, two modules and a gradlew that notes its arguments and runs ./fake with the run's number
project() {
    new_repo
    mkdir -p scripts/ci scripts/dev a/build sharedUI/src/jvmTest/kotlin/screenshots
    cp "$scripts/ci/probe.sh" "$scripts/ci/record-scenes.sh" scripts/ci/
    cp "$scripts/dev/probe.sh" scripts/dev/
    echo 'include(":a", ":sharedUI")' > settings.gradle.kts
    grep '^val screenshotParts' "$scripts/../sharedUI/build.gradle.kts" > sharedUI/build.gradle.kts
    cp "$scripts/../sharedUI/src/jvmTest/kotlin/screenshots/ScreenshotTest.kt" sharedUI/src/jvmTest/kotlin/screenshots/
    printf '%s\n' '#!/bin/sh' 'echo "$*" >> gradle-calls' 'n=$(wc -l < gradle-calls)' '. ./fake' > gradlew
    chmod +x gradlew
    echo 'result a.FooTest opens' > fake
    # result <class> <test> [<failure>]: writes the test's XML, as Gradle does
    cat > result.sh <<'EOF'
result() {
    mkdir -p a/build/test-results/jvmTest a/build/reports
    { echo "<testsuite><testcase name=\"$2\" classname=\"$1\" time=\"1\">"
      [ -z "${3:-}" ] || echo "<failure message=\"$3\">at x</failure>"
      echo '</testcase></testsuite>'; } > "a/build/test-results/jvmTest/TEST-$1.xml"
}
EOF
    sed -i '2i . ./result.sh' gradlew
}
# job <command> <tasks> [<filters> [<times>]]: scripts/ci/probe.sh as the job runs it; sets $out and $code
job() { out=$(TASKS=$2 TESTS=${3:-} TIMES=${4:-1} sh scripts/ci/probe.sh "$1" 2>&1) && code=0 || code=$?; }
refused() { job check "$@"; expect "refused: $*" [ "$code" = 2 ]; }
taken() { want=$1; shift; job check "$@"; expect "taken: $*" [ "$code $out" = "0 fallback=$want" ]; }

# What is allowed, and which job's caches it starts from
project
taken tests ':a:jvmTest'
taken tests ':a:testAndroidHostTest :a:jvmTest' '*FooTest a.b.Bar_1Test.opens' 50
taken static 'detektChecks'
taken static ':a:detektChecks :a:jvmTest'
taken lint 'lint detektChecks'
refused ''
refused ' '
refused ':a:publish'
refused ':a:'
refused '::jvmTest'
refused ':b:jvmTest'
refused ':*:jvmTest'
refused ':a:b:jvmTest'
refused 'jvmTest'
refused '--init-script=x'
refused '-Dx=y'
refused ':a:jvmTest;id'
refused ':a:jvmTest $(id)'
refused "$(printf ':a:jvmTest\n--offline')"
refused ':a:jvmTest' '*Foo;id'
refused ':a:jvmTest' '$(id)'
refused ':a:jvmTest' '--info'
refused ':a:jvmTest' "$(printf '*Foo\n--info')"
refused ':a:detektChecks' '*FooTest'
refused ':a:detektChecks' '' 2
for times in 0 05 51 100 -1 1x '1 2' '$(id)'; do refused ':a:jvmTest' '' "$times"; done
job run ':a:publish'
expect "run checks too" [ "$code" = 2 ]
expect "and starts no Gradle" ! [ -e gradle-calls ]

# A flaky test: every run counts, with its number and its message
project
echo 'if [ $n = 2 ] || [ $n = 4 ]; then result a.FooTest opens "expected 1 &lt; 2"; exit 1; fi; result a.FooTest opens' > fake
job run ':a:jvmTest :a:testAndroidHostTest' '*FooTest *Bar' 5
expect "a failed run exits 1" [ "$code" = 1 ]
expect "it runs all the same" [ "$(wc -l < gradle-calls)" = 5 ]
expect "each task gets its filters and never the cache's result" [ "$(sort -u gradle-calls)" = \
    '--console=plain --continue :a:jvmTest --rerun --tests *FooTest --tests *Bar :a:testAndroidHostTest --rerun --tests *FooTest --tests *Bar' ]
GITHUB_STEP_SUMMARY="$tmp/summary"
export GITHUB_STEP_SUMMARY
job answer ':a:jvmTest' '*FooTest' 5
unset GITHUB_STEP_SUMMARY
expect "the answer counts the failed runs" has "$out" '**2 of 5 runs failed**'
expect "it names the test and the runs" has "$out" '2 of 5 (run 2, 4): `:a:jvmTest a.FooTest.opens`'
expect "and the message" has "$out" 'expected 1 < 2'
expect "the summary has it" grep -q 'a.FooTest.opens' "$tmp/summary"
expect "and the file" grep -q 'a.FooTest.opens' build/probe/answer.md

project
job run ':a:jvmTest' '' 3
expect "green runs exit 0" [ "$code" = 0 ]
job answer ':a:jvmTest' '' 3
expect "the answer says all passed" has "$out" '**all 3 runs passed**'
expect "it counts the tests" has "$out" 'Tests in a run: 1.'

# Nothing ran: no pass, and no second try
project
echo 'echo "> Configure project :a"; echo "e: file:///x/Foo.kt:1:2 Unresolved reference"; exit 1' > fake
job run ':a:jvmTest' '' 5
expect "a compile error ends the runs" [ "$code $(wc -l < gradle-calls)" = '1 1' ]
job answer ':a:jvmTest' '' 5
expect "the answer shows it" has "$out" 'Unresolved reference'
expect "without Gradle's usual lines" ! has "$out" 'Configure project'
expect "and says what was left" has "$out" 'the other 4 were not started'
project
: > fake
job run ':a:jvmTest'
expect "a green build without a test fails" [ "$code" = 1 ]
job answer ':a:jvmTest'
expect "and says so" has "$out" 'no test ran'

# The time limit stops a run
project
job run ':a:jvmTest' '' 2
rm build/probe/2/exit build/probe/2/seconds
job answer ':a:jvmTest' '' 9
expect "a stopped run is no pass" has "$out" '**1 runs passed, and the time limit stopped run 2 of 9**'

# Another task has no tests to count
project
echo 'echo "$PWD/a/src/Foo.kt:3:4: Too bad [Rule]"; exit 1' > fake
job run ':a:detektChecks'
expect "a red task exits 1" [ "$code" = 1 ]
job answer ':a:detektChecks'
expect "the answer shows the finding" has "$out" '    a/src/Foo.kt:3:4: Too bad [Rule]'

# Goldens: each named scene goes to its own part
# record <scenes>
record() { rm -f gradle-calls; out=$(SCENES=$1 sh scripts/ci/record-scenes.sh 2>&1) && code=0 || code=$?; }
project
: > fake
record ''
expect "no name records all" [ "$(cat gradle-calls)" = ':sharedUI:recordScreenshots --continue' ]
record 'playlist feedManageViews  seriesAlbum feed library'
expect "names go to their parts" [ "$(cat gradle-calls)" = '--continue :sharedUI:recordScreenshotsFeed --tests *ScreenshotTest.feedManageViews --tests *ScreenshotTest.feed :sharedUI:recordScreenshotsLibrary --tests *ScreenshotTest.seriesAlbum --tests *ScreenshotTest.library :sharedUI:recordScreenshotsRest --tests *ScreenshotTest.playlist' ]
for scene in 'playlist nosuch' 'feed*' '--info' '-n' 'feed;id' '.*' '$(id)'; do
    record "$scene"
    expect "no scene: $scene" [ "$code $([ ! -e gradle-calls ] || echo ran)" = '2 ' ]
done
echo > sharedUI/build.gradle.kts
record feed
expect "a build file it cannot read fails" [ "$code" = 1 ]

# From the dev machine
# probe <arguments...>
probe() { out=$(sh scripts/dev/probe.sh "$@" 2>&1) && code=0 || code=$?; }
project
gh_rule 0 'workflow run probe.yml *' 'echo https://github.com/o/r/actions/runs/7'
gh_rule 0 'run view 7 --json *' 'if [ -e "$FAKE_GH/polled" ]; then echo "completed failure"; else touch "$FAKE_GH/polled"; echo "in_progress "; fi'
gh_rule 0 'run download 7 *' 'echo "**1 of 25 runs failed**" > "$7/answer.md"'
probe --times 25 --tests '*FooTest' --tests '*Bar' :a:jvmTest :a:testAndroidHostTest
expect "it dispatches the branch with the inputs" gh_called 'workflow run probe.yml --ref dev -f tasks=:a:jvmTest :a:testAndroidHostTest -f tests=\*FooTest \*Bar -f times=25'
expect "it waits for the end" [ "$(grep -c '^run view 7' "$FAKE_GH/calls")" = 2 ]
expect "it prints the answer" has "$out" '**1 of 25 runs failed**'
expect "a red run exits 1" [ "$code" = 1 ]
expect "it says how to come back" has "$out" '--run 7'
git commit -q --allow-empty -m "chore: later"
probe :a:jvmTest
expect "it says when HEAD is not pushed" has "$out" 'not your HEAD'

project
gh_rule 0 'run view 8 --json *' 'echo "completed success"'
gh_rule 0 'run download 8 *' 'echo "**passed**" > "$7/answer.md"'
gh_rule 0 'run view 9 --json *' 'echo "completed failure"'
gh_rule 1 'run download 9 *' 'echo no artifact >&2'
gh_rule 0 'run view 9 --log-failed' 'echo setup broke'
probe --run 8
expect "an earlier run's answer" [ "$code" = 0 ]
expect "is printed" has "$out" '**passed**'
probe --run 9
expect "a run without an answer exits 1" [ "$code" = 1 ]
expect "and shows its log" has "$out" 'setup broke'
probe :a:publish
expect "a wrong task exits 2" [ "$code" = 2 ]
probe --ref nosuch :a:jvmTest
expect "a branch that is not pushed is refused" has "$out" 'not on origin'
probe
expect "no task exits 2" [ "$code" = 2 ]
probe --run 'x;id'
expect "a run id is a number" [ "$code" = 2 ]
expect "none of these starts a run" ! gh_called 'workflow run *'
finish_tests
