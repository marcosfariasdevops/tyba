#!/bin/sh
# Proves on a booted simulator what the installed debug app does with a download that is more than one file (docs/downloads.md, iosApp's
# DownloadsProof.kt): it joins a video with the audio that came in another file, saves an HLS playlist and a DASH manifest whose segments are
# byte ranges and one that counts them, over TLS from a server on this machine, and plays the results; it fails a playlist with a segment that
# is not there; it reads 512 MiB that come whole without holding them in memory; and iOS fetches the rest of a file while another app is on
# the screen.
# Its log and a screenshot stay in <out dir>. The simulator is left trusting the certificate authority made here.
# The two files are web-platform-tests' (BSD-3-Clause), pinned by commit and sha256. Needs macOS with Xcode, curl, openssl and python3.
# Usage: sh scripts/ios/downloads-proof.sh <simulator udid> <bundle id> <out dir>
set -eu
udid=$1
bundle=$2
out=$3
port=8445
log=$out/proof-downloads.log
served=$out/proof-downloads.server
media=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media-source/mp4

data=$(xcrun simctl get_app_container "$udid" "$bundle" data)
video=$data/tmp/video.part
audio=$data/tmp/audio.part
fetch() { # <sha256> <name> <file>
    curl -fsSL --proto '=https' --retry 3 -o "$3" "$media/$2"
    echo "$1  $3" | shasum -a 256 -c -
}
fetch e485ac8a4116d4c9a237b80e8decc1d0cb73c39b10feaede6cfcc30d401abdcf test-v-128k-320x240-30fps-10kfr.mp4 "$video"
fetch f5ddb050c7b97b91515227b6a205491f900a2d623835779600f4c8455bd47565 test-a-128k-44100Hz-1ch.mp4 "$audio"

# why: iOS takes a server's certificate only from an authority it trusts, with a name in subjectAltName and the server's usage
keys=$(mktemp -d)
printf '[req]\ndistinguished_name=dn\n[dn]\n[ca]\nbasicConstraints=critical,CA:TRUE\nkeyUsage=critical,keyCertSign\nsubjectKeyIdentifier=hash\n[leaf]\nsubjectAltName=DNS:localhost\nextendedKeyUsage=serverAuth\n' > "$keys/conf"
openssl req -x509 -newkey rsa:2048 -nodes -sha256 -days 2 -subj '/CN=Tyba proof' -config "$keys/conf" -extensions ca -keyout "$keys/ca.key" -out "$keys/ca.pem" 2>/dev/null
openssl req -newkey rsa:2048 -nodes -subj /CN=localhost -config "$keys/conf" -keyout "$keys/key" -out "$keys/request" 2>/dev/null
openssl x509 -req -sha256 -days 2 -in "$keys/request" -CA "$keys/ca.pem" -CAkey "$keys/ca.key" -CAcreateserial -extfile "$keys/conf" -extensions leaf -out "$keys/cert" 2>/dev/null
xcrun simctl keychain "$udid" add-root-cert "$keys/ca.pem"

python3 -I "$(dirname "$0")/media-server.py" "$port" "$keys/cert" "$keys/key" "$video" "$audio" > "$served" 2>&1 &
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
sleep 2
curl -fsS --noproxy '*' --cacert "$keys/ca.pem" -o /dev/null "https://localhost:$port/master.m3u8"

xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
rm -f "$out/proof-downloads.sent"
: > "$log"
launched=$(xcrun simctl launch --stdout="$log" --stderr="$out/proof-downloads.err" "$udid" "$bundle" \
    -proof-downloads "$video" "$audio" "https://localhost:$port")
echo "$launched"
tries=0
away=
back=
until grep -q '^proof: done' "$log" || [ "$tries" -ge 150 ]; do
    tries=$((tries + 1))
    # why: a simulator's app is a process of the Mac, and one that ended by itself says nothing more
    kill -0 "${launched##*: }" 2>/dev/null || break
    if [ -z "$away" ] && grep -q '^proof: leaving' "$log"; then
        xcrun simctl launch "$udid" com.apple.Preferences
        away=$tries
    elif [ -n "$away" ] && [ "$tries" -eq $((away + 25)) ]; then
        # why: the file takes 30 s, so by now iOS has it, with the app off the screen all the while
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
