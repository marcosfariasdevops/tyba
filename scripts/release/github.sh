#!/bin/sh
# Uploads files to the GitHub release of a tag, making the release first when there is none: the tag's notes (the annotated tag message
# scripts/release/tag.sh writes), a line saying which packages are unsigned and one about the Telegram API are its text.
# A file already on the release is replaced.
# gh takes the token from GH_TOKEN and the repository from GH_REPO.
#   GH_TOKEN=<token> GH_REPO=<owner>/<repo> sh scripts/release/github.sh <tag> <file>...
set -eu
tag=$1
shift
if ! gh release view "$tag" >/dev/null 2>&1; then
  # why: the release jobs run side by side; when another one made the release first, create fails and the view below finds it.
  # --verify-tag stops gh from making a missing tag on the default branch's head
  # why: unsigned until certificates exist (ADR 0001), so the notes say why the system warns on first open
  { git tag -l "$tag" --format='%(contents:body)'
    printf '\n%s\n' "The Windows and macOS packages are not signed or notarized yet, so the system warns the first time one opens. The iOS .ipa is unsigned too: install it with a tool that signs it with your own Apple account, such as iloader; a free account's signature lasts 7 days."
    # why: section 2.2 of Telegram's API terms asks for it where the app is offered (docs/telegram.md)
    printf '\n%s\n' "Tyba uses the Telegram API and is part of the Telegram ecosystem. It is not an official Telegram app."
  } | gh release create "$tag" --verify-tag --title "$tag" --notes-file - >/dev/null || true
  gh release view "$tag" >/dev/null || { echo "no GitHub release for $tag and it could not be made" >&2; exit 1; }
fi
# why: --clobber replaces an asset of the same name, so a rerun of a job uploads again instead of failing
gh release upload "$tag" --clobber "$@"
for f; do echo "uploaded $(basename "$f") to the GitHub release $tag"; done
