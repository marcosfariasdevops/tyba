#!/bin/sh
# why: .agent-scopes.toml bounds delegated runs; invalid entries must fail fast in fast.sh and CI instead of failing mid-run (#1263)
# Usage: sh scripts/dev/tests/scopes-test.sh
. "$(dirname "$0")/lib.sh"
scopes=$scripts/check/scopes.py
top=$(cd "$scripts/.." && pwd)

run_case() {
    dir=$tmp/scopes-$1
    rm -rf "$dir"
    mkdir -p "$dir/modA" "$dir/modB" "$dir/sub/nested"
    shift
    if [ "$1" != --absent ]; then
        printf '%s\n' "$1" > "$dir/.agent-scopes.toml"
    fi
    python3 "$scopes" --cwd "$dir" > /dev/null 2>&1
}

expect "absent .agent-scopes.toml passes" run_case absent --absent
expect "valid .agent-scopes.toml passes" run_case valid '[scope.a]
write = ["modA"]
read = ["modB"]
check = "echo ok"'
expect "invalid TOML fails" ! run_case badtoml '[scope.a'
expect "unknown top-level key fails" ! run_case topkey 'extra = 1
[scope.a]
write = ["modA"]'
expect "unknown per-scope key fails" ! run_case scopekey '[scope.a]
write = ["modA"]
bogus = true'
expect "empty scope fails" ! run_case empty '[scope.a]
write = []
read = []'
expect "parent traversal fails" ! run_case dotdot '[scope.a]
write = ["../outside"]'
expect "absolute path fails" ! run_case abs '[scope.a]
write = ["/etc/hosts"]'
expect "protected .git path fails" ! run_case gitdir '[scope.a]
write = [".git"]'
expect "protected .agent-delegate path fails" ! run_case delegate '[scope.a]
read = [".agent-delegate"]'
expect "missing path fails" ! run_case missing '[scope.a]
write = ["does-not-exist"]'
expect "duplicate write path fails" ! run_case dup '[scope.a]
write = ["modA", "modA/"]'
expect "read path covered by write fails" ! run_case overlap '[scope.a]
write = ["sub"]
read = ["sub/nested"]'
expect "empty check string fails" ! run_case emptycheck '[scope.a]
write = ["modA"]
check = "   "'
expect "repository .agent-scopes.toml passes" python3 "$scopes" --cwd "$top"

finish_tests
