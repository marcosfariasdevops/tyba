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
  # why: the other release job may create it first; 409 means it exists, which is what is wanted
  code=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H "$auth" -H 'Content-Type: application/json' -d "{\"tag_name\":\"$tag\",\"name\":\"$tag\"}" "$api/releases")
  case "$code" in 201|409) ;; *) echo "creating release $tag failed: HTTP $code"; exit 1 ;; esac
  id=$(release_id)
fi
for f; do
  name=$(basename "$f")
  # why: a re-run replaces the asset instead of failing on the same name
  for old in $(curl -sf -H "$auth" "$api/releases/$id/assets" | jq -r --arg n "$name" '.[] | select(.name == $n) | .id'); do
    curl -sf -X DELETE -H "$auth" "$api/releases/$id/assets/$old"
  done
  curl -sf -X POST -H "$auth" -F "attachment=@$f" "$api/releases/$id/assets?name=$name" >/dev/null
  echo "uploaded $name to release $tag"
done
