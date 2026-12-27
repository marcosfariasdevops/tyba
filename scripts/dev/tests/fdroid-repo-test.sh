#!/bin/sh
# why: scripts/release/fdroid-repo.sh builds what F-Droid clients install from, so it must take a release with every APK, sign the index
# with the key whose fingerprint the page shows, and publish nothing but the repository (#1980)
# Usage: sh scripts/dev/tests/fdroid-repo-test.sh
. "$(dirname "$0")/lib.sh"

keytool -genkeypair -keystore "$tmp/key.p12" -storetype PKCS12 -storepass secret123 -alias tyba-fdroid -keyalg RSA -keysize 2048 \
    -validity 30 -dname CN=test > /dev/null 2>&1
fingerprint=$(keytool -exportcert -keystore "$tmp/key.p12" -storepass secret123 -alias tyba-fdroid 2> /dev/null | sha256sum | cut -d' ' -f1 | tr a-f A-F)

# why: fdroidserver is installed only in the job that publishes; this one records its config and writes an index
cat > "$FAKE_GH/bin/fdroid" <<'INNER'
#!/bin/sh
cp config.yml "$FAKE_GH/config.yml"
ls repo/*.apk > "$FAKE_GH/apks"
ls metadata/* > "$FAKE_GH/metadata"
echo '{}' > repo/index-v2.json
echo jar > repo/entry.jar
INNER
chmod +x "$FAKE_GH/bin/fdroid"
# why: the published index, which the script reads for the dates, is not there in a test
printf '#!/bin/sh\ncat "$FAKE_GH/status"\n' > "$FAKE_GH/bin/curl"
echo 404 > "$FAKE_GH/status"
chmod +x "$FAKE_GH/bin/curl"

# apks <version> <abi>...: the assets of a release
apks() {
    v=$1
    shift
    for abi; do printf '{"name":"tyba-%s-android-%s.apk","state":"uploaded"},' "$v" "$abi"; done | sed 's/,$//'
}
all="arm64-v8a armeabi-v7a x86 x86_64"

new_repo
: > "$FAKE_GH/rules"
# why: the newest release is still being uploaded, and the one before is a prerelease
{
    printf '[{"tag_name":"v0.3.0","draft":false,"prerelease":false,"assets":[%s]},' "$(apks 0.3.0 arm64-v8a)"
    printf '{"tag_name":"v0.2.1","draft":false,"prerelease":true,"assets":[%s]},' "$(apks 0.2.1 $all)"
    printf '{"tag_name":"v0.2.0","draft":false,"prerelease":false,"assets":[%s]}]' "$(apks 0.2.0 $all)"
} > "$tmp/releases.json"
gh_rule 0 'api *releases*' "cat $tmp/releases.json"
gh_rule 0 'release download *' 'while [ $# -gt 0 ]; do [ "$1" != --dir ] || dir=$2; shift; done; for a in '"$all"'; do echo apk > "$dir/tyba-0.2.0-android-$a.apk"; done'

# run <pass> <fingerprint>
run() {
    rm -rf "$tmp/out"
    FDROID_KEYSTORE_B64=$(base64 -w0 "$tmp/key.p12") FDROID_KEYSTORE_PASS=$1 FDROID_FINGERPRINT=$2 GITHUB_REPOSITORY=o/r \
        sh "$scripts/release/fdroid-repo.sh" "$tmp/out" > "$tmp/log" 2>&1
}

expect "builds the repository" run secret123 "$fingerprint"
expect "takes the newest release with every APK" gh_called 'release download v0.2.0 *'
expect "indexes one APK per ABI" [ "$(wc -l < "$FAKE_GH/apks")" = 4 ]
expect "writes the index" [ -f "$tmp/out/index-v2.json" ]
expect "writes the APKs beside it" [ -f "$tmp/out/tyba-0.2.0-android-arm64-v8a.apk" ]
expect "publishes no key and no config" [ -z "$(find "$tmp/out" -name '*.p12' -o -name 'config.yml' -o -name '*.yml')" ]
expect "keeps the password out of the config" ! grep -q secret123 "$FAKE_GH/config.yml"
expect "names the repository's address" grep -q 'https://marcosfariasdevops.github.io/tyba/fdroid/repo' "$FAKE_GH/config.yml"
expect "gives the app's metadata" grep -q 'io.gitlab.marcosfariasdev.tyba' "$FAKE_GH/metadata"
expect "refuses a key that is not the page's" ! run secret123 "$(printf '%064d' 0)"
expect "says why" grep -q fingerprint "$tmp/log"
expect "refuses without the secrets" ! run "" "$fingerprint"
# why: only "not published yet" may start the dates over
echo 500 > "$FAKE_GH/status"
expect "stops when the published index cannot be read" ! run secret123 "$fingerprint"
echo 404 > "$FAKE_GH/status"

# why: until the repository has a key of its own it signs with the APK's, a keystore of another type whose alias this script does not know
keytool -genkeypair -keystore "$tmp/key.jks" -storetype JKS -storepass secret123 -keypass secret123 -alias release -keyalg RSA \
    -keysize 2048 -validity 30 -dname CN=apk > /dev/null 2>&1
mv "$tmp/key.jks" "$tmp/key.p12"
fingerprint=$(keytool -exportcert -keystore "$tmp/key.p12" -storepass secret123 -alias release 2> /dev/null | sha256sum | cut -d' ' -f1 | tr a-f A-F)
expect "signs with the key the keystore holds, whatever its alias" run secret123 "$fingerprint"
expect "tells fdroidserver that alias" grep -q '^repo_keyalias: release$' "$FAKE_GH/config.yml"

finish_tests
