#!/bin/sh
# why: a pull request runs Gradle only for the modules it touches and the modules that depend on them, and not at all when it touches
# nothing Gradle reads (#451, ADR 0123). A file it does not know counts as global, so a new kind of file runs everything until it is listed.
# Usage: sh scripts/ci/affected.sh <git range>   (or the changed paths, one per line, on stdin with "-")
# Prints two lines for $GITHUB_OUTPUT: static=<Gradle tasks for the static step> and check=<Gradle tasks for the gradle step>;
# both are empty when Gradle need not run.
set -euf
cd "$(dirname "$0")/../.."
[ $# -eq 1 ] || { echo "usage: $0 <git range> | -" >&2; exit 2; }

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
        scripts/* | docs/* | packaging/* | .claude/* | .forgejo/workflows/nightly.yml | .forgejo/workflows/release.yml) echo none ;;
        .gitignore | .gitattributes | .gitleaks.toml) echo none ;;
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
if [ "$1" = - ]; then changed=$(cat); else changed=$(git diff --no-renames --name-only "$1"); fi

hit=
while IFS= read -r path; do
    [ -n "$path" ] && hit="$hit $(touches "$path")"
done <<END
$changed
END

case " $hit " in
    *" all "*)
        echo "static=spotlessCheck detektChecks"
        echo "check=check coverageRatchet"
        exit 0
        ;;
esac
touched=$(echo "$hit" | tr ' ' '\n' | grep -vx -e none -e '' | sort -u | tr '\n' ' ' || true)
if [ -z "$touched" ]; then
    echo "static="
    echo "check="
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
static='' check=''
for m in $modules; do
    case $affected in *" $m "*) ;; *) continue ;; esac
    static="$static :$m:spotlessCheck :$m:detektChecks"
    check="$check :$m:check"
done
echo "static=${static# }"
# why: Kover's merged report credits a module's classes with every module's tests, so coverageRatchet always reads them all; the
# modules a change leaves alone take their test results from the build cache
echo "check=${check# } coverageRatchet"
