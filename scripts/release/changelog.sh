#!/bin/sh
# Prints the changelog Settings > About shows: a section for every version `scripts/release/tag.sh` tagged with notes, then CHANGELOG.md.
# Usage: sh scripts/release/changelog.sh [--no-tags]
# --no-tags prints CHANGELOG.md alone, in the same layout. why: dev builds must not depend on the tags, so a new tag changes no build input
# why: only the newest tag of a version (0.10.0 over 0.10.0-alpha.2 over -alpha.1) gets a section, because each one's notes
# already list every change since the last stable release
set -eu
# why: Gradle on Windows passes this script's path with backslashes, which dirname does not split
cd "$(dirname "$(printf %s "$0" | tr '\134' /)")/../.."
echo "# Changelog"
if [ "${1:-}" != --no-tags ]; then
  seen=
  git -c versionsort.suffix=- tag -l 'v[0-9]*' --sort=-v:refname --format='%(refname:short) %(creatordate:short)' |
    while read -r tag day; do
      version=${tag#v}
      case " $seen " in *" ${version%%-*} "*) continue ;; esac
      seen="$seen ${version%%-*}"
      grep -q "^## $version " CHANGELOG.md && continue
      notes=$(git tag -l "$tag" --format='%(contents:body)' | sed -n '/^## /,$p' |
        sed -e 's/^## /### /' -e 's/\*\*//g' -e 's/ ([0-9a-f]\{7,\})$//')
      [ -n "$notes" ] || continue
      printf '\n## %s - %s\n\n%s\n' "$version" "$day" "$notes"
    done
fi
echo
# why: awk, not sed: BSD sed (macOS) refuses a command list without ';' before the '}', and the macOS package build runs this
awk 'found || /^## / { found = 1; print }' CHANGELOG.md
