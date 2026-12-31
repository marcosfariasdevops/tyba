#!/bin/sh
# why: scripts/release/voice-models.sh publishes files installed apps check by their SHA-256, so it must take them from the pinned
# revision on Hugging Face and upload only what matches the manifest (#2352); translation-models-test.sh has the rest of what the two share
# Usage: sh scripts/dev/tests/voice-models-test.sh
. "$(dirname "$0")/lib.sh"

upstream=$tmp/upstream
revision=0123456789abcdef0123456789abcdef01234567
mkdir -p "$upstream/models"
echo licence > "$upstream/LICENSE"
echo one > "$upstream/models/en-es-it-pt.tzf.gz"
echo two > "$upstream/models/silero_vad.onnx.gz"

new_repo
# why: the voice detector has another licence than the models, whose text the repository keeps
mkdir -p docs/licenses
echo "Copyright (c) 2020-present Silero Team" > docs/licenses/silero-vad.txt
# why: a stand-in for Hugging Face, which has only the pinned revision; the address is the last argument
cat > "$FAKE_GH/bin/curl" <<EOF
#!/bin/sh
for url; do :; done
while [ "\$1" != -o ]; do shift; done
case \$url in
    https://huggingface.co/TelegramMessenger/TinyASR/resolve/$revision/*) cp "$upstream/\${url#*/resolve/$revision/}" "\$2" ;;
    *) exit 22 ;;
esac
EOF
chmod +x "$FAKE_GH/bin/curl"

dir=core/sharedLogic/src/commonMain/kotlin/voice
mkdir -p "$dir"
line() { echo "        $1 $(wc -c < "$upstream/models/$1") $(sha256sum < "$upstream/models/$1" | cut -d' ' -f1)"; }
# manifest <release> <revision>
manifest() {
    {
        echo "internal const val VOICE_COMMIT = \"$2\""
        echo "internal const val VOICE_RELEASE = \"$1\""
        line en-es-it-pt.tzf.gz
        line silero_vad.onnx.gz
    } > "$dir/VoiceModelManifest.kt"
}

gh_rule 1 'release view *' 'true'
gh_rule 0 'release create *' 'true'
gh_rule 0 'api repos/o/r/releases/tags/speech-models-9 *' 'cat "$FAKE_GH/published"'
gh_rule 0 'release upload *' 'true'

# run <published assets, one "name digest" a line>
run() {
    printf '%s' "$1" > "$FAKE_GH/published"
    : > "$FAKE_GH/calls"
    GH_REPO=o/r sh "$scripts/release/voice-models.sh" > "$tmp/log" 2>&1
}

manifest speech-models-9 "$revision"
expect "publishes the files of the pinned revision" run ""
expect "makes a pre-release that is never the latest" gh_called 'release create speech-models-9 --prerelease --latest=false *'
expect "names both licences" gh_called 'release create *Apache-2.0*Silero*MIT*'
expect "uploads both licences and every file" gh_called 'release upload speech-models-9 --clobber */LICENSE */LICENSE-silero-vad */en-es-it-pt.tzf.gz */silero_vad.onnx.gz'
expect "completes a release that lacks the second licence" run "LICENSE sha256:0
"
expect "with that one and the files" gh_called 'release upload speech-models-9 --clobber */LICENSE-silero-vad */en-es-it-pt.tzf.gz *'
mv docs/licenses/silero-vad.txt "$tmp/silero"
expect "stops without the licence of the voice detector" ! run ""
expect "and makes no release then" ! gh_called '*'
mv "$tmp/silero" docs/licenses/silero-vad.txt

manifest speech-models-9 fedcba9876543210fedcba9876543210fedcba98
expect "stops when a file cannot be fetched" ! run ""
expect "and publishes nothing" ! gh_called '*'

manifest speech-models-9 "$revision"
echo changed > "$upstream/models/silero_vad.onnx.gz"
expect "stops at a file that does not match its line" ! run ""
expect "before looking at the release" ! gh_called '*'

# why: a tag that starts with v would start the release workflow
manifest voice-models-9 "$revision"
expect "refuses a release named like a version" ! run ""
expect "and names the reason" grep -q 'would be taken for a version' "$tmp/log"

finish_tests
