#!/bin/sh
# why: the owner runs scripts/release/fdroid-key.sh once; a second key would break the repository for everyone who added it, so it must
# never replace one, and what it gives GitHub must be the key it kept (#1980)
# Usage: sh scripts/dev/tests/fdroid-key-test.sh
. "$(dirname "$0")/lib.sh"

new_repo

# github_has <exit code> <answer>: what `gh variable get FDROID_FINGERPRINT` says from now on
github_has() {
    : > "$FAKE_GH/rules"
    : > "$FAKE_GH/calls"
    gh_rule 0 'auth status' ':'
    gh_rule "$1" 'variable get FDROID_FINGERPRINT *' "$2"
    gh_rule 0 'secret set FDROID_KEYSTORE_B64 *' "cat > $tmp/b64"
    gh_rule 0 'secret set FDROID_KEYSTORE_PASS *' "cat > $tmp/pass"
    gh_rule 0 'variable set FDROID_FINGERPRINT *' ':'
}
no_key() { github_has 1 "echo 'variable FDROID_FINGERPRINT was not found' >&2"; }

run() { sh "$scripts/release/fdroid-key.sh" "$tmp/${1:-kept}" > "$tmp/log" 2>&1; }

no_key
expect "creates the key" run
base64 -d "$tmp/b64" > "$tmp/uploaded.p12"
expect "uploads the key it kept" cmp -s "$tmp/uploaded.p12" "$tmp/kept/tyba-fdroid.p12"
expect "keeps the password beside it" [ "$(cat "$tmp/kept/tyba-fdroid.password")" = "$(cat "$tmp/pass")" ]
expect "keeps them private" [ "$(stat -c %a "$tmp/kept/tyba-fdroid.p12" "$tmp/kept/tyba-fdroid.password" | sort -u)" = 600 ]
fingerprint=$(keytool -exportcert -keystore "$tmp/uploaded.p12" -storepass "$(cat "$tmp/pass")" -alias tyba-fdroid 2> /dev/null |
    sha256sum | cut -d' ' -f1 | tr a-f A-F)
expect "sets the fingerprint of that key" gh_called "variable set FDROID_FINGERPRINT *$fingerprint*"
expect "writes to this repository" gh_called 'secret set FDROID_KEYSTORE_B64 --repo marcosfariasdevops/tyba*'

# why: a run that failed halfway sends the same key again
cp "$tmp/b64" "$tmp/first"
github_has 0 "echo $fingerprint"
expect "runs again" run
expect "with the same key" cmp -s "$tmp/first" "$tmp/b64"

# why: another folder or computer would make a second key, and overwriting the secrets can destroy the last copy of the first
github_has 0 "echo $fingerprint"
expect "refuses another folder once GitHub has a key" ! run other
expect "says why" grep -q FDROID_FINGERPRINT "$tmp/log"
expect "keeps no second key" [ ! -f "$tmp/other/tyba-fdroid.p12" ]
expect "leaves GitHub's secrets alone" ! gh_called 'secret set *'
github_has 0 "printf '%064d\n' 0"
expect "refuses a folder whose key is not GitHub's" ! run
expect "and sends nothing" ! gh_called 'secret set *'
github_has 1 "echo 'HTTP 502' >&2"
expect "refuses when GitHub cannot say which key it has" ! run
expect "and sends nothing then" ! gh_called 'secret set *'

finish_tests
