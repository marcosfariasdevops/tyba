#!/bin/sh
# Proves on a booted simulator that the installed debug app opens a backup with a password made by another implementation, and its own
# (iosApp's AccountsProof.kt). Its log and a screenshot stay in <out dir>. Needs macOS with Xcode.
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
# why: a debug binary derives each key many times slower than the release build
until grep -q '^proof: done' "$log" || [ "$tries" -ge 300 ]; do
    tries=$((tries + 1))
    # why: a simulator's app is a process of the Mac, and one that ended by itself says nothing more
    kill -0 "${launched##*: }" 2>/dev/null || break
    sleep 2
done
xcrun simctl io "$udid" screenshot "$out/proof-accounts.png" || true
grep '^proof: ' "$log" || true
if grep -q '^proof: passed=backup$' "$log" && ! grep -q '^tyba: uncaught' "$log"; then
    echo "accounts-proof.sh: the backups with a password passed"
else
    echo "accounts-proof.sh: FAILED; the app's last lines:" >&2
    tail -n 60 "$log" "$out/proof-accounts.err" >&2 || true
    exit 1
fi
