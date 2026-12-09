#!/bin/sh
# Uploads files to the GitHub release of a tag, making the release first when there is none: the tag's notes (the annotated tag message
# scripts/release/tag.sh writes) are its text, and a -alpha.N or -beta.N tag is a pre-release. A file already on the release is replaced.
# gh takes the token from GH_TOKEN and the repository from GH_REPO.
#   GH_TOKEN=<token> GH_REPO=<owner>/<repo> sh scripts/release/github.sh <tag> <file>...
set -eu
tag=$1
shift
if ! gh release view "$tag" >/dev/null 2>&1; then
  pre=
  case $tag in *-*) pre=--prerelease ;; esac
  # why: the release jobs run side by side; when another one made the release first, create fails and the view below finds it.
  # --verify-tag stops gh from making a missing tag on the default branch's head
  git tag -l "$tag" --format='%(contents:body)' |
    gh release create "$tag" --verify-tag --title "$tag" --notes-file - $pre >/dev/null || true
  gh release view "$tag" >/dev/null || { echo "no GitHub release for $tag and it could not be made" >&2; exit 1; }
fi
# why: --clobber replaces an asset of the same name, so a rerun of a job uploads again instead of failing
gh release upload "$tag" --clobber "$@"
for f; do echo "uploaded $(basename "$f") to the GitHub release $tag"; done
