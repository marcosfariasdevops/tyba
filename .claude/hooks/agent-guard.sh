#!/bin/sh
# PreToolUse hook for the agent roles in .claude/agents: sh .claude/hooks/agent-guard.sh read-only|reviewer|test-writer|implementer
# Reads the tool call as JSON on stdin and denies it (exit 2, reason on stderr) when the role must not make it:
# - read-only: no edits; Bash only through read-only commands, without redirections into files
# - reviewer: read-only, plus command substitution, mktemp, sh scripts/dev/review-tier.sh, files written outside the repository, and gh to read the pull request, its issue and CI and to post
#   one comment review
# - test-writer: never sees implementation (src/<target>Main, src/main), only tests and the testing module
# - implementer: never sees tests (src/<target>Test, src/test, *Test.kt, testing/)
set -euf
role=$1
input=$(cat)
tool=$(printf '%s' "$input" | jq -r '.tool_name // ""')
path=$(printf '%s' "$input" | jq -r '.tool_input.file_path // .tool_input.notebook_path // .tool_input.path // ""')
pattern=$(printf '%s' "$input" | jq -r '.tool_input.pattern // .tool_input.glob // ""')
command=$(printf '%s' "$input" | jq -r '.tool_input.command // ""')
root=$(git rev-parse --show-toplevel 2>/dev/null || pwd)

deny() { echo "$role: $1" >&2; exit 2; }

is_test() { printf '%s' "$1" | grep -Eq '(^|/)src/[A-Za-z]*[Tt]est/|(^|/)src/test/|Test\.kt$|(^|/)testing/'; }
is_code() { printf '%s' "$1" | grep -Eq '(^|/)src/[A-Za-z]*Main/|(^|/)src/main/'; }

# split_commands <command>: one line per simple command. It splits on ; | & ( ) and newlines outside quotes, and starts a new line
# at each $( and backtick, inside double quotes too, so what a substitution, a subshell or a process substitution runs is checked
# like any other command; an operator inside quotes (an rg pattern, a --jq filter) stays part of its word
split_commands() {
  printf '%s' "$1" | awk '
    BEGIN { RS = "\001" }
    {
      s = $0; n = length(s); top = 1; st[1] = "C"; out = ""
      for (i = 1; i <= n; i++) {
        c = substr(s, i, 1); nx = substr(s, i + 1, 1); cur = st[top]
        if (cur == "S") { if (c == "\047") top--; out = out c; continue }
        if (c == "\\") { out = out c nx; i++; continue }
        if (cur == "D") {
          if (c == "\"") { top--; out = out c }
          else if (c == "$" && nx == "(") { st[++top] = "C"; out = out "\n"; i++ }
          else if (c == "`") { st[++top] = "K"; out = out "\n" }
          else out = out c
          continue
        }
        if (c == "\047") { st[++top] = "S"; out = out c }
        else if (c == "\"") { st[++top] = "D"; out = out c }
        else if (c == "`") { if (cur == "K") top--; else st[++top] = "K"; out = out "\n" }
        else if (c == "(") { st[++top] = "C"; out = out "\n" }
        else if (c == ")") { if (top > 1 && cur == "C") top--; out = out "\n" }
        else if (c == "&" && (substr(s, i - 1, 1) == ">" || substr(s, i - 1, 1) == "<")) out = out c
        else if (c == ";" || c == "|" || c == "&" || c == "\n") out = out "\n"
        else out = out c
      }
      print out
    }'
}

read_only_bash() {
  [ "$role" = reviewer ] || ! printf '%s' "$1" | grep -q '\$(\|`' || deny "no command substitution"
  printf '%s' "$1" | grep -Eq '(^|[^0-9&])>[^&]|>>' && ! printf '%s' "$1" | grep -Eq '^[^>]*(2>/dev/null|>/dev/null|2>&1)[^>]*$' &&
    deny "no redirection into files"
  split_commands "$1" | while IFS= read -r part; do
    set -- $part
    [ $# -gt 0 ] || continue
    case $1 in
      [A-Za-z_]*=*) [ $# -eq 1 ] || deny "no variable assignment before a command: $1" ;;
      find) case " $* " in *" -delete"* | *" -exec"* | *" -execdir"* | *" -ok"*) deny "find may only list" ;; esac ;;
      ls | cat | head | tail | wc | rg | grep | sort | uniq | cut | tr | awk | jq | file | stat | pwd | echo | printf | diff | realpath | dirname | basename | true) ;;
      sed) case " $* " in *" -i"*) deny "sed -i edits files" ;; esac ;;
      git)
        sub=${2:-}
        [ "$sub" != -C ] || sub=${4:-}
        case $sub in log | show | diff | grep | status | blame | rev-parse | ls-files | branch | merge-base | describe) ;; *) deny "git $sub is not read-only" ;; esac ;;
      sh)
        [ "$role" = reviewer ] && { [ "${2:-}" = scripts/dev/review-tier.sh ] || [ "${2:-}" = "$root/scripts/dev/review-tier.sh" ]; } ||
          deny "sh runs only scripts/dev/review-tier.sh, for the reviewer" ;;
      cd) ;;
      mktemp) [ "$role" = reviewer ] || deny "$1 is not read-only" ;;
      gh)
        [ "$role" = reviewer ] || deny "gh is not read-only"
        case "${2:-} ${3:-}" in
          "pr view" | "pr diff" | "pr checks" | "issue view" | "run view" | "run list") ;;
          "pr review") case " $* " in *" --approve"* | *" -a "* | *" --request-changes"* | *" -r "*) deny "post a --comment review only" ;; *" --comment "* | *" -c "*) ;; *) deny "post the review with gh pr review <n> --comment" ;; esac ;;
          *) deny "gh ${2:-} ${3:-} is not allowed: read the pull request, its issue and CI, and post one comment review" ;;
        esac ;;
      *) deny "$1 is not on the read-only list (ls, cat, head, tail, wc, rg, grep, find, sed, awk, jq, git log/show/diff/grep/status/blame)" ;;
    esac
  done || exit 2
}

case $role in
  read-only | reviewer)
    case $tool in
      Bash) read_only_bash "$command" ;;
      Write)
        [ "$role" = reviewer ] || deny "no edits"
        case $(realpath -m "$path") in "$root"/*) deny "write the review outside the repository (mktemp)" ;; esac ;;
      Edit | MultiEdit | NotebookEdit) deny "no edits" ;;
    esac ;;
  test-writer)
    for p in "$path" "$pattern"; do [ -n "$p" ] && is_code "$p" && ! is_test "$p" && deny "implementation files are hidden: $p"; done
    if [ "$tool" = Bash ]; then
      printf '%s' "$command" | grep -Eq 'src/[A-Za-z]*Main|src/main' && deny "implementation files are hidden"
    fi ;;
  implementer)
    for p in "$path" "$pattern"; do [ -n "$p" ] && is_test "$p" && deny "test files are hidden: $p"; done
    if [ "$tool" = Bash ]; then
      printf '%s' "$command" | grep -Eq 'src/[A-Za-z]*Test|src/test|Test\.kt|testing/' && deny "test files are hidden"
    fi ;;
  *) deny "unknown role" ;;
esac
exit 0
