#!/bin/sh
# why: a role agent that stops before its deliverable (the reviewer's posted review, the TDD roles' CI run) leaves the session with
# nothing to act on (#1185). The Stop hook in its agent file, which Claude Code runs as SubagentStop, sends it back once
# Usage: sh scripts/dev/tests/agent-stop-test.sh
. "$(dirname "$0")/lib.sh"
top=$(cd "$scripts/.." && pwd)
hook=$top/.claude/hooks/agent-stop.sh

# transcript <file> <command...>: an agent transcript whose Bash calls ran each command
transcript() {
    f=$1; shift
    : > "$f"
    for c; do
        jq -nc --arg c "$c" '{type: "assistant", message: {content: [{type: "tool_use", name: "Bash", input: {command: $c}}]}}' >> "$f"
    done
}
# stops <role> <transcript> [<stop_hook_active>]: the hook lets the agent stop (exit 0)
stops() { jq -n --arg t "$2" --argjson a "${3:-false}" '{agent_transcript_path: $t, stop_hook_active: $a}' | sh "$hook" "$1" 2>/dev/null; }
# held <role> <transcript>: the hook sends the agent back with exit 2, the code Claude Code reads as "keep going"
held() { stops "$@" && code=0 || code=$?; [ "$code" = 2 ]; }

t=$tmp/t.jsonl
transcript "$t" 'git diff origin/dev...HEAD' 'gh pr review 12 --comment --body-file /tmp/tmp.x.md'
expect "reviewer stops after posting its review" stops reviewer "$t"
transcript "$t" 'git diff origin/dev...HEAD'
expect "reviewer is sent back without a posted review" held reviewer "$t"
expect "reviewer stops on the second try" stops reviewer "$t" true

transcript "$t" 'git push' 'sh scripts/dev/ci.sh 12'
expect "test-writer stops after reading CI" stops test-writer "$t"
expect "implementer stops after reading CI" stops implementer "$t"
transcript "$t" 'git push'
expect "test-writer is sent back without a CI run" held test-writer "$t"
expect "implementer is sent back without a CI run" held implementer "$t"

jq -nc '{type: "assistant", message: {content: [{type: "tool_use", name: "REPL", input: {code: "await $`sh scripts/dev/ci.sh 12`"}}]}}' > "$t"
expect "a command run from another tool counts" stops implementer "$t"

transcript "$t" "rg -F 'gh pr review' .agents" "grep -n 'scripts/dev/ci.sh 12' AGENTS.md"
expect "reviewer is sent back after only searching for the command" held reviewer "$t"
expect "implementer is sent back after only searching for the command" held implementer "$t"
jq -nc '{type: "assistant", message: {content: [{type: "tool_use", name: "Write", input: {file_path: "/tmp/r.md", content: "gh pr review 12 --comment"}}]}}' > "$t"
expect "text written to a file does not count as a run" held reviewer "$t"
transcript "$t" 'cd /x && sh /x/scripts/dev/ci.sh --full-log 12'
expect "a CI run after cd counts" stops test-writer "$t"

transcript "$t" 'ls'
expect "read-only role always stops" stops read-only "$t"
expect "missing transcript lets the agent stop" stops reviewer "$tmp/none.jsonl"

finish_tests
