#!/bin/sh
# why: the Bash hook keeps every Claude Code session from running a git command that cannot be undone (#1442), and must never block
# an ordinary one, a commit whose message names a blocked command included
# Usage: sh scripts/dev/tests/git-guard-test.sh
. "$(dirname "$0")/lib.sh"
hook=$(cd "$scripts/.." && pwd)/.claude/hooks/git-guard.sh

run() { jq -n --arg c "$1" '{tool_name: "Bash", tool_input: {command: $c}}' | sh "$hook" 2>/dev/null; }
# denied <command>: exit 2, the only code Claude Code treats as a denial (a crash is no denial)
denied() { run "$1" && code=0 || code=$?; [ "$code" = 2 ]; }

for c in 'git reset --hard' 'git reset --hard origin/dev' 'git -C /x reset --hard HEAD~1' 'git clean -fdx' 'git -C "/a b" clean -f' \
    'git checkout -- .' 'git checkout .' 'git checkout -f dev' 'git -C /x checkout -- src/A.kt' 'git restore .' 'git restore -W f' \
    'git restore --staged --worktree f' 'git restore -SW f' 'git stash drop' 'git -C /x stash clear' 'git push --force' \
    'git push origin x --force' 'git push -f' 'git push -uf origin x' 'git -C /x push origin x -f' 'git push origin +x' \
    'git push --force-with-lease origin x' 'git -c k=v push --force' 'git push --mirror' 'cd /x && git reset --hard' \
    'git status; git clean -f' "sh -c 'git reset --hard'" 'X=1 git push -f' '/usr/bin/git clean -f' \
    "$(printf 'git reset \\\n --hard')" "$(printf 'git push origin x \\\n --force-with-lease')" \
    'for w in a b; do git -C "$w" clean -fdx; done' 'if true; then git reset --hard; fi' '{ git stash drop; }' '! git stash drop' \
    'time git push -f' 'env git push -f' 'command git clean -f' "bash -lc 'git reset --hard'" 'git checkout -fq dev' \
    'git switch -f dev' 'git switch --discard-changes dev' 'git worktree remove --force ../x' \
    "$(printf "cat <<'EOF'\nit's\nEOF\ngit reset --hard")" "$(printf "# don't keep the old tree\ngit reset --hard")" \
    "bash -l -c 'git reset --hard'" 'env -i git push -f' 'timeout 60 git push --force' 'timeout -s KILL 5m git clean -f'; do
    expect "blocks: $c" denied "$c"
done
for c in 'git status' 'git -C /x commit -m "fix(player): restore the position"' 'git commit -m "chore: clean up --hard and -f"' \
    'git -C /x log --grep restore --oneline' 'git clean -n' 'git clean -fdn' 'git restore --staged f' 'git restore -S f' \
    'git checkout -b feat/1-x' 'git checkout dev' 'git push -u origin feat/1442-fix' 'git push origin --delete feat/1-x' \
    'git push --follow-tags' 'git stash list' 'git stash pop' 'git reset --soft HEAD~1' 'ls -f' 'rm -f x' 'echo "git reset --hard"' \
    'git commit -m "unclosed' 'git clean -nd' 'git clean -ndx' 'git switch dev' 'git worktree remove ../x' \
    "$(printf 'cat > f <<EOF\ngit clean -f\nEOF\ngit status')" "$(printf 'cat <<-EOF\n\tgit reset --hard\n\tEOF')" \
    "$(printf 'git commit -m "a \\\n b"')" 'cat <<< "git clean -f"' "$(printf '# stash first (git reset --hard would lose it)\ngit stash')" \
    'git log --format=%H#x' 'echo a#b; git status'; do
    expect "allows: $c" run "$c"
done
finish_tests
