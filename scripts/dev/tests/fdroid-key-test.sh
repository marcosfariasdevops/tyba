#!/bin/sh
# why: the owner runs scripts/release/fdroid-key.sh once; a second key would break the repository for everyone who added it, so it must
# never replace a key file, and what it gives GitHub must be the key it kept (#1980)
# Usage: sh scripts/dev/tests/fdroid-key-test.sh
. "$(dirname "$0")/lib.sh"

new_repo
gh_rule 0 'auth status' ':'
gh_rule 0 'secret set FDROID_KEYSTORE_B64 *' "cat > $tmp/b64"
gh_rule 0 'secret set FDROID_KEYSTORE_PASS *' "cat > $tmp/pass"
gh_rule 0 'variable set FDROID_FINGERPRINT *' ':'

run() { sh "$scripts/release/fdroid-key.sh" "$tmp/kept" > "$tmp/log" 2>&1; }

expect "creates the key" run
base64 -d "$tmp/b64" > "$tmp/uploaded.p12"
expect "uploads the key it kept" cmp -s "$tmp/uploaded.p12" "$tmp/kept/tyba-fdroid.p12"
expect "keeps the password beside it" [ "$(cat "$tmp/kept/tyba-fdroid.password")" = "$(cat "$tmp/pass")" ]
expect "keeps them private" [ "$(stat -c %a "$tmp/kept/tyba-fdroid.p12" "$tmp/kept/tyba-fdroid.password" | sort -u)" = 600 ]
fingerprint=$(keytool -exportcert -keystore "$tmp/uploaded.p12" -storepass "$(cat "$tmp/pass")" -alias tyba-fdroid 2> /dev/null |
    sha256sum | cut -d' ' -f1 | tr a-f A-F)
expect "sets the fingerprint of that key" gh_called "variable set FDROID_FINGERPRINT *$fingerprint*"
expect "writes to this repository" gh_called 'secret set FDROID_KEYSTORE_B64 --repo marcosfariasdevops/tyba*'

# why: a run that failed halfway, or a second computer's, sends the same key again
cp "$tmp/b64" "$tmp/first"
expect "runs again" run
expect "with the same key" cmp -s "$tmp/first" "$tmp/b64"

finish_tests
