#!/bin/sh
# Prints the Flatpak metainfo with a <release> for every v* tag it does not list yet.
set -eu
cd "$(dirname "$0")/../.."
META=packaging/flatpak/io.gitlab.marcosfariasdev.tyba.metainfo.xml
NEW=$(git -c versionsort.suffix=- tag -l 'v[0-9]*' --sort=-v:refname --format='%(refname:short) %(creatordate:short)' |
  while read -r tag day; do
    grep -q "<release version=\"${tag#v}\"" "$META" || printf '    <release version="%s" date="%s" />\n' "${tag#v}" "$day"
  done)
NEW=$NEW awk '{ print } /<releases>/ && ENVIRON["NEW"] != "" { print ENVIRON["NEW"] }' "$META"
