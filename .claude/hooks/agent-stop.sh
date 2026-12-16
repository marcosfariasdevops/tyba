#!/bin/sh
# Stop hook for the agent roles in .claude/agents (Claude Code runs a subagent's Stop hook as SubagentStop):
# sh .claude/hooks/agent-stop.sh read-only|reviewer|test-writer|implementer
# Reads the event as JSON on stdin and sends the agent back once (exit 2, reason on stderr) when it stops without its deliverable:
# - reviewer: a review posted with gh pr review
# - test-writer, implementer: a CI run read with scripts/dev/ci.sh
# why: a second stop (stop_hook_active) always passes, so an agent that has a reason to stop early (a wrong head, a missing interface)
# says so in its report instead of looping; a transcript it cannot read lets the agent stop, since this is a reminder, not a guard
set -eu
role=$1
input=$(cat)
[ "$(printf '%s' "$input" | jq -r '.stop_hook_active // false')" = false ] || exit 0
transcript=$(printf '%s' "$input" | jq -r '.agent_transcript_path // ""')
[ -r "$transcript" ] || exit 0

case $role in
    reviewer) need='gh +pr +review +[0-9]+'; what='post the review with gh pr review (its first line the verdict)' ;;
    test-writer | implementer) need="sh +([^ '\"]*/)?scripts/dev/ci\\.sh( |\$|\`)"; what='push and read the CI run with sh scripts/dev/ci.sh <n>' ;;
    *) exit 0 ;;
esac

# why: the command of a Bash call or the code of a script tool (REPL), not text a tool writes or searches for; the command must start a
# command (line start, after ; & | ( or a backtick), so a search whose pattern quotes it does not
jq -r 'select(.type == "assistant") | .message.content[]? | select(.type == "tool_use") | .input | (.command, .code) | strings' "$transcript" 2>/dev/null |
    grep -qE "(^|[;&|(\`]) *$need" && exit 0
echo "$role: you stopped before your deliverable: $what. If you cannot, stop again and say why in your report." >&2
exit 2
