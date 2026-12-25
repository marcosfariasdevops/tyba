#!/bin/sh
# Proves on a booted simulator that the installed debug app plays video (docs/player.md), with no extension and no account: a VP9 and Opus
# clip from a file, the same clip over HTTPS through the app's own network, a sound with a silence that Skip silence cuts out while Normalize
# volume runs, a red clip with and without the colour correction for media, and a server with a certificate nobody signed, which it must refuse.
# The first run's own screenshot has to reach Photos with a picture in it, and the seek bar's frames have to come from the buffer. The app
# prints its position every second (iosApp's PlayerProof.kt); each run leaves its log in <out dir>, and those with a picture a screenshot.
# The clips are web-platform-tests' (BSD-3-Clause), pinned by commit and sha256. Needs macOS with Xcode, curl, openssl and python3.
# Usage: sh scripts/ios/proof.sh <simulator udid> <bundle id> <out dir>
set -eu
udid=$1
bundle=$2
out=$3
clip=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media/movie_300.webm
clip_sha256=bf5a64b589e3afe870ebc7c7d6c517184a6a5731ec51ae336ce2cc5375bbaeb0
# Red, with black letters
red=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media-source/mp4/test-v-128k-320x240-30fps-10kfr.mp4
red_sha256=e485ac8a4116d4c9a237b80e8decc1d0cb73c39b10feaede6cfcc30d401abdcf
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

# <name> <pattern>: waits up to two minutes for a line of the app; the caller looks whether it came
said() {
    tries=0
    until grep -q "$2" "$out/$1.log" || [ "$tries" -ge 120 ]; do
        tries=$((tries + 1))
        sleep 1
    done
}

# <picture> <file>: the picture as a bitmap in sRGB, which python3 reads by itself
bitmap() {
    sips -s format bmp --matchTo '/System/Library/ColorSync/Profiles/sRGB Profile.icc' "$1" --out "$2" >/dev/null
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
xcrun simctl privacy "$udid" grant photos-add "$bundle"
plays proof-file "$data/tmp/clip.webm"
# why: the simulator's photos are files of the Mac, so this sees the picture itself and not only what the app says of it
photos=$HOME/Library/Developer/CoreSimulator/Devices/$udid/data/Media/DCIM
said proof-file '^shot: saved='
path=$(sed -n 's/^shot: saved=//p' "$out/proof-file.log")
saved=$(find "$photos" -iname '*.png' -newer "$data/tmp/clip.webm" | head -n 1)
if [ -z "$path" ] || [ "$path" = null ] || [ -z "$saved" ]; then
    echo "proof.sh: no screenshot in Photos; the app said '$path', saved=$saved" >&2
    grep -E "^(shot|frames):" "$out/proof-file.log" >&2 || true
    find "$photos" -type f >&2 || true
    tail -n 3 "$out/proof-file.log" >&2
    xcrun simctl io "$udid" screenshot "$out/proof-shot-failed.png" || true
    exit 1
fi
sips -g pixelWidth -g pixelHeight "$saved"
cp "$saved" "$out/proof-shot.png"
bitmap "$saved" "$out/proof-shot.bmp"
# why: a black picture is saved as well as a good one
python3 -I - "$out/proof-shot.bmp" <<'PY'
import struct, sys
data = open(sys.argv[1], "rb").read()
start, width, height, depth = struct.unpack_from("<I4xii2xH", data, 10)
pixel = depth // 8
row = (width * pixel + 3) // 4 * 4
at = [start + y * row + x * pixel for y in range(abs(height)) for x in range(width)]
spread = max(max(data[i + c] for i in at) - min(data[i + c] for i in at) for c in range(3))
print(f"proof.sh: the saved picture is {width}x{abs(height)}, its colours spread over {spread}")
if spread < 64:
    sys.exit("proof.sh: the saved picture is one plain colour")
PY
rm "$out/proof-shot.bmp"
echo "proof.sh: a screenshot went to Photos"
said proof-file '^frames: '
frames=$(grep '^frames: ' "$out/proof-file.log" || true)
echo "proof.sh: the seek bar's $frames"
colours=$(echo "$frames" | sed -n 's/^frames: width=256 colours=\([0-9]*\) different=true outside=null$/\1/p')
if [ "${colours:-0}" -lt 64 ]; then
    echo "proof.sh: the seek bar has no frames of what is buffered" >&2
    exit 1
fi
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

curl -fsSL --proto '=https' --retry 3 -o "$data/tmp/red.mp4" "$red"
echo "$red_sha256  $data/tmp/red.mp4" | shasum -a 256 -c -
play proof-colour "$data/tmp/red.mp4" -proof-colour
for look in plain corrected; do
    said proof-colour "^look: $look"
    grep -q "^look: $look" "$out/proof-colour.log" || { echo "proof.sh: the red clip never came to its $look picture" >&2; tail -n 40 "$out/proof-colour.log" "$out/proof-colour.err" >&2; exit 1; }
    xcrun simctl io "$udid" screenshot "$out/proof-colour-$look.png"
    bitmap "$out/proof-colour-$look.png" "$out/$look.bmp"
done
# why: the app says each once, and the second later than the first picture was taken
matrix=$(sed -n 's/^look: corrected //p' "$out/proof-colour.log")
python3 -I - "$out/plain.bmp" "$out/corrected.bmp" "$matrix" <<'PY'
import struct, sys

def pixels(path):
    data = open(path, "rb").read()
    start, width, height, depth = struct.unpack_from("<I4xii2xH", data, 10)
    row = (width * depth // 8 + 3) // 4 * 4
    at = (start + y * row + x * depth // 8 for y in range(0, abs(height), 8) for x in range(0, width, 8))
    return [(data[i + 2] / 255, data[i + 1] / 255, data[i] / 255) for i in at]

def corrected(pixel):
    light = [c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4 for c in pixel]
    sums = [min(max(sum(m * c for m, c in zip(matrix[r : r + 3], light)), 0), 1) for r in (0, 3, 6)]
    return [c * 12.92 if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055 for c in sums]

matrix = [float(m) for m in sys.argv[3].split(",")]
# why: the clip is red; the letters in it and what surrounds it are black, white or grey, which the correction leaves alone
pairs = [(a, b) for a, b in zip(pixels(sys.argv[1]), pixels(sys.argv[2])) if a[0] > 0.8 and a[1] < 0.3]
if len(pairs) < 500:
    sys.exit(f"proof.sh: only {len(pairs)} points of the clip's colour are on the screen")
off = sorted(max(abs(x - y) for x, y in zip(corrected(a), b)) * 255 for a, b in pairs)[len(pairs) * 9 // 10]
moved = max(abs(x - y) for x, y in zip(*pairs[len(pairs) // 2])) * 255
print(f"proof.sh: the correction moved the video's colour by {moved:.0f} of 255, within {off:.0f} of what the images get")
if moved < 50 or off > 12:
    sys.exit("proof.sh: the video is not corrected as the images are")
PY
rm "$out/plain.bmp" "$out/corrected.bmp"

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
