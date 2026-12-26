#!/bin/sh
# Run once by the repository's owner: creates the key that signs Tyba's F-Droid index, keeps it in <folder> (default
# ~/.config/tyba-fdroid) and gives it to GitHub as the FDROID_KEYSTORE_B64 and FDROID_KEYSTORE_PASS secrets, with its fingerprint as
# the FDROID_FINGERPRINT variable. Run again, it sends the same key: it never replaces one.
# Until it runs, the index is signed with the APK's release key. Everyone who added the repository by then has to add it again, so does
# everyone after any later change of key: back the folder up.
# Usage: sh scripts/release/fdroid-key.sh [<folder>]   (needs a JDK's keytool and gh, signed in)
set -eu
dir=${1:-$HOME/.config/tyba-fdroid}
repo=marcosfariasdevops/tyba
command -v keytool > /dev/null || { echo "keytool not found: install a JDK" >&2; exit 1; }
gh auth status > /dev/null 2>&1 || gh api user > /dev/null || { echo "sign in first: gh auth login" >&2; exit 1; }
umask 077
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
# why: everyone who added the repository trusts the key GitHub already has, so another one must never take its place, and not knowing
# which one it has is no reason to guess
if current=$(gh variable get FDROID_FINGERPRINT --repo "$repo" 2> "$work/error"); then
    :
elif grep -q 'was not found' "$work/error"; then
    current=
else
    cat "$work/error" >&2
    exit 1
fi
key=$dir/tyba-fdroid.p12
password=$dir/tyba-fdroid.password
if [ ! -f "$key" ]; then
    [ -z "$current" ] || {
        echo "GitHub already has a key (FDROID_FINGERPRINT $current) and $key is not here: copy the folder of the backup back" >&2
        exit 1
    }
    mkdir -p "$dir"
    head -c 24 /dev/urandom | base64 | tr -d '\n' > "$password"
    keytool -genkeypair -keystore "$key" -storetype PKCS12 -storepass:file "$password" -alias tyba-fdroid -keyalg RSA -keysize 4096 \
        -validity 10000 -dname "CN=Tyba F-Droid repository"
fi
[ -f "$password" ] || { echo "$password is missing: without it $key cannot be used" >&2; exit 1; }
# why: in a file first, since a pipe would hide a failing keytool and hash its error message
keytool -exportcert -keystore "$key" -storepass:file "$password" -alias tyba-fdroid -file "$work/cert"
fingerprint=$(sha256sum < "$work/cert" | cut -d' ' -f1 | tr a-f A-F)
[ -z "$current" ] || [ "$current" = "$fingerprint" ] || {
    echo "GitHub has another key: FDROID_FINGERPRINT is $current, $key is $fingerprint" >&2
    exit 1
}
base64 < "$key" | tr -d '\n' | gh secret set FDROID_KEYSTORE_B64 --repo "$repo"
gh secret set FDROID_KEYSTORE_PASS --repo "$repo" < "$password"
gh variable set FDROID_FINGERPRINT --repo "$repo" --body "$fingerprint"
echo "done. Key in $dir (back it up). Fingerprint: $fingerprint"
