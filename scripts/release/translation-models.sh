#!/bin/sh
# Publishes the model files of on-device translation: takes them from TinyTranslate's repository at the commit the app pins, checks
# each against its line in ModelManifest.kt, and uploads them to the pre-release the app downloads from, made when there is none.
# A file already on the release is never replaced, since installed apps expect its bytes: one with other bytes stops the run.
# gh takes the token from GH_TOKEN and the repository from GH_REPO.
#   GH_TOKEN=<token> GH_REPO=<owner>/<repo> sh scripts/release/translation-models.sh
set -eu
manifest=sharedLogic/src/commonMain/kotlin/translation/device/ModelManifest.kt
commit=$(sed -n 's/^internal const val MODEL_COMMIT = "\([0-9a-f]*\)"$/\1/p' "$manifest")
tag=$(sed -n 's/^internal const val MODEL_RELEASE = "\([a-z0-9-]*\)"$/\1/p' "$manifest")
[ -n "$commit" ] && [ -n "$tag" ] || { echo "no commit or release name in $manifest" >&2; exit 1; }
case $tag in v*) echo "the release $tag would be taken for a version" >&2; exit 1 ;; esac

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
git init -q "$work/upstream"
git -C "$work/upstream" fetch -q --depth 1 https://github.com/dkaraush/tinytranslate "$commit"
git -C "$work/upstream" checkout -q FETCH_HEAD -- models LICENSE

sed -n 's/^ *\([A-Za-z_-]*\.ttpack\.gz\) \([0-9]*\) \([0-9a-f]\{64\}\)$/\1 \2 \3/p' "$manifest" > "$work/files"
[ -s "$work/files" ] || { echo "no files in $manifest" >&2; exit 1; }
while read -r name size sha; do
    file=$work/upstream/models/$name
    [ "$(wc -c < "$file")" -eq "$size" ] && [ "$(sha256sum < "$file" | cut -d' ' -f1)" = "$sha" ] ||
        { echo "$name at $commit does not match its line in $manifest" >&2; exit 1; }
done < "$work/files"

if ! gh release view "$tag" >/dev/null 2>&1; then
    gh release create "$tag" --prerelease --latest=false --title "On-device translation models" --notes \
        "Model files that Tyba downloads to translate on the device, not a version of the app. TinyTranslate (https://github.com/dkaraush/tinytranslate, commit $commit), Apache-2.0, unchanged."
fi
# why: a release still empty of assets is read the same way, and GitHub gives each finished asset the SHA-256 of its bytes
gh api "repos/$GH_REPO/releases/tags/$tag" --jq '.assets[] | select(.state == "uploaded") | "\(.name) \(.digest)"' > "$work/published"

set -- "$work/upstream/LICENSE"
! grep -q '^LICENSE ' "$work/published" || set --
while read -r name _ sha; do
    published=$(awk -v n="$name" '$1 == n { print $2 }' "$work/published")
    if [ -z "$published" ]; then
        set -- "$@" "$work/upstream/models/$name"
    elif [ "$published" != "sha256:$sha" ]; then
        echo "$tag already holds another $name; publish new models under a new release name" >&2
        exit 1
    fi
done < "$work/files"
# why: --clobber replaces only what a stopped upload left half done: every finished file was skipped above
[ $# -eq 0 ] || gh release upload "$tag" --clobber "$@"
