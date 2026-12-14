#!/bin/sh
# why: the Bash hook keeps every Claude Code session from running the gate locally (#983), and must never block a compile or a run
# Usage: sh scripts/dev/tests/gradle-guard-test.sh
. "$(dirname "$0")/lib.sh"
hook=$(cd "$scripts/.." && pwd)/.claude/hooks/gradle-guard.sh

run() { jq -n --arg c "$1" '{tool_name: "Bash", tool_input: {command: $c}}' | sh "$hook" 2>/dev/null; }

for c in './gradlew check' './gradlew --continue check coverageRatchet' './gradlew test --tests Foo' 'tyba-gradle :sharedLogic:jvmTest' \
    'tyba-gradle :sharedLogic:jvmTest --tests Foo coverageRatchet' 'tyba-gradle :sharedLogic:jvmTest --tests Foo :sharedLogic:detektMainJvm' 'tyba-gradle jvmTest --tests Foo' \
    'tyba-gradle :sharedLogic:jvmTest :sharedUI:jvmTest --tests Foo' 'tyba-gradle :sharedLogic:jvmTest --tests Foo :sharedUI:jvmTest' \
    'tyba-gradle :sharedLogic:jvmTest --tests Foo :androidApp:testDebugUnitTest' 'tyba-gradle :sharedLogic:jvmTest --tests Foo testDebugUnitTest' \
    'tyba-gradle :sharedLogic:jvmTest --tests Foo; tyba-gradle :sharedUI:jvmTest' 'tyba-gradle :sharedLogic:jvmTest --tests Foo && ./gradlew check' \
    "$(printf 'tyba-gradle :sharedLogic:jvmTest --tests Foo\ntyba-gradle :sharedUI:jvmTest')" \
    "$(printf 'tyba-gradle :sharedLogic:jvmTest --tests Foo\n./gradlew check coverageRatchet')" \
    'tyba-gradle :sharedLogic:jvmTest --tests "$(./gradlew check)"' 'tyba-gradle :sharedLogic:jvmTest --tests `./gradlew check`' \
    'cd <(./gradlew check) && tyba-gradle :sharedLogic:jvmTest --tests Foo' 'tyba-gradle :sharedLogic:jvmTest --tests <(./gradlew${IFS}check)' \
    'tyba-gradle :sharedLogic:jvmTest --tests "a\" --tests ";./gradlew check coverageRatchet;echo \" --tests "x"' \
    'tyba-gradle -Px=" :sharedLogic:jvmTest --tests "a;./gradlew check;echo" -Py="' "tyba-gradle --x=' :sharedLogic:jvmTest --tests 'a;./gradlew check;echo' -Py='" \
    'cd " && tyba-gradle :sharedLogic:jvmTest --tests "a;./gradlew check;echo"' 'tyba-gradle -Px=" :sharedLogic:jvmTest --tests "a :sharedUI:jvmTest -Py=" -Pz="' \
    "tyba-gradle :sharedLogic:jvmTest --tests '*'" 'tyba-gradle :sharedLogic:jvmTest --tests "$X"' \
    './gradlew spotlessCheck' './gradlew detektChecks' 'tyba-gradle :sharedLogic:detektMainJvm' './gradlew :androidApp:lint' \
    './gradlew koverXmlReport' './gradlew test' './gradlew build' './gradlew :sharedLogic:build' 'cd x && ./gradlew :androidApp:testDebugUnitTest' 'tyba-gradle :sharedUI:compileAndroidHostTest :sharedUI:testAndroidHostTest'; do
    expect "blocks: $c" ! run "$c"
done
for c in 'tyba-gradle :sharedLogic:compileKotlinJvm :sharedLogic:compileTestKotlinJvm' 'tyba-gradle :testing:compileKotlinJvm' \
    './gradlew :desktopApp:run' 'tyba-gradle :buildEnvironment' './gradlew :desktopApp:proguardReleaseJars' './gradlew :sharedUI:recordScreenshots' 'git commit -m "test: check lint"' 'ls build' \
    'tyba-gradle :sharedUI:compileAndroidMain :sharedUI:compileAndroidHostTest' 'tyba-gradle :sharedLogic:jvmTest --tests Foo' \
    "tyba-gradle :sharedUI:jvmTest --tests '*ChannelScreenTest'" 'tyba-gradle :androidApp:testDebugUnitTest --tests=Bar' \
    "cd /x && tyba-gradle --console=plain :sharedLogic:jvmTest --tests '*A' --tests '*B'"; do
    expect "allows: $c" run "$c"
done

finish_tests
