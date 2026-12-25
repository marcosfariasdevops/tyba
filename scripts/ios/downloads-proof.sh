#!/bin/sh
# Proves on a booted simulator what the installed debug app does with a download that is more than one file (docs/downloads.md, iosApp's
# DownloadsProof.kt): it joins a video with the audio that came in another file, saves an HLS playlist and a DASH manifest whose segments are
# byte ranges and one that counts them, over TLS from a server on this machine, and plays the results; it fails a playlist with a segment that
# is not there; it reads 512 MiB that come whole without holding them in memory; and iOS fetches the rest of a file while another app is on
# the screen.
# Its log and a screenshot stay in <out dir>. The simulator is left trusting the certificate authority made here.
# Needs macOS with Xcode, curl, openssl and python3.
# Usage: sh scripts/ios/downloads-proof.sh <simulator udid> <bundle id> <out dir>
set -eu
udid=$1
bundle=$2
out=$3
port=8445
log=$out/proof-downloads.log
served=$out/proof-downloads.server
. "$(dirname "$0")/media.sh"

data=$(xcrun simctl get_app_container "$udid" "$bundle" data)
video=$data/tmp/video.part
audio=$data/tmp/audio.part
serve_media "$udid" "$port" "$video" "$audio" "$served" DNS:localhost

xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
rm -f "$out/proof-downloads.sent"
: > "$log"
launched=$(xcrun simctl launch --stdout="$log" --stderr="$out/proof-downloads.err" "$udid" "$bundle" \
    -proof-downloads "$video" "$audio" "https://localhost:$port")
echo "$launched"
tries=0
away=
back=
until grep -q '^proof: done' "$log" || [ "$tries" -ge 300 ]; do
    tries=$((tries + 1))
    # why: a simulator's app is a process of the Mac, and one that ended by itself says nothing more
    kill -0 "${launched##*: }" 2>/dev/null || break
    if [ -z "$away" ] && grep -q '^proof: leaving' "$log"; then
        xcrun simctl launch "$udid" com.apple.Preferences
        away=$tries
    elif [ -n "$away" ] && [ -z "$back" ] && { grep -q '^sent /slow' "$served" || [ "$tries" -ge $((away + 120)) ]; }; then
        # why: the file takes 30 s, but iOS starts a transfer when it likes, so the app stays off the screen until the server sent it all
        grep '^sent /slow' "$served" > "$out/proof-downloads.sent" || true
        xcrun simctl launch "$udid" "$bundle"
        back=1
    fi
    sleep 2
done
# why: iOS may wake the app as soon as it has the file, and then the proof ends with the app still off the screen
if [ -n "$away" ] && [ -z "$back" ]; then grep '^sent /slow' "$served" > "$out/proof-downloads.sent" || true; fi
xcrun simctl io "$udid" screenshot "$out/proof-downloads.png" || true
grep '^proof: ' "$log" || true
missing=
for part in join join-refused join-cancelled playlist dash dash-counted playlist-hole whole off-screen; do
    grep -q "^proof: passed=$part\$" "$log" || missing="$missing $part"
done
[ -s "$out/proof-downloads.sent" ] || missing="$missing sent-off-screen"
if [ -z "$missing" ] && ! grep -q '^tyba: uncaught' "$log"; then
    echo "downloads-proof.sh: the join, the refusal, the cancellation, the playlist, the DASH manifest, the playlist with a hole, the bounded body and the file fetched off the screen passed"
else
    echo "downloads-proof.sh: FAILED:$missing; the server's and the app's last lines:" >&2
    tail -n 60 "$served" "$log" "$out/proof-downloads.err" >&2 || true
    exit 1
fi
