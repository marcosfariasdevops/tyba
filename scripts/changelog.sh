#!/bin/sh
# Prints the changelog Settings > About shows: a section for every v* tag `mstack release` wrote notes into, then CHANGELOG.md.
set -eu
cd "$(dirname "$0")/.."
echo "# Changelog"
git -c versionsort.suffix=- tag -l 'v[0-9]*' --sort=-v:refname --format='%(refname:short) %(creatordate:short)' |
  while read -r tag day; do
    version=${tag#v}
    grep -q "^## $version " CHANGELOG.md && continue
    notes=$(git tag -l "$tag" --format='%(contents:body)' | sed -n '/^## /,$p' |
      sed -e 's/^## /### /' -e 's/\*\*//g' -e 's/ ([0-9a-f]\{7,\})$//')
    [ -n "$notes" ] || continue
    printf '\n## %s - %s\n\n%s\n' "$version" "$day" "$notes"
  done
echo
sed '1,/^## /{/^## /!d}' CHANGELOG.md
