#!/bin/sh
# Proves on a booted simulator that the installed debug app's device sync works over its own TLS sockets (docs/sync.md, ADR 0007): the app
# takes a link that another app opens; finds a device the Mac announces with Bonjour, loses it when it goes, and announces itself; two
# identities in the app exchange bytes, time out and close as the other platforms' sockets do; the app dials Java's TLS, which Android and the
# desktop use, and takes a connection from it; a client with no certificate, an expired one, one that another key signed, or with TLS 1.2 alone is refused; and two device sync services pair
# and pass a setting each way, and one carries the other's requests to a public server while its relay is on, and to nothing else.
# Last, sync closes some seconds after another app takes the screen and listens again when this one is back. The app prints each part (iosApp's SyncProof.kt); the log and a screenshot are left in <out dir>.
# Needs macOS with Xcode, a JDK, openssl, python3 and the internet.
# Usage: sh scripts/ios/sync-proof.sh <simulator udid> <bundle id> <out dir>
set -eu
udid=$1
bundle=$2
out=$3
silent=8445
java_port=8446
log=$out/proof-sync.log
peer=$(cd "$(dirname "$0")" && pwd)/SyncPeer.java
failures=0

miss() {
    echo "sync-proof.sh: FAILED: $1" >&2
    failures=$((failures + 1))
}

# <pattern> <seconds>: waits for a line of the app
await() {
    tries=0
    until grep -q "$1" "$log"; do
        tries=$((tries + 1))
        [ "$tries" -lt "$2" ] || return 1
        # why: a simulator's app is a process of the Mac
        kill -0 "${launched##*: }" 2>/dev/null || return 1
        sleep 1
    done
}

keys=$(mktemp -d)
keytool -genkeypair -alias device -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA -dname CN=tyba -validity 2 \
    -storetype PKCS12 -keystore "$keys/device.p12" -storepass tyba-proof 2>/dev/null
openssl req -x509 -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -days 2 -subj /CN=tyba -sha256 \
    -keyout "$keys/key" -out "$keys/cert" 2>/dev/null
# why: openssl makes no certificate of the past
keytool -genkeypair -alias device -keyalg EC -groupname secp256r1 -sigalg SHA256withECDSA -dname CN=tyba -startdate -9d -validity 2 \
    -storetype PKCS12 -keystore "$keys/expired.p12" -storepass tyba-proof 2>/dev/null
openssl pkcs12 -in "$keys/expired.p12" -passin pass:tyba-proof -nodes -out "$keys/expired" 2>/dev/null
openssl req -new -newkey ec -pkeyopt ec_paramgen_curve:prime256v1 -nodes -subj /CN=tyba -keyout "$keys/other-key" -out "$keys/request" 2>/dev/null
openssl x509 -req -in "$keys/request" -CA "$keys/cert" -CAkey "$keys/key" -set_serial 2 -days 2 -sha256 -out "$keys/other" 2>/dev/null

python3 -u - "$silent" <<'PY' &
import socket, sys
listener = socket.create_server(("127.0.0.1", int(sys.argv[1])))
held = []
while True:
    held.append(listener.accept())
PY
server=$!
java "$peer" serve "$java_port" "$keys/device.p12" > "$out/proof-sync.java" 2>&1 &
served=$!
dns-sd -P proof-mac _tyba._tcp local 49877 proof-mac.local 192.0.2.7 id=proof-mac 'name=Mac proof' > "$out/proof-sync.announced" 2>&1 &
announced=$!
dns-sd -L tyba-proof-ios _tyba._tcp local > "$out/proof-sync.seen" 2>&1 &
seen=$!
trap 'kill "$server" "$served" "$announced" "$seen" 2>/dev/null || true' EXIT
tries=0
until grep -q '^listening' "$out/proof-sync.java"; do
    tries=$((tries + 1))
    [ "$tries" -lt 30 ] || { cat "$out/proof-sync.java" >&2; echo "sync-proof.sh: Java does not listen" >&2; exit 1; }
    sleep 1
done

: > "$log"
# why: iOS asks before a link opens an app, and nobody is there to answer
xcrun simctl spawn "$udid" defaults write com.apple.launchservices.schemeapproval 'com.apple.CoreSimulator.CoreSimulatorBridge-->tyba' "$bundle"
xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
launched=$(xcrun simctl launch --stdout="$log" --stderr="$out/proof-sync.err" "$udid" "$bundle" -proof-sync "$silent" "$java_port")
echo "$launched"

if await '^proof: waiting for links' 60; then
    xcrun simctl openurl "$udid" 'tyba://pair?proof=1'
    xcrun simctl openurl "$udid" 'tyba://watch?proof=2'
fi

if await '^proof: found the announced device' 90; then
    tries=0
    until grep -q 'id=proof-ios' "$out/proof-sync.seen" || [ "$tries" -ge 20 ]; do
        tries=$((tries + 1))
        sleep 1
    done
    grep -q ':49876 ' "$out/proof-sync.seen" && grep 'id=proof-ios' "$out/proof-sync.seen" | grep -q 'name=iOS' || miss "the Mac does not see what the app announces"
fi
kill "$announced" 2>/dev/null || true

if await '^proof: listening=' 240; then
    port=$(sed -n 's/^proof: listening=//p' "$log")
    java "$peer" dial "$port" "$keys/device.p12" | tee "$out/proof-sync.dial" || true
    grep -q '^ios took it' "$out/proof-sync.dial" || miss "the app did not answer Java"
    if await '^proof: java served' 30; then
        # why: the app says whether each got in; what OpenSSL thinks of its own side does not matter
        openssl s_client -tls1_3 -connect "127.0.0.1:$port" < /dev/null > "$out/proof-sync.bare" 2>&1 || true
        openssl s_client -tls1_3 -cert "$keys/expired" -key "$keys/expired" -connect "127.0.0.1:$port" < /dev/null > "$out/proof-sync.expired" 2>&1 || true
        openssl s_client -tls1_3 -cert "$keys/other" -key "$keys/other-key" -connect "127.0.0.1:$port" < /dev/null > "$out/proof-sync.other" 2>&1 || true
        openssl s_client -tls1_2 -cert "$keys/cert" -key "$keys/key" -connect "127.0.0.1:$port" < /dev/null > "$out/proof-sync.old" 2>&1 || true
    fi
fi
if await '^proof: listening until it leaves' 30; then
    xcrun simctl launch "$udid" com.apple.Preferences
    await '^proof: closed off the screen' 90 || miss "sync did not close off the screen"
    xcrun simctl launch "$udid" "$bundle"
fi
await '^proof: done' 60 || miss "the app did not finish"
xcrun simctl io "$udid" screenshot "$out/proof-sync.png" || true

grep '^proof: ' "$log" || true
cat "$out/proof-sync.java"
for part in links discovery sockets limits probe dial-java relay pairing java-dials off-screen; do
    grep -q "^proof: passed=$part\$" "$log" || miss "$part"
done
! grep -q '^tyba: uncaught' "$log" || miss "an error nobody caught"

if [ "$failures" -gt 0 ]; then
    echo "sync-proof.sh: $failures failed; the app's last lines:" >&2
    tail -n 60 "$log" "$out/proof-sync.err" >&2 || true
    exit 1
fi
echo "sync-proof.sh: the links, the sockets, Java both ways, the refusals, the pairing, the relay and leaving the screen passed"
