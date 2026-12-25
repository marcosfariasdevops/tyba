#!/bin/sh
# Proves on an iPad simulator that the installed debug app goes on showing a video in a picture-in-picture window while another app is on the
# screen, and in itself when it comes back (docs/player.md); an iPhone simulator has no such window. Boots the newest iPad there is and
# installs the app. The app prints every second how many frames went to the window and to its own picture (iosApp's FloatingProof.kt).
# Leaves its log and screenshots in <out dir>. The clip is the one of proof.sh. Needs macOS with Xcode, curl and jq.
# Usage: sh scripts/ios/floating-proof.sh <Tyba.app> <bundle id> <out dir>
set -eu
app=$1
bundle=$2
out=$3
log=$out/proof-floating.log
clip=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media/movie_300.webm
clip_sha256=bf5a64b589e3afe870ebc7c7d6c517184a6a5731ec51ae336ce2cc5375bbaeb0

udid=$(xcrun simctl list devices available -j | jq -r '[.devices | to_entries[] | select(.key | test("SimRuntime.iOS-'"${FLOATING_OS:-}"'")) | .key as $os
    | .value[] | select(.name | startswith("iPad")) | {udid, os: ($os | [scan("[0-9]+") | tonumber])}] | sort_by(.os) | last.udid // empty')
[ -n "$udid" ] || { echo "floating-proof.sh: no iPad simulator on this machine" >&2; exit 1; }
xcrun simctl list devices | grep -B 40 "$udid" | grep -e "^--" -e "$udid" | tail -n 2
xcrun simctl boot "$udid"
xcrun simctl bootstatus "$udid"
xcrun simctl install "$udid" "$app"
data=$(xcrun simctl get_app_container "$udid" "$bundle" data)
curl -fsSL --proto '=https' --retry 3 -o "$data/tmp/clip.webm" "$clip"
echo "$clip_sha256  $data/tmp/clip.webm" | shasum -a 256 -c -

# <what> <awk condition over position, open, window, app, playing and state>: waits up to a minute and a half for a line of the app that meets it
await() {
    tries=0
    until tail -n 1 "$log" | awk -v FS='[= ]' '/^floating: / { position = $3 + 0; open = $5; window = $7 + 0; app = $9 + 0; playing = $11; state = $NF; placed = $(NF - 2); if ('"$2"') found = 1 } END { exit !found }'; do
        tries=$((tries + 1))
        if [ "$tries" -ge 90 ]; then
            echo "floating-proof.sh: never $1; the app's last lines:" >&2
            tail -n 40 "$log" "$out/proof-floating.err" >&2
            xcrun simctl io "$udid" screenshot "$out/proof-floating-failed.png" || true
            exit 1
        fi
        sleep 1
    done
    echo "floating-proof.sh: $1: $(tail -n 1 "$log")"
}

# <field>: its number in the app's last line
last() {
    grep '^floating: ' "$log" | tail -n 1 | sed "s/.* $1=\([0-9]*\).*/\1/"
}

: > "$log"
xcrun simctl launch --stdout="$log" --stderr="$out/proof-floating.err" "$udid" "$bundle" -proof-floating "$data/tmp/clip.webm"
tries=0
until grep -q '^inline: shown' "$log" || [ "$tries" -ge 180 ]; do tries=$((tries + 1)); sleep 1; done
xcrun simctl io "$udid" screenshot "$out/proof-floating-inline.png"
tries=0
until grep -q '^inline: over' "$log" || [ "$tries" -ge 90 ]; do tries=$((tries + 1)); sleep 1; done
await "played in the app" 'position >= 3000 && app >= 30 && open == "false"'
xcrun simctl launch "$udid" com.apple.Preferences
await "opened the window" 'open == "true" && window >= 1'
drawn=$(last window)
inside=$(last app)
await "went on in the window" "open == \"true\" && window >= $drawn + 60 && playing == \"true\""
# why: the app lock closes and device sync ends only then, and iOS may put that off while the window is open
await "was told that it is in the background" "open == \"true\" && state == \"UIApplicationStateBackground\""
xcrun simctl io "$udid" screenshot "$out/proof-floating.png"
# why: Compose composes nothing off the screen, so the player stays on it; the window goes on
if [ "$(last app)" -gt "$inside" ]; then echo "floating-proof.sh: the app drew its own picture off the screen" >&2; exit 1; fi
# why: the app runs, so this brings it to the screen and starts nothing
xcrun simctl launch "$udid" "$bundle"
(await "came back to the app" "open == \"false\" && app >= $inside + 60 && playing == \"true\"") || echo "floating-proof.sh: NEVER came back playing"
grep '^pip: ' "$log" || true
xcrun simctl io "$udid" screenshot "$out/proof-floating-back.png"
grep '^frame: ' "$log" | awk 'NR % 4 == 1' | head -n 40
red=https://raw.githubusercontent.com/web-platform-tests/wpt/ec7edc53e50c2a4068c288a6149747d318341f7c/media-source/mp4/test-v-128k-320x240-30fps-10kfr.mp4
curl -fsSL --proto '=https' --retry 3 -o "$data/tmp/red.mp4" "$red"
xcrun simctl terminate "$udid" "$bundle" || true
xcrun simctl launch --stderr="$out/proof-control.err" "$udid" "$bundle" -proof-control "$data/tmp/red.mp4"
sleep 25
xcrun simctl io "$udid" screenshot "$out/proof-control-inline.png"
xcrun simctl launch "$udid" com.apple.Preferences
sleep 40
xcrun simctl io "$udid" screenshot "$out/proof-control.png"
grep 'control:' "$out/proof-control.err" | tail -n 5
xcrun simctl boot "$udid" 2>/dev/null || true
xcrun simctl terminate "$udid" "$bundle" || true
xcrun simctl launch --stderr="$out/proof-buffers.err" "$udid" "$bundle" -proof-buffers
sleep 20
xcrun simctl io "$udid" screenshot "$out/proof-buffers-inline.png"
xcrun simctl launch "$udid" com.apple.Preferences
sleep 30
xcrun simctl io "$udid" screenshot "$out/proof-buffers.png"
grep 'control:' "$out/proof-buffers.err" | tail -n 3
xcrun simctl shutdown "$udid"

for shot in proof-floating-inline proof-floating proof-floating-back proof-control-inline proof-control proof-buffers-inline proof-buffers; do
    sips -z 48 72 -s format bmp "$out/$shot.png" --out "$out/$shot.bmp" >/dev/null
    python3 -I - "$out/$shot.bmp" <<'PY'
import struct, sys
d = open(sys.argv[1], "rb").read()
start, w, h, depth = struct.unpack_from("<I4xii2xH", d, 10)
n = depth // 8
row = (w * n + 3) // 4 * 4
lines = []
for y in range(abs(h)):
    at = start + y * row
    lines.append("".join(" .:-=+*#%@"[sum(d[at + x * n:at + x * n + 3]) * 9 // 765] for x in range(w)))
if h > 0: lines.reverse()
print(sys.argv[1]); print("\n".join("|" + l + "|" for l in lines))
PY
done
