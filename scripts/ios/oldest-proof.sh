#!/bin/sh
# Proves on the oldest iOS the image has an iPhone simulator of that the debug app starts and passes extension-proof.sh and accounts-proof.sh: what
# rests most on parts of the system that change with its version (the Keychain, WebKit, the sign-in window). The rest is proved on the newest
# iOS alone (ios.yml). Boots that simulator, installs the app, and leaves the logs and screenshots in <out dir>/oldest. Passes with nothing
# done where the image has one iOS. Needs what the two scripts need, and jq.
# Usage: sh scripts/ios/oldest-proof.sh <Tyba.app> <bundle id> <out dir> <loopback name> <private name>
set -eu
app=$1
bundle=$2
out=$3/oldest
loopback=$4
private=$5
here=$(dirname "$0")
failures=0

miss() {
    echo "oldest-proof.sh: FAILED: $1" >&2
    failures=$((failures + 1))
}

# <first or last>: the id and the version of that iPhone in the order of their iOS
iphone() {
    xcrun simctl list devices available -j | jq -r '[.devices | to_entries[] | select(.key | test("SimRuntime.iOS-")) | .key as $os
        | .value[] | select(.name | startswith("iPhone")) | {udid, os: ($os | [scan("[0-9]+") | tonumber])}] | sort_by(.os) | '"$1"' | "\(.udid) \(.os | join("."))"'
}

oldest=$(iphone first)
newest=$(iphone last)
udid=${oldest%% *}
version=${oldest#* }
if [ "$version" = "${newest#* }" ]; then
    echo "oldest-proof.sh: iOS $version is the only one on this image, and the other steps ran on it"
    exit 0
fi
echo "oldest-proof.sh: iOS $version"
mkdir -p "$out"
# why: the runner has memory for one simulator at a time
xcrun simctl shutdown all
xcrun simctl boot "$udid"
xcrun simctl bootstatus "$udid"
xcrun simctl install "$udid" "$app"

# why: also the start that seals the secrets extension-proof.sh opens
launched=$(xcrun simctl launch --stdout="$out/stdout.log" --stderr="$out/stderr.log" "$udid" "$bundle")
echo "$launched"
sleep 45
xcrun simctl io "$udid" screenshot "$out/screenshot.png" || true
# why: a simulator's app is a process of the Mac
kill -0 "${launched##*: }" 2>/dev/null || miss "the app ended by itself"
if grep -n -A 12 '^tyba: uncaught' "$out/stdout.log"; then miss "an error nobody caught"; fi

sh "$here/extension-proof.sh" "$udid" "$bundle" "$out" "$loopback" "$private" || miss "the extension"
sh "$here/accounts-proof.sh" "$udid" "$bundle" "$out" || miss "the accounts"
xcrun simctl shutdown "$udid"
[ "$failures" -eq 0 ] || exit 1
echo "oldest-proof.sh: the start, the extension and the accounts passed on iOS $version"
