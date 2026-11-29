#!/bin/sh
# why: every release carries ~650 MB of packages and the Forgejo disk is small, so only the newest releases are kept;
# the tags stay, since scripts/release/version.sh and scripts/release/tag.sh read them. sh scripts/release/prune.sh <api-url> <token> [keep, default 3]
set -eu
api=$1 auth="Authorization: token $2" keep=${3:-3}
all=$(mktemp)
page=1
while :; do
  json=$(curl -sf -H "$auth" "$api/releases?limit=50&page=$page")
  rows=$(printf '%s' "$json" | jq -r '.[] | "\(.created_at) \(.id) \(.tag_name)"')
  [ -n "$rows" ] || break
  echo "$rows" >> "$all"
  page=$((page + 1))
done
sort -r "$all" | tail -n +$((keep + 1)) | while read -r _ id tag; do
  curl -sf -X DELETE -H "$auth" "$api/releases/$id"
  echo "deleted release $tag (its tag stays)"
done
rm -f "$all"
