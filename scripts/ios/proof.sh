#!/bin/sh
# Proves on a booted simulator that the installed debug app plays video (docs/player.md), with no extension and no account: a VP9 and Opus
# clip from a file, the same clip over HTTPS through the app's own network, a sound with a silence that Skip silence cuts out while Normalize
# volume runs, and a server with a certificate nobody signed, which it must refuse. The app prints its position every second (iosApp's
# PlayerProof.kt); each run leaves its log in <out dir>, and those with a picture a screenshot.
# The clip is web-platform-tests' (BSD-3-Clause), pinned by commit and sha256. Needs macOS with Xcode, curl, openssl and python3.
# Usage: sh scripts/ios/proof.sh <simulator udid> <bundle id> <out dir>
set -eu
udid=$1
bundle=$2
out=$3
clip=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media/movie_300.webm
clip_sha256=bf5a64b589e3afe870ebc7c7d6c517184a6a5731ec51ae336ce2cc5375bbaeb0
port=8443

# <name> <address> [flag]: starts the app on the address, in place of the one that runs
play() {
    xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
    : > "$out/$1.log"
    xcrun simctl launch --stdout="$out/$1.log" --stderr="$out/$1.err" "$udid" "$bundle" "${3:--proof}" "$2"
}

# <name> <awk condition over position, drawn and error, and for the filters ended, elapsed, duration and the line itself>: waits for a line of the
# app that meets it
await() {
    tries=0
    until awk -v FS='[= ]' '/^proof: / { position = $3 + 0; drawn = $7 + 0; error = $9; ended = $11; elapsed = $13 + 0; duration = $15 + 0; if ('"$2"') found = 1 } END { exit !found }' "$out/$1.log"; do
        tries=$((tries + 1))
        if [ "$tries" -ge 60 ]; then
            echo "proof.sh: $1 did not get there; its last lines:" >&2
            tail -n 40 "$out/$1.log" "$out/$1.err" >&2
            xcrun simctl io "$udid" screenshot "$out/$1.png" || true
            exit 1
        fi
        sleep 2
    done
}

# <name> <address>: the clip must run on, with frames on the screen
plays() {
    play "$1" "$2"
    await "$1" 'position >= 5000 && drawn >= 30 && error == "null"'
    xcrun simctl io "$udid" screenshot "$out/$1.png"
    await "$1" 'position >= 10000 && error == "null"'
    echo "proof.sh: $1 plays: $(grep '^proof: ' "$out/$1.log" | tail -n 1)"
}

data=$(xcrun simctl get_app_container "$udid" "$bundle" data)
curl -fsSL --proto '=https' --retry 3 -o "$data/tmp/clip.webm" "$clip"
echo "$clip_sha256  $data/tmp/clip.webm" | shasum -a 256 -c -
plays proof-file "$data/tmp/clip.webm"
plays proof-https "$clip"

# why: the file plays for 36 s and its silence for 30, so an end sooner than the silence alone is one that skipped it. The position is no proof:
# the filter closes the gap in the timestamps, so it stays behind the file
python3 -I - "$data/tmp/silence.wav" <<'PY'
import array, math, sys, wave
rate = 44100
tone = array.array("h", (int(8000 * math.sin(2 * math.pi * 440 * i / rate)) for i in range(3 * rate))).tobytes()
with wave.open(sys.argv[1], "wb") as f:
    f.setnchannels(1)
    f.setsampwidth(2)
    f.setframerate(rate)
    f.writeframes(tone + bytes(30 * rate * 2) + tone)
PY
play proof-filters "$data/tmp/silence.wav" -proof-filters
await proof-filters 'ended == "true" && elapsed < 30000 && duration >= 35000 && error == "null" && /af=.*silenceremove.*dynaudnorm/'
echo "proof.sh: the silence was skipped: $(grep 'ended=true' "$out/proof-filters.log" | head -n 1)"

keys=$(mktemp -d)
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost -addext subjectAltName=DNS:localhost \
    -keyout "$keys/key" -out "$keys/cert" 2>/dev/null
python3 -u - "$port" "$keys/cert" "$keys/key" > "$out/proof-untrusted.server" <<'PY' &
import socket, ssl, sys
tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
tls.load_cert_chain(sys.argv[2], sys.argv[3])
listener = socket.create_server(("127.0.0.1", int(sys.argv[1])))
print("listening")
while True:
    peer, _ = listener.accept()
    print("connected")
    try:
        peer.settimeout(10)
        with tls.wrap_socket(peer, server_side=True) as s:
            print("asked" if s.recv(4096) else "left")
    except OSError as e:
        print("refused", e)
PY
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
play proof-untrusted "https://localhost:$port/clip.webm"
await proof-untrusted 'error != "null"'
cat "$out/proof-untrusted.server"
# why: an app that never got there, or one that sent its request, proves nothing or the opposite
grep -q '^connected' "$out/proof-untrusted.server" || { echo "proof.sh: the app did not reach the untrusted server" >&2; exit 1; }
if grep -q '^asked' "$out/proof-untrusted.server"; then echo "proof.sh: the app trusted a certificate nobody signed" >&2; exit 1; fi
echo "proof.sh: the untrusted server was refused"
