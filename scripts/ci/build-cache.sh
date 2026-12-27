#!/bin/sh
# Keeps in the build cache a CI job saves only what a later run needs (#1544, .github/actions/gradle and gradle-save).
# Usage:
#   sh scripts/ci/build-cache.sh base                 notes the entries restored so far as the base branch's
#   sh scripts/ci/build-cache.sh start                call once everything is restored, before Gradle runs
#   sh scripts/ci/build-cache.sh trim [pull-request]  deletes what Gradle neither read nor wrote since start, but for build-logic's
#                                                     newest outputs, and with pull-request also the entries of base, which the next run restores from the base branch
# BUILD_CACHE (default ~/.gradle/caches/build-cache-1) is the cache, RUNNER_TEMP holds the notes.
set -eu
dir=${BUILD_CACHE:-$HOME/.gradle/caches/build-cache-1}
notes=${RUNNER_TEMP:-/tmp}
base=$notes/build-cache-base
marker=$notes/build-cache-start

# why: the directory also holds Gradle's lock and gc.properties, which are not entries
entries() {
    [ -d "$dir" ] || return 0
    find "$dir" -maxdepth 1 -type f -regextype posix-extended -regex '.*/[0-9a-f]{32,}' "$@"
}

# The newest entry of each task of build-logic (its one module is convention), on one line
# why: with a configuration cache hit Gradle does not run build-logic, so its outputs look unused, but the next change to a build script or
# the catalog misses that hit and needs them. An entry is a tar whose first file names its task; a properties file escapes the colons
build_logic() {
    entries -printf '%T@ %p\n' | sort -rn | while read -r _ file; do
        task=$(tar xzOf "$file" --occurrence=1 METADATA 2>/dev/null | sed -n 's/^identity=\(\\:convention\\:.*\)/\1/p') || task=
        [ -z "$task" ] || printf '%s %s\n' "$task" "$file"
    done | awk '!seen[$1]++ { printf "%s ", $2 }'
}

case ${1:-} in
    base) entries -printf '%f\n' | sort > "$base" ;;
    start)
        # why: Linux updates an access time (relatime) when the last one is over a day old, so the first read after this shows
        entries -exec touch -a -d '3 days ago' {} +
        touch "$marker"
        ;;
    trim)
        [ -f "$marker" ] || { echo "build-cache: no start, nothing trimmed"; exit 0; }
        # why: with no entry read or written, Gradle ran no cacheable task or the disk keeps no access times; either way the times say nothing
        if [ -n "$(entries -anewer "$marker" -print -quit)" ]; then
            # why: listed first, since build_logic reads the entries, which makes them look used
            entries ! -anewer "$marker" > "$notes/build-cache-unused"
            keep=$(build_logic)
            while read -r file; do
                case " $keep " in *" $file "*) ;; *) rm -f "$file" ;; esac
            done < "$notes/build-cache-unused"
            # why: the task's name comes from a file Gradle keeps for itself; a 0 here after a Gradle update means that it changed
            echo "build-cache: newest outputs of build-logic kept: $(printf '%s' "$keep" | wc -w)"
        else
            echo "build-cache: no entry was used, the unused ones stay"
        fi
        if [ "${2:-}" = pull-request ] && [ -f "$base" ]; then
            while read -r name; do rm -f "$dir/$name"; done < "$base"
        fi
        [ ! -d "$dir" ] || du -sh "$dir"
        ;;
    *) echo "usage: $0 base | start | trim [pull-request]" >&2; exit 2 ;;
esac
