#!/bin/sh
# PreToolUse hook on Bash for every Claude Code and Codex session (.claude/settings.json, .codex/hooks.json): sh .claude/hooks/git-guard.sh
# A wrong edit can be reverted, so the model judges it; a git command that loses uncommitted work or rewrites pushed history cannot,
# so it is denied (#1442): reset --hard, clean without -n, checkout -- / . / -f, switch -f / --discard-changes, worktree remove
# --force, restore of the working tree, stash drop and clear, and
# a push with --force, --force-with-lease, -f in a flag cluster, --mirror or a + refspec. Reads the tool call as JSON on stdin and
# denies it (exit 2, reason on stderr).
# why: a deny rule matches the raw command text, where * spans spaces, so git -C * restore * also denied a commit whose message said
# "restore"; this reads the words of each simple command, so only the subcommand and its own flags count. It catches mistakes, not
# an attempt to hide the command (an expansion, a script, eval, xargs): in Claude Code auto mode's classifier still sees every call,
# in Codex its own approval policy does.
set -euf
command=$(jq -r '.tool_input.command // ""')
case $command in *git*) ;; *) exit 0 ;; esac
us=$(printf '\037')

deny() { echo "git-guard: $1. It cannot be undone, so it never runs from an agent; ask the person to run it." >&2; exit 2; }

# words <command>: each simple command on one line, its words separated by the unit separator (0x1f), quotes removed. ; & | ( ) and
# newlines outside quotes end a command, a backslash before a newline joins the lines, a # comment and a here-document's body are
# skipped. It
# exits 3 on an unclosed quote
words() {
    printf '%s' "$1" | awk '
        function endword() {
            if (inword && hdwait) delim = word
            else if (inword) line = line (line == "" ? "" : "\037") word
            if (inword) hdwait = 0
            word = ""; inword = 0
        }
        # skipbody: past the here-document body after the newline at i, through the line that is its delimiter
        function skipbody(   rest, j, ln) {
            while (i < n) {
                rest = substr(s, i + 1); j = index(rest, "\n")
                ln = j ? substr(rest, 1, j - 1) : rest
                i += j ? j : length(rest)
                if (tabs) sub(/^\t+/, "", ln)
                if (ln == delim || !j) break
            }
            delim = ""
        }
        function endcmd() { endword(); if (line != "") out = out line "\n"; line = "" }
        { s = s (NR > 1 ? "\n" : "") $0 }
        END {
            n = length(s); q = ""
            for (i = 1; i <= n; i++) {
                c = substr(s, i, 1)
                if (q == "S") { if (c == "\047") q = ""; else word = word (c == "\n" ? " " : c); continue }
                if (q == "D") {
                    if (c == "\"") { q = ""; continue }
                    if (c == "\\" && i < n) { i++; c = substr(s, i, 1); if (c == "\n") continue }
                    word = word (c == "\n" ? " " : c); continue
                }
                if (c == "\047") { q = "S"; inword = 1; continue }
                if (c == "\"") { q = "D"; inword = 1; continue }
                if (c == "\\" && i < n) { i++; if (substr(s, i, 1) != "\n") { word = word substr(s, i, 1); inword = 1 }; continue }
                if (c == "<" && substr(s, i + 1, 1) == "<") {
                    endword(); i++
                    if (substr(s, i + 1, 1) == "<") { i++; continue }
                    tabs = 0; if (substr(s, i + 1, 1) == "-") { i++; tabs = 1 }
                    hdwait = 1; continue
                }
                if (c == "\n") { endword(); if (delim != "") { endcmd(); skipbody(); continue } }
                if (c == "#" && !inword) { while (i < n && substr(s, i + 1, 1) != "\n") i++; continue }
                if (c == " " || c == "\t") { endword(); continue }
                if (c ~ /[;&|()\n]/) { endcmd(); continue }
                word = word c; inword = 1
            }
            if (q != "") exit 3
            endcmd(); printf "%s", out
        }'
}

check() {
    lines=$(words "$1") || return 0
    while IFS= read -r l; do [ -z "$l" ] || check_command "$l"; done <<EOF
$lines
EOF
}

check_command() {
    old=$IFS; IFS=$us
    # shellcheck disable=SC2086 # split on the unit separator on purpose
    set -- $1
    IFS=$old
    # why: a keyword or a wrapper before git still runs it (for ...; do git ..., time git ...)
    while [ $# -gt 0 ]; do
        case $1 in
            [A-Za-z_]*=*) case ${1%%=*} in *[!A-Za-z0-9_]*) break ;; esac; shift ;;
            if | then | else | elif | while | until | do | '{' | '!' | time | command | exec | nohup | sudo) shift ;;
            env) shift; while [ $# -gt 0 ]; do case $1 in -u | -C) shift; [ $# -eq 0 ] || shift ;; -*) shift ;; *) break ;; esac; done ;;
            timeout) shift; while [ $# -gt 0 ]; do case $1 in -s | -k) shift; [ $# -eq 0 ] || shift ;; -*) shift ;; *) break ;; esac; done; [ $# -eq 0 ] || shift ;;
            *) break ;;
        esac
    done
    [ $# -gt 0 ] || return 0
    case $1 in
        sh | bash | */sh | */bash)
            shift
            while [ $# -gt 0 ]; do
                case $1 in --*) shift ;; -*c*) [ $# -lt 2 ] || check "$2"; return 0 ;; -*) shift ;; *) return 0 ;; esac
            done
            return 0 ;;
        git | */git) shift ;;
        *) return 0 ;;
    esac
    while [ $# -gt 0 ]; do
        case $1 in
            -C | -c | --git-dir | --work-tree | --namespace | --exec-path) shift; [ $# -eq 0 ] || shift ;;
            -*) shift ;;
            *) break ;;
        esac
    done
    [ $# -gt 0 ] || return 0
    sub=$1; shift
    case $sub in
        reset) for w; do [ "$w" != --hard ] || deny "git reset --hard discards uncommitted changes"; done ;;
        clean)
            for w; do case $w in --dry-run) return 0 ;; --*) ;; -*n*) return 0 ;; esac; done
            deny "git clean deletes untracked files (git clean -n only lists them)" ;;
        checkout)
            for w; do
                case $w in -- | . | --force) deny "git checkout $w overwrites uncommitted changes" ;; --*) ;; -*f*) deny "git checkout $w overwrites uncommitted changes" ;; esac
            done ;;
        restore)
            staged=; tree=
            for w; do
                case $w in
                    --staged) staged=1 ;;
                    --worktree) tree=1 ;;
                    --*) ;;
                    -*) case $w in *S*) staged=1 ;; esac; case $w in *W*) tree=1 ;; esac ;;
                esac
            done
            [ -n "$staged" ] && [ -z "$tree" ] || deny "git restore of the working tree discards uncommitted changes (git restore --staged only unstages)" ;;
        switch)
            for w; do
                case $w in --force | --discard-changes) deny "git switch $w discards uncommitted changes" ;; --*) ;; -*f*) deny "git switch $w discards uncommitted changes" ;; esac
            done ;;
        worktree)
            [ "${1:-}" = remove ] || return 0
            for w; do
                case $w in --force) deny "git worktree remove --force deletes the worktree's uncommitted changes" ;; --*) ;; -*f*) deny "git worktree remove -f deletes the worktree's uncommitted changes" ;; esac
            done ;;
        stash) case ${1:-} in drop | clear) deny "git stash $1 deletes stashed work" ;; esac ;;
        push)
            for w; do
                case $w in
                    --force | --force=* | --force-with-lease | --force-with-lease=* | --mirror) deny "git push $w rewrites the remote's history" ;;
                    --*) ;;
                    -*f*) deny "git push $w rewrites the remote's history" ;;
                    +*) deny "git push $w (a + refspec) rewrites the remote's history" ;;
                esac
            done ;;
    esac
}

check "$command"
