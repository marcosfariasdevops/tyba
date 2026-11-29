#!/bin/sh
# why: the local runner takes the check job's image from this host's podman instead of a registry, so it is built here
# (once, and again after .forgejo/ci.Containerfile changes; bump the tag in .forgejo/workflows/ci.yml with it)
# Usage: sh scripts/ci/image.sh
set -eu
cd "$(dirname "$0")/../.."
TAG=$(sed -n 's/^ *image: *\(localhost\/tyba-ci:[^ ]*\).*/\1/p' .forgejo/workflows/ci.yml | head -n 1)
[ -n "$TAG" ] || { echo "no localhost/tyba-ci image in .forgejo/workflows/ci.yml" >&2; exit 1; }
podman build -t "$TAG" -f .forgejo/ci.Containerfile .forgejo
echo "$TAG"
