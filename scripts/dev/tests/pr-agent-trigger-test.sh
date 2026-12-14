#!/bin/sh
# Exercise the command parser against comments without invoking the model provider.
set -eu
cd "$(dirname "$0")/../../.."
workflow=.github/workflows/pr-agent.yml
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

awk '/^        id: requested$/ { requested=1; next }
     requested && /^        run: \|$/ { script=1; next }
     script && /^          / { print substr($0, 11); next }
     script && NF { exit }' "$workflow" > "$tmp/requested"
test -s "$tmp/requested"
grep -Fq 'github.event.issue.pull_request' "$workflow"
grep -Fq "github.event.sender.type != 'Bot'" "$workflow"
grep -Fq '["OWNER","MEMBER","COLLABORATOR"]' "$workflow"

expect() {
    : > "$tmp/output"
    COMMENT="$2" GITHUB_OUTPUT="$tmp/output" bash -e -o pipefail "$tmp/requested"
    [ "$(cat "$tmp/output")" = "$1" ]
}

expect run=true '/review'
expect run=true '  /improve'
expect run=true '/describe details'
expect run=true '/ask
How does this work?'
expect '' 'What does /review do?'
expect '' '/reviewed'
expect '' '/unknown'
