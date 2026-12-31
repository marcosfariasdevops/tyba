#!/bin/sh
# why: a pull request runs Gradle only for the modules it touches and the modules that depend on them, and not at all when it touches
# nothing Gradle reads (#451, ADR 0016). A file it does not know counts as global, so a new kind of file runs everything until it is listed.
# Usage: sh scripts/ci/affected.sh [--all-if-affected] <git range> | - | --all
#   --all: every module (push to master, or push to dev with no reachable base)
#   --all-if-affected <git range | ->: emit empty outputs when every changed path maps to none, otherwise expand to --all (push to dev, #1265)
# Prints eight lines for $GITHUB_OUTPUT: spotless=, static=, check= and lint=, the Gradle tasks of the static, tests and lint jobs
# (#546), compile=, the compile tasks of the light gate on a pull request into a milestone branch (#964, ADR 0024), and android= and
# goldens=, the tasks of check the tests job leaves to the android-tests and goldens jobs (#1505), and ios=, the arguments of the ios job (#1689); all are empty
# when Gradle need not run. build-logic's own tasks (spotlessCheck, detektChecks, test: #756) join them whenever
# a path it reads is in the change. The tests job runs check without detekt and Android lint, which the other two
# run. Two files are read by one root task only (#545): the coverage floors by coverageRatchet, the detekt config by the detekt
# tasks (detektIosChecks in the ios job), so each adds those tasks alone.
set -euf
cd "$(dirname "$0")/../.."
all_if_affected=0
if [ "${1:-}" = --all-if-affected ]; then
    all_if_affected=1
    shift
fi
[ $# -eq 1 ] || { echo "usage: $0 [--all-if-affected] <git range> | - | --all" >&2; exit 2; }

# The modules' directories, from settings.gradle.kts: include(":a", ":b:c") -> "a b/c"
modules=$(sed -n 's/^include(\(.*\))/\1/p' settings.gradle.kts | tr -d '" ' | sed 's/^://; s/,:/ /g; s|:|/|g')

# The directory of the module with that name. why: the benchmark runs this script on commits from before the modules moved into app/ and
# core/ (#2396, scripts/ci/fixed-commit.sh)
named() {
    for m in $modules; do [ "${m##*/}" = "$1" ] && { echo "$m"; return; }; done
    echo "affected.sh: settings.gradle.kts has no module $1" >&2
    exit 1
}
sharedui=$(named sharedUI)
sharedlogic=$(named sharedLogic)
desktop=$(named desktopApp)
# why: the build file, not the folder, which stays behind with an ignored build/ in a checkout that built iOS before the move
if [ -f iosApp/build.gradle.kts ]; then iosapp=iosApp; else iosapp=app/iosApp; fi

# The Gradle path of a module's directory: a/b -> :a:b
gradle() { echo ":$1" | tr / :; }

# What a path touches: "none", "all" or the module directories it belongs to.
touches() {
    case $1 in
        # why: :app:sharedUI:aboutFiles bundles these into Settings > About
        CHANGELOG.md | LICENSE | scripts/release/changelog.sh) echo "$sharedui" ;;
        # why: desktopApp's tests seed the fixture extensions from here (ComicFixtureTest)
        harness/fixtures/*) echo "harness $desktop" ;;
        # why: a directory's AGENTS.md holds agent rules for work there; no Gradle task reads it (#983)
        */AGENTS.md) echo none ;;
        # why: only a build with -Pios includes it, so the other jobs read only its Kotlin, in :architecture's Konsist rules, and the ios
        # job checks it (#1689)
        "$iosapp"/*) echo architecture ios ;;
        # why: the home page is an Astro project that .github/workflows/site.yml builds and tests (#1715)
        site/* | .github/workflows/site.yml) echo none ;;
        # why: the CI job's own scripts decide what runs, so a change to them runs everything
        scripts/ci/*) echo all ;;
        # why: build-logic is its own build, so the module tasks never reach it. Its tests also read the root build script (the copy of
        # the floors parser) and the floors file (#758), so a change to either runs them too
        # why: build-logic's Gradle version, version catalog and ktlint rules come from gradle/ and .editorconfig
        # why: VerifyJarsTest runs the verifier, and desktopApp packages with it (#1620)
        build-logic/* | build.gradle.kts | gradle/* | .editorconfig | scripts/package/VerifyJars.java) echo all buildlogic ;;
        # why: only coverageRatchet reads the floors, and only detekt (build-logic's too, #756) reads its config (#545)
        config/coverage/floors.properties) echo ratchet ;;
        config/detekt/*) echo detekt ;;
        scripts/* | docs/* | design/* | packaging/* | .agents/* | .claude/* | .codex/* | .github/workflows/nightly.yml | .github/workflows/nightly-report.yml | .github/workflows/ios.yml | .github/workflows/release.yml | .github/workflows/tag-release.yml | .github/workflows/pr-agent.yml | .github/workflows/review.yml | .github/workflows/record-screenshots.yml | .github/workflows/device-libraries.yml | .github/workflows/benchmark.yml) echo none ;;
        # why: GitHub's own files: the issue templates and any Markdown under .github (pull request template, an action's README); no
        # workflow reads them (#545)
        .github/ISSUE_TEMPLATE/* | .github/*.md) echo none ;;
        .gitignore | .gitattributes | .gitleaks.toml | .pr_agent.toml | .antigravityignore) echo none ;;
        */*)
            for m in $modules; do case $1 in "$m"/*) echo "$m"; return ;; esac; done
            echo all
            ;;
        *.md) echo none ;;
        *) echo all ;;
    esac
}

# The modules a module's build file depends on: projects.a.fooBar accessors and ":a:foo" paths (baselineprofile's targetProjectPath).
deps() {
    for m in $modules; do
        accessor=$(echo "$m" | awk -F- '{ s = $1; for (i = 2; i <= NF; i++) s = s toupper(substr($i, 1, 1)) substr($i, 2); gsub("/", "\\.", s); print s }')
        grep -qE "projects\.$accessor\b|\"$(gradle "$m")\"" "$1/build.gradle.kts" && [ "$m" != "$1" ] && echo "$m"
    done
    return 0
}

# compile_tasks <module>: its main and test Kotlin compilations for the JVM and Android, named after its convention plugin (#964)
compile_tasks() {
    f=$1/build.gradle.kts
    p=$(gradle "$1")
    # why: tyba.ui.library applies tyba.kmp.library (build-logic), so a UI module compiles the same tasks
    if grep -qE 'id\("tyba\.(kmp|ui)\.library"\)' "$f"; then
        # why: only a module that calls enableAndroidHostTest(...) (build-logic) compiles commonTest for Android
        if grep -q 'enableAndroidHostTest(' "$f"; then
            echo "$p:compileKotlinJvm $p:compileTestKotlinJvm $p:compileAndroidMain $p:compileAndroidHostTest"
        else
            echo "$p:compileKotlinJvm $p:compileTestKotlinJvm $p:compileAndroidMain"
        fi
    elif grep -qE 'id\("tyba\.kmp"\)' "$f"; then
        echo "$p:compileKotlinJvm $p:compileTestKotlinJvm"
    elif grep -qE 'id\("tyba\.jvm"\)' "$f"; then
        echo "$p:compileKotlin $p:compileTestKotlin"
    elif grep -qE 'id\("tyba\.android\.application"\)' "$f"; then
        echo "$p:compileDebugKotlin $p:compileDebugUnitTestKotlin"
    elif grep -qE 'id\("tyba\.android\.test"\)' "$f"; then
        # why: the baselineprofile module has no unit tests, and its sources build only for the app's release variants
        echo "$p:compileNonMinifiedReleaseKotlin"
    else
        # why: a module of an unknown kind would compile nothing in the light gate, silently
        echo "affected.sh: no compile tasks known for $1's convention plugin" >&2
        exit 1
    fi
}

# android_tasks <module>: the Android unit tests its check task runs (#1505)
android_tasks() {
    if grep -q 'enableAndroidHostTest(' "$1/build.gradle.kts"; then
        echo " $(gradle "$1"):testAndroidHostTest"
    elif grep -qE 'id\("tyba\.android\.application"\)' "$1/build.gradle.kts"; then
        echo " $(gradle "$1"):test"
    fi
}

# golden_tasks <module>: the golden verification its check task runs (#1505)
golden_tasks() {
    if grep -q '"verifyScreenshots"' "$1/build.gradle.kts"; then echo " $(gradle "$1"):verifyScreenshots"; fi
}

# why: the light gate runs no check, so the static job holds the extension contract to its ABI dumps (#2397, ADR 0004), and the ios job
# the klib dump, which only a -Pios build makes. The grep is for the benchmark's older commits (below)
abi=
if grep -q 'abiValidation(' extension-api/build.gradle.kts 2>/dev/null; then abi=:extension-api:checkKotlinAbi; fi

# why: what the ios job runs, on Linux: iosApp is built from every shared module, so its compilation compiles them all for iOS; linking
# needs macOS (.github/workflows/ios.yml). The other modules' formatting is in spotless= already (#1689). The tests that ios.yml runs compile
# here too, for the device's target, whose main code is compiled already (#1934); in the benchmark's older commits they only build on the JVM
ios_tests=
if [ -d "$sharedlogic/src/iosTest" ]; then ios_tests=":extension-api:compileTestKotlinIosArm64 $(gradle "$sharedlogic"):compileTestKotlinIosArm64"; fi
ios_work="-Pios $(gradle "$iosapp"):spotlessCheck detektIosChecks $(gradle "$iosapp"):compileKotlinIosArm64${ios_tests:+ $ios_tests}${abi:+ $abi}"
ios_detekt="-Pios detektIosChecks"
# why: the benchmark runs this script on commits from before iosApp, where Gradle knows none of these tasks (scripts/ci/fixed-commit.sh)
[ -f "$iosapp/build.gradle.kts" ] || { ios_work=; ios_detekt=; }

# why: --no-renames lists both sides of a move, so the module a file leaves is checked too
case $1 in
    -) changed=$(cat) ;;
    # why: a root build file counts as global, so --all takes the same path as a change to one
    --all) changed=build.gradle.kts ;;
    *) changed=$(git diff --no-renames --name-only "$1") ;;
esac

hit=
while IFS= read -r path; do
    [ -n "$path" ] && hit="$hit $(touches "$path")"
done <<END
$changed
END

# why: a push to dev skips Gradle when every changed path maps to none, and runs every module (like --all) when any path affects Gradle (#1265)
if [ "$all_if_affected" = 1 ]; then
    non_none=$(echo "$hit" | tr ' ' '\n' | grep -vx -e none -e '' || true)
    [ -z "$non_none" ] || hit=" all buildlogic "
fi

# why: if a global path and the detekt config both changed, its all-modules path also needs build-logic's detekt
case " $hit " in *" buildlogic "* | *" detekt "*) buildlogic=1 ;; *) buildlogic=0 ;; esac
case " $hit " in
    *" all "*)
        if [ $buildlogic = 1 ]; then
            echo "spotless=spotlessCheck :build-logic:convention:spotlessCheck"
            echo "static=detektChecks :build-logic:convention:detektChecks${abi:+ $abi}"
            echo "check=check coverageRatchet :build-logic:convention:test"
        else
            echo "spotless=spotlessCheck"
            echo "static=detektChecks${abi:+ $abi}"
            echo "check=check coverageRatchet"
        fi
        echo "lint=lint"
        compile='' android='' goldens=''
        for m in $modules; do
            compile="$compile $(compile_tasks "$m")"
            android="$android$(android_tasks "$m")"
            goldens="$goldens$(golden_tasks "$m")"
        done
        [ $buildlogic = 0 ] || compile="$compile :build-logic:convention:compileTestKotlin"
        echo "compile=${compile# }"
        echo "android=${android# }"
        echo "goldens=${goldens# }"
        echo "ios=$ios_work"
        exit 0
        ;;
esac
case " $hit " in *" ratchet "*) ratchet=1 ;; *) ratchet=0 ;; esac
case " $hit " in *" detekt "*) detekt=1 ;; *) detekt=0 ;; esac
case " $hit " in *" ios "*) ios=$ios_work ;; *" detekt "*) ios=$ios_detekt ;; *) ios= ;; esac
touched=$(echo "$hit" | tr ' ' '\n' | grep -vx -e none -e ratchet -e detekt -e buildlogic -e ios -e '' | sort -u | tr '\n' ' ' || true)
if [ -z "$touched" ]; then
    echo "spotless="
    if [ $detekt = 1 ]; then echo "static=detektChecks :build-logic:convention:detektChecks"; else echo "static="; fi
    if [ $ratchet = 1 ]; then echo "check=coverageRatchet"; else echo "check="; fi
    echo "lint="
    echo "compile="
    echo "android="
    echo "goldens="
    echo "ios=$ios"
    exit 0
fi

# Close over the modules that depend on an affected one
affected=" $touched"
grew=1
while [ $grew = 1 ]; do
    grew=0
    for m in $modules; do
        case $affected in *" $m "*) continue ;; esac
        for d in $(deps "$m"); do
            case $affected in *" $d "*) affected="$affected$m "; grew=1; break ;; esac
        done
    done
done

# why: iosApp is no module of the list above, so the closure cannot name it; every module it is built from reaches it through sharedUI
case $affected in *" $sharedui "*) ios=$ios_work ;; esac

# why: ArchitectureTest (Konsist, in :architecture) reads every module's sources, so :architecture always runs; it joins after the
# closure, since no module's build file names it
affected="$affected architecture "

# In settings.gradle.kts order, so the output is stable
spotless='' static='' check='' lint='' compile='' android='' goldens=''
for m in $modules; do
    case $affected in *" $m "*) ;; *) continue ;; esac
    p=$(gradle "$m")
    spotless="$spotless $p:spotlessCheck"
    static="$static $p:detektChecks"
    check="$check $p:check"
    compile="$compile $(compile_tasks "$m")"
    android="$android$(android_tasks "$m")"
    goldens="$goldens$(golden_tasks "$m")"
    # why: only the Android library and app conventions add Android lint, so only those modules have a lint task
    grep -qE 'id\("tyba\.(kmp\.library|ui\.library|android\.application)"\)' "$m/build.gradle.kts" && lint="$lint $p:lint"
done
echo "spotless=${spotless# }"
case $affected in *" extension-api "*) ;; *) abi= ;; esac
[ $detekt = 0 ] || static="detektChecks :build-logic:convention:detektChecks"
static="${static# }${abi:+ $abi}"
echo "static=$static"
# why: Kover's merged report credits a module's classes with every module's tests, so coverageRatchet always reads them all; the
# modules a change leaves alone take their test results from the build cache
echo "check=${check# } coverageRatchet"
echo "lint=${lint# }"
echo "compile=${compile# }"
echo "android=${android# }"
echo "goldens=${goldens# }"
echo "ios=$ios"
