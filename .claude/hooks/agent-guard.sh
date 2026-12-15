#!/bin/sh
# PreToolUse hook for the agent roles in .claude/agents: sh .claude/hooks/agent-guard.sh read-only|reviewer|test-writer|implementer
# Reads the tool call as JSON on stdin and denies it (exit 2, reason on stderr) when the role must not make it:
# - read-only: no edits; Bash only through read-only commands, without redirections into files
# - reviewer: read-only, plus mktemp, sh <this checkout>/scripts/dev/review-tier.sh --pr <n>, writes in the temporary directory only, and gh
#   to read the pull request, its issue and CI and to post one comment review
# - test-writer: never sees implementation (src/<target>Main, src/main), only tests and the testing module
# - implementer: never sees tests (src/<target>Test, src/test, *Test.kt, testing/)
set -euf
role=$1
input=$(cat)
tool=$(printf '%s' "$input" | jq -r '.tool_name // ""')
path=$(printf '%s' "$input" | jq -r '.tool_input.file_path // .tool_input.notebook_path // .tool_input.path // ""')
pattern=$(printf '%s' "$input" | jq -r '.tool_input.pattern // .tool_input.glob // ""')
command=$(printf '%s' "$input" | jq -r '.tool_input.command // ""')
hookroot=$(cd "$(dirname "$0")/../.." && pwd)
blanks=$(printf ' \t\nx'); blanks=${blanks%x}

deny() { echo "$role: $1" >&2; exit 2; }

is_test() { printf '%s' "$1" | grep -Eq '(^|/)src/[A-Za-z]*[Tt]est/|(^|/)src/test/|Test\.kt$|(^|/)testing/'; }
is_code() { printf '%s' "$1" | grep -Eq '(^|/)src/[A-Za-z]*Main/|(^|/)src/main/'; }

# words <command>: each simple command on one line, its words separated by the unit separator (0x1f), quotes removed, exactly as bash
# will pass them. It exits 3 on anything outside single quotes that bash would expand or that it does not model, so no word can change
# after the check: $, a backtick, a backslash, braces, glob characters, ~, #, a parenthesis (a subshell, a process substitution,
# arithmetic), a here-document, >& to a file, a control character, an unclosed quote; and $, a backtick or a backslash inside double
# quotes. A newline inside quotes becomes a blank. An unquoted > or < is written as 0x1c or 0x1d, so a redirection is told apart from a
# quoted > in a pattern, and only unquoted digits right before it stay in its word. ; | & and newlines outside quotes end a command
words() {
  printf '%s' "$1" | awk '
    function endword() { if (inword) line = line (line == "" ? "" : "\037") word; word = ""; inword = 0; quoted = 0 }
    function endcmd() { endword(); if (line != "") out = out line "\n"; line = "" }
    { s = s (NR > 1 ? "\n" : "") $0 }
    END {
      n = length(s); q = ""
      for (i = 1; i <= n; i++) {
        c = substr(s, i, 1); nx = substr(s, i + 1, 1)
        if (c ~ /[\001-\010\013-\037\177]/) exit 3
        if (q == "S") { if (c == "\047") q = ""; else word = word (c == "\n" ? " " : c); continue }
        if (q == "D") {
          if (c == "\"") q = ""
          else if (c == "$" || c == "`" || c == "\\") exit 3
          else word = word (c == "\n" ? " " : c)
          continue
        }
        if (c == "\047") { q = "S"; inword = 1; quoted = 1; continue }
        if (c == "\"") { q = "D"; inword = 1; quoted = 1; continue }
        if (index("$`\\{}*?[]~#", c)) exit 3
        if (c == "<" && nx == "<") exit 3
        if (c == ">" && nx == "&" && substr(s, i + 2, 1) !~ /[0-9]/) exit 3
        # why: only unquoted digits right before > or < name a file descriptor; any other word before it is an argument of its own
        if ((c == ">" || c == "<") && inword && (quoted || word !~ /^[0-9]+$/)) endword()
        if (c == ">") { word = word "\034"; inword = 1; continue }
        if (c == "<") { word = word "\035"; inword = 1; continue }
        if (c == "&" && (substr(s, i - 1, 1) == ">" || substr(s, i - 1, 1) == "<")) { word = word c; inword = 1; continue }
        if (c == " " || c == "\t") { endword(); continue }
        if (c == "(" || c == ")") exit 3
        if (index(";|&\n", c)) { endcmd(); continue }
        word = word c; inword = 1
      }
      if (q != "") exit 3
      endcmd()
      printf "%s", out
    }'
}

# review_tier <path> <args...>: the path is scripts/dev/review-tier.sh of the checkout this hook lives in, by its absolute path (the
# reviewer writes only in the temporary directory, so it cannot change that file, and a relative path depends on a cd the hook cannot
# follow), and the arguments are --pr <n> only (other flags reach gh pr edit)
review_tier() {
  [ $# -eq 3 ] && [ "$2" = --pr ] && [ "$1" = "$hookroot/scripts/dev/review-tier.sh" ] || return 1
  case $3 in '' | *[!0-9]*) return 1 ;; esac
}

# check_command <word...>: one simple command, redirections already taken out
check_command() {
  case $1 in
    find) for w; do case $w in -delete | -exec | -execdir | -ok | -okdir | -fprint | -fprint0 | -fprintf | -fls) deny "find may only list" ;; esac; done ;;
    ls | cat | head | tail | wc | grep | cut | tr | jq | stat | pwd | echo | diff | realpath | dirname | basename | true | awk) ;;
    file) for w; do case $w in --c* | -C* | -[!-]*C*) deny "file -C writes a compiled magic file" ;; esac; done ;;
    uniq)
      for w; do [ "$w" != -- ] || deny "uniq -- would take a name like -x as its output file"; done
      [ "$(for w; do case $w in -?*) ;; *) echo ;; esac; done | wc -l)" -le 2 ] || deny "uniq writes its second file" ;;
    # why: GNU tools take any unique prefix of a long option and group short flags, so the checks match prefixes and clusters
    sort) for w; do case $w in --o* | --co* | -o* | -[!-]*o*) deny "sort -o and --compress-program write a file or run a command" ;; esac; done ;;
    rg) for w; do case $w in --pre | --pre=* | --hos*) deny "rg --pre and --hostname-bin run a command" ;; esac; done ;;
    printf) case ${2:-} in -v*) deny "printf -v assigns a variable" ;; esac ;;
    sed) for w; do case $w in --i* | -i* | -[!-]*i*) deny "sed -i edits files" ;; esac; done ;;
    git)
      shift
      if [ "${1:-}" = -C ]; then
        printf '%s' "${2:-}" | grep -Eq '^[A-Za-z0-9_./][A-Za-z0-9_./-]*$' || deny "git -C takes a plain directory"
        shift 2
      fi
      sub=${1:-}
      case $sub in log | show | diff | grep | status | blame | rev-parse | ls-files | branch | merge-base | describe) ;; *) deny "git $sub is not read-only" ;; esac
      for w; do case $w in --ou* | --op* | -O* | -[!-]*O* | --ext*) deny "git $w writes a file or runs a command" ;; esac; done
      if [ "$sub" = branch ]; then
        list=
        shift
        for w; do
          case $w in
            -l | --list) list=1 ;;
            -a | -r | -v | -vv | --all | --remotes | --show-current | --sort=* | --format=* | --contains=* | --merged=* | --no-merged=* | --points-at=* | --color=* | --no-color) ;;
            -*) deny "git branch may only list" ;;
            *) [ -n "$list" ] || deny "git branch <name> creates a branch: list with --list <pattern>" ;;
          esac
        done
      fi ;;
    cd) ;;
    mktemp)
      [ "$role" = reviewer ] || deny "$1 is not read-only"
      shift
      for w; do case $w in -d | --directory | -u | --dry-run | -q | --quiet | --suffix=*) ;; *) deny "mktemp takes only -d and --suffix, in the system temporary directory" ;; esac; done ;;
    sh)
      shift
      { [ "$role" = reviewer ] && review_tier "$@"; } || deny "sh runs only $hookroot/scripts/dev/review-tier.sh --pr <n>, by that absolute path, for the reviewer" ;;
    gh)
      [ "$role" = reviewer ] || deny "gh is not read-only"
      case "${2:-} ${3:-}" in
        "pr view" | "pr diff" | "pr checks" | "issue view" | "run view" | "run list") ;;
        "pr review")
          comment=
          for w; do
            case $w in
              --a* | --r* | --comment=*) deny "post a --comment review only" ;;
              --comment) comment=1 ;;
              --*) ;;
              -*a* | -*r*) deny "post a --comment review only" ;;
              -c) comment=1 ;;
            esac
          done
          [ -n "$comment" ] || deny "post the review with gh pr review <n> --comment" ;;
        *) deny "gh ${2:-} ${3:-} is not allowed: read the pull request, its issue and CI, and post one comment review" ;;
      esac ;;
    *) deny "$1 is not on the read-only list (ls, cat, head, tail, wc, rg, grep, find, sed, awk, jq, git log/show/diff/grep/status/blame)" ;;
  esac
}

read_only_bash() {
  parts=$(words "$1") ||
    deny "write the command without \$, backticks, backslashes, braces, globs, ~ or # outside single quotes (quote patterns), and without a here-document"
  us=$(printf '\037')
  gt=$(printf '\034')
  lt=$(printf '\035')
  printf '%s\n' "$parts" | while IFS= read -r line; do
    IFS=$us
    # shellcheck disable=SC2086 # split on the unit separator only
    set -- $line
    IFS=$blanks
    [ $# -gt 0 ] || continue
    # take out the redirections: only to /dev/null, between descriptors, or reading a file
    argv=
    redirect=
    for w; do
      if [ -n "$redirect" ]; then
        case $w in *"$gt"* | *"$lt"*) deny "no redirection into files" ;; esac
        [ "$redirect" = "<" ] || [ "$w" = /dev/null ] || deny "no redirection into files"
        redirect=
        continue
      fi
      case $w in
        "$gt" | "1$gt" | "2$gt") redirect='>' ;;
        "$lt") redirect='<' ;;
        "$lt"*"$gt"* | "$lt"*"$lt"*) deny "no redirection into files" ;;
        "$gt/dev/null" | "1$gt/dev/null" | "2$gt/dev/null" | "2$gt&1" | "1$gt&2" | "$gt&2" | "$lt"?*) ;;
        *"$gt"* | *"$lt"*) deny "no redirection into files" ;;
        *) argv="$argv$us$w" ;;
      esac
    done
    [ -z "$redirect" ] || deny "a redirection without a target"
    IFS=$us
    # shellcheck disable=SC2086
    set -- ${argv#"$us"}
    IFS=$blanks
    [ $# -gt 0 ] || continue
    check_command "$@"
  done || exit 2
}

case $role in
  read-only | reviewer)
    case $tool in
      Bash) read_only_bash "$command" ;;
      Write)
        [ "$role" = reviewer ] || deny "no edits"
        # why: only the review body is written, to a mktemp file; elsewhere (this checkout, a worktree, ~/.gitconfig) a write could change
        # what the allowed commands run. A git repository written in the temporary directory still can, through its config (#1049)
        tmp=$(realpath -m "${TMPDIR:-/tmp}")
        case $(realpath -m "$path") in "$tmp"/*) ;; *) deny "write the review body only to a file from mktemp, in $tmp" ;; esac ;;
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
