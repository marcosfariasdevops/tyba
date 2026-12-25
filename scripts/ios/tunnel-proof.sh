#!/bin/sh
# Proves on a booted simulator that the installed debug app's traffic goes through a WireGuard tunnel (docs/network.md, iosApp's
# TunnelProof.kt). The WireGuard server is iosApp/tunnel/peer on this machine: inside its tunnel a name that no other resolver knows leads to
# media-server.py. The app connects, reads a file, plays an HLS playlist and downloads a DASH manifest by that name, opens the tunnel's sockets
# again and starts it anew. Then this script stops the WireGuard server, and no request may leave, also not to <direct name>, which this machine resolves to 127.0.0.1
# (ios.yml adds it to /etc/hosts). It has to look public, since iOS connects to localhost past any proxy. DNS queries are not watched.
# Its log and a screenshot stay in <out dir>. The simulator is left trusting the certificate authority made here.
# Needs macOS with Xcode, Go, curl, openssl and python3.
# Usage: sh scripts/ios/tunnel-proof.sh <simulator udid> <bundle id> <out dir> <direct name>
set -eu
udid=$1
bundle=$2
out=$3
direct=$4
port=8446
name=tunnel.tyba-proof.example
log=$out/proof-tunnel.log
served=$out/proof-tunnel.server
peered=$out/proof-tunnel.peer
. "$(dirname "$0")/media.sh"

work=$(mktemp -d)
data=$(xcrun simctl get_app_container "$udid" "$bundle" data)
config=$data/tmp/proof.conf
# why: a built program, since stopping `go run` leaves the one it started running
(cd "$(dirname "$0")/../../iosApp/tunnel" && GOTOOLCHAIN=auto go build -o "$work/peer" ./peer)
serve_media "$udid" "$port" "$work/video" "$work/audio" "$served" "DNS:localhost,DNS:$name,DNS:$direct"
"$work/peer" "$port" "$config" > "$peered" 2>&1 &
peer=$!
trap 'kill "$server" "$peer" 2>/dev/null || true' EXIT
sleep 2
grep -q '^peer: ready' "$peered"

xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
: > "$log"
launched=$(xcrun simctl launch --stdout="$log" --stderr="$out/proof-tunnel.err" "$udid" "$bundle" \
    -proof-tunnel "$config" "https://$name:$port" "https://$direct:$port")
echo "$launched"
tries=0
cut=
until grep -q '^proof: done' "$log" || [ "$tries" -ge 150 ]; do
    tries=$((tries + 1))
    # why: a simulator's app is a process of the Mac, and one that ended by itself says nothing more
    kill -0 "${launched##*: }" 2>/dev/null || break
    if [ -z "$cut" ] && grep -q '^proof: cut' "$log"; then
        kill "$peer"
        cut=1
    fi
    sleep 2
done
xcrun simctl io "$udid" screenshot "$out/proof-tunnel.png" || true
grep '^proof: ' "$log" || true
missing=
for part in up request playback download resume restart closed off; do
    grep -q "^proof: passed=$part\$" "$log" || missing="$missing $part"
done
grep -q '^peer: connection' "$peered" || missing="$missing through-the-tunnel"
# why: the request after the tunnel is off shows that this log would hold one that leaked
grep -q 'video.mp4?after' "$served" || missing="$missing served-directly"
if grep -q 'video.mp4?leak' "$served"; then missing="$missing LEAKED"; fi
if [ -z "$missing" ] && ! grep -q '^tyba: uncaught' "$log"; then
    echo "tunnel-proof.sh: the start, the traffic, the playback, the download, the reopened sockets, the restart and the closed tunnel passed"
else
    echo "tunnel-proof.sh: FAILED:$missing; the last lines of both servers and the app:" >&2
    tail -n 60 "$peered" "$served" "$log" "$out/proof-tunnel.err" >&2 || true
    exit 1
fi
