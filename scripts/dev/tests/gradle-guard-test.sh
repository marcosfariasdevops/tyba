#!/bin/sh
# why: the Bash hook keeps every Claude Code session from running the gate locally (#983), and must never block a compile or a run
# Usage: sh scripts/dev/tests/gradle-guard-test.sh
. "$(dirname "$0")/lib.sh"
hook=$(cd "$scripts/.." && pwd)/.claude/hooks/gradle-guard.sh

run() { jq -n --arg c "$1" '{tool_name: "Bash", tool_input: {command: $c}}' | sh "$hook" 2>/dev/null; }

for c in './gradlew check' './gradlew --continue check coverageRatchet' './gradlew test --tests Foo' 'tyba-gradle :core:sharedLogic:jvmTest' \
    'tyba-gradle :core:sharedLogic:jvmTest --tests Foo coverageRatchet' 'tyba-gradle :core:sharedLogic:jvmTest --tests Foo :core:sharedLogic:detektMainJvm' 'tyba-gradle jvmTest --tests Foo' \
    'tyba-gradle :core:sharedLogic:jvmTest :app:sharedUI:jvmTest --tests Foo' 'tyba-gradle :core:sharedLogic:jvmTest --tests Foo :app:sharedUI:jvmTest' \
    'tyba-gradle :core:sharedLogic:jvmTest --tests Foo :app:androidApp:testDebugUnitTest' 'tyba-gradle :core:sharedLogic:jvmTest --tests Foo testDebugUnitTest' \
    'tyba-gradle :core:sharedLogic:jvmTest --tests Foo; tyba-gradle :app:sharedUI:jvmTest' 'tyba-gradle :core:sharedLogic:jvmTest --tests Foo && ./gradlew check' \
    "$(printf 'tyba-gradle :core:sharedLogic:jvmTest --tests Foo\ntyba-gradle :app:sharedUI:jvmTest')" \
    "$(printf 'tyba-gradle :core:sharedLogic:jvmTest --tests Foo\n./gradlew check coverageRatchet')" \
    'tyba-gradle :core:sharedLogic:jvmTest --tests "$(./gradlew check)"' 'tyba-gradle :core:sharedLogic:jvmTest --tests `./gradlew check`' \
    'cd <(./gradlew check) && tyba-gradle :core:sharedLogic:jvmTest --tests Foo' 'tyba-gradle :core:sharedLogic:jvmTest --tests <(./gradlew${IFS}check)' \
    'tyba-gradle :core:sharedLogic:jvmTest --tests "a\" --tests ";./gradlew check coverageRatchet;echo \" --tests "x"' \
    'tyba-gradle -Px=" :core:sharedLogic:jvmTest --tests "a;./gradlew check;echo" -Py="' "tyba-gradle --x=' :core:sharedLogic:jvmTest --tests 'a;./gradlew check;echo' -Py='" \
    'cd " && tyba-gradle :core:sharedLogic:jvmTest --tests "a;./gradlew check;echo"' 'tyba-gradle -Px=" :core:sharedLogic:jvmTest --tests "a :app:sharedUI:jvmTest -Py=" -Pz="' \
    "tyba-gradle :core:sharedLogic:jvmTest --tests '*'" 'tyba-gradle :core:sharedLogic:jvmTest --tests "$X"' \
    './gradlew spotlessCheck' './gradlew detektChecks' 'tyba-gradle :core:sharedLogic:detektMainJvm' './gradlew :app:androidApp:lint' \
    './gradlew koverXmlReport' './gradlew test' './gradlew build' './gradlew :core:sharedLogic:build' 'cd x && ./gradlew :app:androidApp:testDebugUnitTest' 'tyba-gradle :app:sharedUI:compileAndroidHostTest :app:sharedUI:testAndroidHostTest'; do
    expect "blocks: $c" ! run "$c"
done
for c in 'tyba-gradle :core:sharedLogic:compileKotlinJvm :core:sharedLogic:compileTestKotlinJvm' 'tyba-gradle :testing:compileKotlinJvm' \
    './gradlew :app:desktopApp:run' 'tyba-gradle :buildEnvironment' './gradlew :app:desktopApp:proguardReleaseJars' './gradlew :app:sharedUI:recordScreenshots' 'git commit -m "test: check lint"' 'ls build' \
    'tyba-gradle :app:sharedUI:compileAndroidMain :app:sharedUI:compileAndroidHostTest' 'tyba-gradle :core:sharedLogic:jvmTest --tests Foo' \
    "tyba-gradle :app:sharedUI:jvmTest --tests '*ChannelScreenTest'" 'tyba-gradle :app:androidApp:testDebugUnitTest --tests=Bar' \
    "cd /x && tyba-gradle --console=plain :core:sharedLogic:jvmTest --tests '*A' --tests '*B'"; do
    expect "allows: $c" run "$c"
done

finish_tests
