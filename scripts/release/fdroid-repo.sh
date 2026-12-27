#!/bin/sh
# Builds Tyba's F-Droid repository into <out> from the APKs of the newest release that has all of them, with fdroidserver, which signs
# the index (docs/site.md). .github/workflows/site.yml publishes <out> as fdroid/repo.
# Usage: sh scripts/release/fdroid-repo.sh <out>
# gh takes the token from GH_TOKEN. FDROID_KEYSTORE_B64 and FDROID_KEYSTORE_PASS are the keystore with the one key that signs the
# index (the APK's, or the one scripts/release/fdroid-key.sh made), and FDROID_FINGERPRINT the one the page's button carries.
set -eu
[ $# = 1 ] || { echo "usage: sh scripts/release/fdroid-repo.sh <out>" >&2; exit 2; }
mkdir -p "$1"
out=$(cd "$1" && pwd)
cd "$(dirname "$0")/../.."
root=$(pwd)
: "${FDROID_KEYSTORE_B64:?}" "${FDROID_KEYSTORE_PASS:?}" "${FDROID_FINGERPRINT:?}" "${GITHUB_REPOSITORY:?}"
export FDROID_KEYSTORE_PASS

umask 077
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
printf '%s' "$FDROID_KEYSTORE_B64" | base64 -d > "$work/key.p12"
# why: an app that added the repository trusts that one key, so an index signed with another would break it for everyone
# why: keytool prints its errors to standard output, so they are shown rather than lost in the pipe
entries=$(keytool -list -keystore "$work/key.p12" -storepass:env FDROID_KEYSTORE_PASS) || { echo "$entries" >&2; exit 1; }
alias=$(echo "$entries" | sed -n 's/,.*PrivateKeyEntry.*//p' | head -n 1)
# why: in a file first, since a pipe would hide a failing keytool and hash its error message
keytool -exportcert -keystore "$work/key.p12" -storepass:env FDROID_KEYSTORE_PASS -alias "$alias" -file "$work/cert" > /dev/null
found=$(sha256sum < "$work/cert" | cut -d' ' -f1 | tr a-f A-F)
[ "$found" = "$FDROID_FINGERPRINT" ] || {
    echo "the key's fingerprint is $found, FDROID_FINGERPRINT is $FDROID_FINGERPRINT" >&2
    exit 1
}

# why: a release still being uploaded would leave some phones without an APK, so the one before is served until then
releases=$(gh api "repos/$GITHUB_REPOSITORY/releases?per_page=10")
tag=$(printf '%s' "$releases" | jq -r '[.[] | select((.draft or .prerelease) | not)
    | .tag_name as $tag
    | select([.assets[] | select(.state == "uploaded") | .name] as $names
        | ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"] | all("tyba-\($tag | ltrimstr("v"))-android-\(.).apk" | IN($names[])))
    | $tag] | first // empty')
[ -n "$tag" ] || { echo "no release on GitHub has an APK for every ABI" >&2; exit 1; }

mkdir "$work/repo"
cp -R packaging/fdroid/metadata "$work/metadata"
icons=$work/metadata/io.gitlab.marcosfariasdev.tyba/en-US
mkdir -p "$icons"
cp "$root/site/public/icon.png" "$icons/icon.png"
# why: fdroidserver reads the repository's own icon from beside config.yml
cp "$root/site/public/icon.png" "$work/icon.png"
# why: one APK per ABI, without the universal one, which weighs as much as two of them and a phone never needs
gh release download "$tag" --repo "$GITHUB_REPOSITORY" --dir "$work/repo" \
    --pattern '*-android-arm64-v8a.apk' --pattern '*-android-armeabi-v7a.apk' --pattern '*-android-x86.apk' --pattern '*-android-x86_64.apk'

# why: fdroidserver keeps each version's "added" date from the index in repo/, so it gets the published one. Only a repository not yet
# published has none (404); any other failure stops here, rather than mark every version as new
status=$(curl -sSL --retry 3 --max-time 60 -o "$work/repo/index-v2.json" -w '%{http_code}' \
    https://marcosfariasdevops.github.io/tyba/fdroid/repo/index-v2.json)
case $status in
    200) ;;
    404) rm -f "$work/repo/index-v2.json" ;;
    *) echo "the published index answered HTTP $status" >&2; exit 1 ;;
esac
cd "$work"
cat > config.yml <<CONFIG
repo_url: https://marcosfariasdevops.github.io/tyba/fdroid/repo
repo_name: Tyba
repo_description: Tyba, from its own releases on GitHub.
repo_icon: icon.png
repo_keyalias: $alias
keystore: key.p12
keystorepass: {env: FDROID_KEYSTORE_PASS}
keypass: {env: FDROID_KEYSTORE_PASS}
keydname: CN=Tyba
CONFIG
chmod 600 config.yml
fdroid update
# why: only the repository is published; the key and the config stay in the work folder, which goes with the job
# why: status/ describes the machine that ran it, which no client reads
rm -rf repo/status
cp -R repo/. "$out/"
# why: umask keeps the key private, and the web server must read the rest
chmod -R a+rX "$out"
echo "F-Droid repository of $tag in $out"
