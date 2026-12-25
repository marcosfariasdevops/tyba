#!/bin/sh
# Proves on a booted simulator that the installed debug app joins a video with the audio that came in another file, as a download does, and
# plays the result (docs/downloads.md, iosApp's DownloadsProof.kt). Its log and a screenshot stay in <out dir>.
# The two files are web-platform-tests' (BSD-3-Clause), pinned by commit and sha256. Needs macOS with Xcode and curl.
# Usage: sh scripts/ios/downloads-proof.sh <simulator udid> <bundle id> <out dir>
set -eu
udid=$1
bundle=$2
out=$3
log=$out/proof-downloads.log
media=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media-source/mp4

data=$(xcrun simctl get_app_container "$udid" "$bundle" data)
fetch() { # <sha256> <name> <file>
    curl -fsSL --proto '=https' --retry 3 -o "$3" "$media/$2"
    echo "$1  $3" | shasum -a 256 -c -
}
fetch e485ac8a4116d4c9a237b80e8decc1d0cb73c39b10feaede6cfcc30d401abdcf test-v-128k-320x240-30fps-10kfr.mp4 "$data/tmp/video.part"
fetch f5ddb050c7b97b91515227b6a205491f900a2d623835779600f4c8455bd47565 test-a-128k-44100Hz-1ch.mp4 "$data/tmp/audio.part"

xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
: > "$log"
launched=$(xcrun simctl launch --stdout="$log" --stderr="$out/proof-downloads.err" "$udid" "$bundle" \
    -proof-downloads "$data/tmp/video.part" "$data/tmp/audio.part")
echo "$launched"
tries=0
until grep -q '^proof: done' "$log" || [ "$tries" -ge 90 ]; do
    tries=$((tries + 1))
    # why: a simulator's app is a process of the Mac, and one that ended by itself says nothing more
    kill -0 "${launched##*: }" 2>/dev/null || break
    sleep 2
done
xcrun simctl io "$udid" screenshot "$out/proof-downloads.png" || true
grep '^proof: ' "$log" || true
missing=
for part in join join-refused join-cancelled; do
    grep -q "^proof: passed=$part\$" "$log" || missing="$missing $part"
done
if [ -z "$missing" ] && ! grep -q '^tyba: uncaught' "$log"; then
    echo "downloads-proof.sh: the join, the refusal and the cancellation passed"
else
    echo "downloads-proof.sh: FAILED:$missing; the app's last lines:" >&2
    tail -n 60 "$log" "$out/proof-downloads.err" >&2 || true
    exit 1
fi
