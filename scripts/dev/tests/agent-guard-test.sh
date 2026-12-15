#!/bin/sh
# why: the agent roles rely on this hook for what they must not run (#1047): it splits a command only on operators outside quotes,
# checks what a command substitution, a subshell or a process substitution runs, and lets the reviewer read its tier
# Usage: sh scripts/dev/tests/agent-guard-test.sh
. "$(dirname "$0")/lib.sh"
hook=$(cd "$scripts/.." && pwd)/.claude/hooks/agent-guard.sh

# run <role> <command>: the hook allows the Bash call
run() { jq -n --arg c "$2" '{tool_name: "Bash", tool_input: {command: $c}}' | sh "$hook" "$1" 2>/dev/null; }

for c in 'rg -n "a|b" src' "grep -E 'x;y' f" "gh pr view 1 --json files --jq '.files[] | .path'" 'git -C /x log --oneline' \
    'cd /x && git diff dev...HEAD | head' 'sh scripts/dev/review-tier.sh --pr 12' 'f=$(mktemp --suffix=.md)' \
    "rg -e 'a&&b' -e \"c||d\" ." 'echo "a\"|b"'; do
    expect "reviewer allows: $c" run reviewer "$c"
done
for c in 'rg "a" ; rm x' 'echo "$(rm -rf x)"' 'echo $(rm x)' 'echo `rm x`' 'cat <(rm x)' '(rm x)' 'echo "a" && rm x' \
    'rm "a|b"' "rg 'a' | sh" 'git -C /x commit -m y' 'git -C /x -c core.pager=rm log' 'sh scripts/dev/finish.sh 1' \
    "sh -c 'rm x'" 'sh ./x/scripts/dev/review-tier.sh --pr 1' 'X=1 rm x' 'GIT_EXTERNAL_DIFF=rm git diff' 'echo "$(echo "a" ; rm x)"' \
    'echo "a\\"; rm x' "echo 'a'\"b\"; rm x" 'gh pr review 1 --approve' 'sed -i s/a/b/ f'; do
    expect "reviewer blocks: $c" ! run reviewer "$c"
done
for c in 'rg -n "a|b" src' 'git -C /x log --oneline' "awk '{ print \$1 }' f"; do
    expect "read-only allows: $c" run read-only "$c"
done
for c in 'sh scripts/dev/review-tier.sh --pr 12' 'f=$(mktemp)' 'echo "$(ls)"' 'gh pr view 1'; do
    expect "read-only blocks: $c" ! run read-only "$c"
done

finish_tests
