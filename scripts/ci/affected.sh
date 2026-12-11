#!/bin/sh
# why: a pull request runs Gradle only for the modules it touches and the modules that depend on them, and not at all when it touches
# nothing Gradle reads (#451, ADR 0123). A file it does not know counts as global, so a new kind of file runs everything until it is listed.
# Usage: sh scripts/ci/affected.sh <git range>   (or the changed paths, one per line, on stdin with "-"; --all for every module, as on
# a push to dev or master)
# Prints four lines for $GITHUB_OUTPUT: spotless=, static=, check= and lint=, the Gradle tasks of the static, tests and lint jobs
# (#546); all are empty when Gradle need not run. The tests job runs check without detekt and Android lint, which the other two
# run. Two files are read by one root task only (#545): the coverage floors by coverageRatchet, the detekt config by the detekt
# tasks, so each adds that task alone.
set -euf
cd "$(dirname "$0")/../.."
[ $# -eq 1 ] || { echo "usage: $0 <git range> | - | --all" >&2; exit 2; }

# The modules, from settings.gradle.kts: include(":a", ":b") -> "a b"
modules=$(sed -n 's/^include(\(.*\))/\1/p' settings.gradle.kts | tr -d '": ' | tr ',' ' ')

# What a path touches: "none", "all" or the module directories it belongs to.
touches() {
    case $1 in
        # why: :sharedUI:aboutFiles bundles these into Settings > About
        CHANGELOG.md | LICENSE | scripts/release/changelog.sh) echo sharedUI ;;
        # why: desktopApp's tests seed the fixture extensions from here (ComicFixtureTest)
        harness/fixtures/*) echo harness desktopApp ;;
        # why: the CI job's own scripts decide what runs, so a change to them runs everything
        scripts/ci/*) echo all ;;
        # why: only coverageRatchet reads the floors, and only detekt reads its config (#545)
        config/coverage/floors.properties) echo ratchet ;;
        config/detekt/*) echo detekt ;;
        scripts/* | docs/* | packaging/* | .agents/* | .claude/* | .github/workflows/nightly.yml | .github/workflows/release.yml | .github/workflows/pr-agent.yml) echo none ;;
        # why: GitHub's own files: the issue templates and any Markdown under .github (pull request template, an action's README); no
        # workflow reads them (#545)
        .github/ISSUE_TEMPLATE/* | .github/*.md) echo none ;;
        .gitignore | .gitattributes | .gitleaks.toml | .pr_agent.toml | .antigravityignore) echo none ;;
        */*)
            dir=${1%%/*}
            for m in $modules; do [ "$m" = "$dir" ] && { echo "$m"; return; }; done
            echo all
            ;;
        *.md) echo none ;;
        *) echo all ;;
    esac
}

# The modules a module's build file depends on: projects.fooBar accessors and ":foo" paths (baselineprofile's targetProjectPath).
deps() {
    for m in $modules; do
        accessor=$(echo "$m" | awk -F- '{ s = $1; for (i = 2; i <= NF; i++) s = s toupper(substr($i, 1, 1)) substr($i, 2); print s }')
        grep -qE "projects\.$accessor\b|\":$m\"" "$1/build.gradle.kts" && [ "$m" != "$1" ] && echo "$m"
    done
    return 0
}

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

case " $hit " in
    *" all "*)
        echo "spotless=spotlessCheck"
        echo "static=detektChecks"
        echo "check=check coverageRatchet"
        echo "lint=lint"
        exit 0
        ;;
esac
case " $hit " in *" ratchet "*) ratchet=1 ;; *) ratchet=0 ;; esac
case " $hit " in *" detekt "*) detekt=1 ;; *) detekt=0 ;; esac
touched=$(echo "$hit" | tr ' ' '\n' | grep -vx -e none -e ratchet -e detekt -e '' | sort -u | tr '\n' ' ' || true)
if [ -z "$touched" ]; then
    echo "spotless="
    if [ $detekt = 1 ]; then echo "static=detektChecks"; else echo "static="; fi
    if [ $ratchet = 1 ]; then echo "check=coverageRatchet"; else echo "check="; fi
    echo "lint="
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

# why: ArchitectureTest (Konsist, in :testing) reads every module's sources, so :testing always runs; it joins after the closure, since
# sharedLogic's tests depend on :testing and would otherwise pull in every module
affected="$affected testing "

# In settings.gradle.kts order, so the output is stable
spotless='' static='' check='' lint=''
for m in $modules; do
    case $affected in *" $m "*) ;; *) continue ;; esac
    spotless="$spotless :$m:spotlessCheck"
    static="$static :$m:detektChecks"
    check="$check :$m:check"
    # why: only the Android library and app conventions add Android lint, so only those modules have a lint task
    grep -qE 'id\("tyba\.(kmp\.library|android\.application)"\)' "$m/build.gradle.kts" && lint="$lint :$m:lint"
done
echo "spotless=${spotless# }"
if [ $detekt = 1 ]; then echo "static=detektChecks"; else echo "static=${static# }"; fi
# why: Kover's merged report credits a module's classes with every module's tests, so coverageRatchet always reads them all; the
# modules a change leaves alone take their test results from the build cache
echo "check=${check# } coverageRatchet"
echo "lint=${lint# }"
