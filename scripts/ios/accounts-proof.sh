#!/bin/sh
# Proves on a booted simulator that the installed debug app opens a backup with a password made by another implementation, and its own, and
# that a tracker's sign-in comes back to it on both loopback addresses and closes its window (iosApp's AccountsProof.kt). Its log and a screenshot stay in <out dir>. Needs macOS with Xcode and curl.
# Usage: sh scripts/ios/accounts-proof.sh <simulator udid> <bundle id> <out dir>
set -eu
udid=$1
bundle=$2
out=$3
log=$out/proof-accounts.log

xcrun simctl terminate "$udid" "$bundle" 2>/dev/null || true
: > "$log"
launched=$(xcrun simctl launch --stdout="$log" --stderr="$out/proof-accounts.err" "$udid" "$bundle" -proof-accounts)
echo "$launched"
tries=0
asked=
# why: a debug binary derives each key many times slower than the release build
until grep -q '^proof: done' "$log" || [ "$tries" -ge 300 ]; do
    tries=$((tries + 1))
    # why: a simulator's app is a process of the Mac, and one that ended by itself says nothing more
    kill -0 "${launched##*: }" 2>/dev/null || break
    port=$(sed -n 's/^proof: sign-in port=//p' "$log")
    if [ -z "$asked" ] && [ -n "$port" ]; then
        # why: a browser tries both addresses for localhost, and a simulator's app listens on the Mac's own
        for address in 127.0.0.1 '[::1]'; do
            if curl -sg --noproxy '*' --max-time 10 "http://$address:$port/callback" | grep -q location.hash; then
                asked="$asked $address"
            else
                echo "accounts-proof.sh: nobody answered for the sign-in on $address" >&2
            fi
        done
        # why: the answer ends the wait, so it comes after both; with none the app gives up by itself
        curl -sg --noproxy '*' --max-time 10 -o "$out/proof-accounts.html" "http://[::1]:$port/callback?code=proof" || true
        asked="$asked done"
    fi
    sleep 2
done
xcrun simctl io "$udid" screenshot "$out/proof-accounts.png" || true
grep '^proof: ' "$log" || true
missing=
for part in backup sign-in; do
    grep -q "^proof: passed=$part\$" "$log" || missing="$missing $part"
done
[ "$asked" = " 127.0.0.1 [::1] done" ] || missing="$missing both-addresses"
if [ -z "$missing" ] && ! grep -q '^tyba: uncaught' "$log"; then
    echo "accounts-proof.sh: the backups with a password and the sign-in passed"
else
    echo "accounts-proof.sh: FAILED:$missing; the app's last lines:" >&2
    tail -n 60 "$log" "$out/proof-accounts.err" >&2 || true
    exit 1
fi
