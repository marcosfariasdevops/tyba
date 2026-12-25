#!/bin/sh
# Proves on a booted simulator that the installed debug app seals its secrets under a key the Keychain kept from an earlier run, that it installs
# a signed extension from the official repo and searches with it through its loopback proxy, that a changed signature is refused, and that an
# address only names lead to (this machine's own and its loopback) is never connected to, by a web view either (docs/extensions.md, ADR 0003,
# ADR 0004, ADR 0023). The app prints each part (iosApp's ExtensionProof.kt); the log and a screenshot are left in <out dir>. A part that fails does not stop the others: each
# is reported, and the script fails at the end.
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
connections=$out/proof-extension.server
failures=0

miss() {
    echo "extension-proof.sh: FAILED: $1" >&2
    failures=$((failures + 1))
}

reached() {
    grep -c '^connected' "$connections" || true
}

# why: it counts who connects; the app must never be among them, whatever it would say to a certificate
python3 -u - "$port" > "$connections" <<'PY' &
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
before=$(reached)
[ "$before" -eq 2 ] || miss "the two names do not lead to this machine ($before of 2 reached it), so their refusal proves nothing"

xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
launched=$(xcrun simctl launch --stdout="$log" --stderr="$out/proof-extension.err" "$udid" "$bundle" \
    -proof-extension gutenberg,internet-archive,wikisource -proof-refused "https://$loopback:$port/,https://$private:$port/")
echo "$launched"
tries=0
until grep -q '^proof: done' "$log"; do
    tries=$((tries + 1))
    if [ "$tries" -ge 120 ]; then
        miss "the app did not finish"
        break
    fi
    # why: a simulator's app is a process of the Mac
    if ! kill -0 "${launched##*: }" 2>/dev/null; then
        miss "the app ended by itself"
        break
    fi
    sleep 2
done
xcrun simctl io "$udid" screenshot "$out/proof-extension.png" || true

grep '^proof: ' "$log" | grep -v '^proof: identity=' || true
for part in identity secrets signature search refusals web-view; do
    grep -q "^proof: passed=$part\$" "$log" || miss "$part"
done
! grep -q '^tyba: uncaught' "$log" || miss "an error nobody caught"
after=$(reached)
[ "$after" -eq "$before" ] || miss "the app connected to a local address"

# why: the app wrote this certificate by itself, so another reader has to take it and find its own signature right
certificate=$out/proof-identity.crt
if sed -n 's/^proof: identity=[^ ]* certificate=//p' "$log" | openssl base64 -d -A | openssl x509 -inform DER -out "$certificate"; then
    openssl x509 -in "$certificate" -noout -subject -dates
    openssl verify -check_ss_sig -CAfile "$certificate" "$certificate" || miss "the identity's certificate does not verify"
else
    miss "the app printed no certificate OpenSSL reads"
fi

if [ "$failures" -gt 0 ]; then
    echo "extension-proof.sh: $failures failed; the app's last lines:" >&2
    tail -n 60 "$log" "$out/proof-extension.err" >&2 || true
    exit 1
fi
echo "extension-proof.sh: sealed its secrets, installed, searched through the proxy, opened a page in a web view and refused the local addresses"
