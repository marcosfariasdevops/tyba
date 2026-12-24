#!/bin/sh
# Proves on a booted simulator that the installed debug app installs a signed extension from the official repo and searches with it through its
# loopback proxy, that a changed signature is refused, and that an address only names lead to (this machine's own and its loopback) is never
# connected to (docs/extensions.md, ADR 0004). The app prints each step (iosApp's ExtensionProof.kt); the log and a screenshot are left in <out dir>.
# <loopback name> and <private name> are names this machine resolves to 127.0.0.1 and to its own private address, as ios.yml adds to /etc/hosts:
# the filter lets a name such as localhost through by design, so only a name that looks public proves it.
# Needs macOS with Xcode, curl, openssl and python3.
# Usage: sh scripts/ios/extension-proof.sh <simulator udid> <bundle id> <out dir> <loopback name> <private name>
set -eu
udid=$1
bundle=$2
out=$3
loopback=$4
private=$5
port=8444
log=$out/proof-extension.log

fail() {
    echo "extension-proof.sh: $1; the app's last lines:" >&2
    tail -n 60 "$log" "$out/proof-extension.err" >&2 || true
    xcrun simctl io "$udid" screenshot "$out/proof-extension.png" || true
    exit 1
}

# why: it counts who connects; the app must never be among them, whatever it would say to a certificate
python3 -u - "$port" > "$out/proof-extension.server" <<'PY' &
import socket, sys
listener = socket.create_server(("0.0.0.0", int(sys.argv[1])))
while True:
    peer, _ = listener.accept()
    print("connected")
    peer.close()
PY
server=$!
trap 'kill "$server" 2>/dev/null || true' EXIT
: > "$log"
: > "$out/proof-extension.err"
sleep 2
# why: a name that leads nowhere would be refused too, and prove nothing
for name in "$loopback" "$private"; do
    curl -sk --noproxy '*' --max-time 10 "https://$name:$port/" || true
done
reached=$(grep -c '^connected' "$out/proof-extension.server" || true)
[ "$reached" -eq 2 ] || fail "the two names do not lead to this machine ($reached of 2 reached it)"

xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
xcrun simctl launch --stdout="$log" --stderr="$out/proof-extension.err" "$udid" "$bundle" \
    -proof-extension gutenberg,internet-archive,wikisource -proof-refused "https://$loopback:$port/,https://$private:$port/"
tries=0
until grep -qE '^proof: (done|failed)' "$log"; do
    tries=$((tries + 1))
    [ "$tries" -lt 120 ] || fail "it did not finish"
    ! grep -q '^tyba: uncaught' "$log" || fail "an error nobody caught"
    sleep 2
done
grep '^proof: ' "$log" | grep -v '^proof: identity='
grep -q '^proof: done' "$log" || fail "a step failed"
[ "$(grep -c '^connected' "$out/proof-extension.server")" -eq 2 ] || fail "the app connected to a local address"

# why: the app wrote this certificate by itself, so another reader has to take it and find its own signature right
sed -n 's/^proof: identity=[^ ]* certificate=//p' "$log" | openssl base64 -d -A | openssl x509 -inform DER -out "$out/proof-identity.crt"
openssl x509 -in "$out/proof-identity.crt" -noout -subject -dates
openssl verify -check_ss_sig -CAfile "$out/proof-identity.crt" "$out/proof-identity.crt" || fail "the identity's certificate does not verify"
xcrun simctl io "$udid" screenshot "$out/proof-extension.png"
echo "extension-proof.sh: installed, searched through the proxy and refused the local addresses"
