#!/bin/sh
# Shared by translation-models.sh and voice-models.sh (sourced): publishes the model files the app pins to the pre-release it downloads
# them from, made when there is none. Each file is checked against its line in the app's manifest first. A file already on the release is
# never replaced, since installed apps expect its bytes: one with other bytes stops the run.
# gh takes the token from GH_TOKEN and the repository from GH_REPO.

# read_manifest <manifest>: sets $commit and $tag from its constants and lists its files in $work/files, as "name size sha256"; the caller
# then puts them in $work/upstream/models, and the licences beside that folder, each in a file LICENSE*
read_manifest() {
    manifest=$1
    commit=$(sed -n 's/^internal const val [A-Z]*_COMMIT = "\([0-9a-f]*\)"$/\1/p' "$manifest")
    tag=$(sed -n 's/^internal const val [A-Z]*_RELEASE = "\([a-z0-9-]*\)"$/\1/p' "$manifest")
    [ -n "$commit" ] && [ -n "$tag" ] || { echo "no commit or release name in $manifest" >&2; exit 1; }
    case $tag in v*) echo "the release $tag would be taken for a version" >&2; exit 1 ;; esac
    work=$(mktemp -d)
    trap 'rm -rf "$work"' EXIT
    sed -n 's/^ *\([A-Za-z_.-]*\.gz\) \([0-9]*\) \([0-9a-f]\{64\}\)$/\1 \2 \3/p' "$manifest" > "$work/files"
    [ -s "$work/files" ] || { echo "no files in $manifest" >&2; exit 1; }
}

# publish_models <title> <notes>
publish_models() {
    [ -s "$work/upstream/LICENSE" ] || { echo "no licence at $commit" >&2; exit 1; }
    while read -r name size sha; do
        file=$work/upstream/models/$name
        [ "$(wc -c < "$file")" -eq "$size" ] && [ "$(sha256sum < "$file" | cut -d' ' -f1)" = "$sha" ] ||
            { echo "$name at $commit does not match its line in $manifest" >&2; exit 1; }
    done < "$work/files"

    if ! gh release view "$tag" >/dev/null 2>&1; then
        gh release create "$tag" --prerelease --latest=false --title "$1" --notes "$2"
    fi
    # why: a release still empty of assets is read the same way, and GitHub gives each finished asset the SHA-256 of its bytes
    gh api "repos/$GH_REPO/releases/tags/$tag" --jq '.assets[] | select(.state == "uploaded") | "\(.name) \(.digest)"' > "$work/published"

    set --
    for licence in "$work"/upstream/LICENSE*; do
        grep -q "^${licence##*/} " "$work/published" || set -- "$@" "$licence"
    done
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
}
