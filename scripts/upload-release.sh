#!/bin/sh
# why: the release jobs upload into the release mstack release makes; when it is not there after 5 minutes they make it themselves.
# sh scripts/upload-release.sh <api-url> <token> <tag> <file>...
set -eu
api=$1 auth="Authorization: token $2" tag=$3
shift 3
release_id() { curl -sf -H "$auth" "$api/releases/tags/$tag" | jq -r .id; }
id=
for attempt in 1 2 3 4 5 6 7 8 9 10; do
  id=$(release_id || true)
  [ -n "$id" ] && break
  sleep 30
done
if [ -z "$id" ]; then
  curl -sf -X POST -H "$auth" -H 'Content-Type: application/json' -d "{\"tag_name\":\"$tag\",\"name\":\"$tag\"}" "$api/releases" >/dev/null
  id=$(release_id)
fi
for f; do
  curl -sf -X POST -H "$auth" -F "attachment=@$f" "$api/releases/$id/assets?name=$(basename "$f")" >/dev/null
  echo "uploaded $(basename "$f") to release $tag"
done
