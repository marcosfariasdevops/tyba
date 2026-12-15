#!/bin/sh
# why: the agent roles rely on this hook for what they must not run (#1047). It reads a command as the words bash will run, denies every
# expansion outside single quotes (so no word changes after the check), and checks each command, flag and redirection
# Usage: sh scripts/dev/tests/agent-guard-test.sh
. "$(dirname "$0")/lib.sh"
top=$(cd "$scripts/.." && pwd)
hook=$top/.claude/hooks/agent-guard.sh
nl='
'
soh=$(printf '\001')

# run <role> <command>: the hook allows the Bash call, made from the top of this checkout
run() { jq -n --arg c "$2" --arg d "$top" '{tool_name: "Bash", cwd: $d, tool_input: {command: $c}}' | (cd "$top" && sh "$hook" "$1" 2>/dev/null); }
# denied <role> <command>: the hook denies the call with exit 2, the only code Claude Code treats as a denial (a crash is no denial)
denied() { run "$@" && code=0 || code=$?; [ "$code" = 2 ]; }

for c in 'rg -n "a|b" src' "grep -E 'x;y' f" "gh pr view 1 --json files --jq '.files[] | .path'" 'git -C /x log --oneline' \
    'cd /x && git diff dev...HEAD | head' "sh $top/scripts/dev/review-tier.sh --pr 12" \
    'mktemp --suffix=.md' 'ls 2>&1 | head' "rg -e 'a&&b' -e \"c||d\" ." 'rg -n "a > b" src' \
    "gh pr view 1 --json files --jq '.files[] | select(.additions > 1)'" 'wc -l < f' 'git diff 2>/dev/null | head' 'git log > /dev/null' \
    'gh pr review 12 --comment --body-file /tmp/tmp.x.md' "find . -name '*.kt'" "awk '{ print \$1 }' f" 'git branch -a' \
    "git branch --list 'fix/*'" 'git log --oneline -3' 'sort -u f' 'printf %s x' 'echo "2"> /dev/null' 'git status 2>/dev/null'; do
    expect "reviewer allows: $c" run reviewer "$c"
done
for c in 'rg "a" ; rm x' 'echo "$(rm -rf x)"' 'echo $(rm x)' 'echo `rm x`' 'cat <(rm x)' '(rm x)' 'echo "a" && rm x' \
    'rm "a|b"' "rg 'a' | sh" 'git -C /x commit -m y' 'git -C /x -c core.pager=rm log' 'sh scripts/dev/finish.sh 1' \
    "sh -c 'rm x'" 'sh ./x/scripts/dev/review-tier.sh --pr 1' 'X=1 rm x' 'GIT_EXTERNAL_DIFF=rm git diff' 'echo "$(echo "a" ; rm x)"' \
    'echo "a\\"; rm x' "echo 'a'\"b\"; rm x" 'gh pr review 1 --approve' 'sed -i s/a/b/ f' 'f=$(mktemp)' 'echo "a\"|b"' \
    "echo \$'\\'';rm x" "echo # '$nl"'cat x;rm y #'"'" "cat <<true$nl"'true '"'$nl"'true'"$nl"'cat x ; rm y' \
    'echo "${HOME#'"'"'"'"'"'}"; rm y' 'echo a\>& rm x' 'cd /tmp/x && sh scripts/dev/review-tier.sh --pr 1' \
    'sh /tmp/x/scripts/dev/review-tier.sh --pr 1' 'a/b=c ls' 'PATH= ls' 'HOME=' \
    'echo `echo '"'"'`; rm x; echo `'"'"'`' 'echo `echo "``echo x;rm y`' 'git -C "/tmp/a log b/../.." commit -am x' \
    'sh scripts/dev/review-tier.sh --label --base=master dev' 'sh scripts/dev/review-tier.sh --pr 1 --title=x' 'sh scripts/dev/review-tier.sh --pr x1' \
    'gh pr review 1 --comment --body x "--approve"' 'sed "-i" s/a/b/ f' "find . -ex''ec rm {} +" \
    'git -C {.,-c,alias.x=!rm,x,-rf,/tmp/victim} status' 'd=x; git -C $d status' "true='x[1]'; echo \$((true))" 'x=-i; sed $x s/a/b/ f' \
    'sed s/a/b/ f $(echo -i)' "find . -name '*.kt' \$(echo -delete)" 'gh pr review 1 -b " -c " $(echo --approve)' \
    "find . -path \"$nl"'ls " -o -delete' 'cat x >&f' 'cat x > f' 'cat x >> f' 'sort -o f x' 'rg --pre rm x' 'printf -v x y' \
    'sed --in-place s/a/b/ f' 'sed -ni p f' 'gh pr review 1 -ab x' 'find . -fprint f' 'git branch -D x' 'ls *' 'mktemp -p .' \
    "rm$soh"x 'git grep -Orm x' 'git diff --output=f' 'echo ~' \
    'echo x </dev/null>f' 'echo x < /dev/null>f' 'cat <>f' 'printf -vx y' "printf -v'a[1]' %s 1" \
    'gh pr review 1 --comment --comment=false --approve=true' 'gh pr review 1 --comment --request-changes=true' \
    'sed --in s/a/b/ f' 'sort --out=f x' 'sort -mo f x' 'sort --compress-program=rm x' 'git grep --open-files=rm x' 'git diff --ext x' \
    'git branch newbranch' 'git branch -a newbranch' 'gh pr review 1 -c -a' 'gh pr review 1 -c -ca' \
    '>/dev/null cd /tmp/x && sh scripts/dev/review-tier.sh --pr 1' "((true '+PWD[1]'))" "git grep -nO'sh -c id' x" 'uniq -- in -x' \
    'sh scripts/dev/review-tier.sh --pr 12' "sh '1'>/dev/null $top/scripts/dev/review-tier.sh --pr 1" \
    "sh ''1>&2 $top/scripts/dev/review-tier.sh --pr 1" "git branch '2'>/dev/null" 'uniq f "2"> /dev/null' 'uniq - /tmp/x' \
    'rg --hostname-bin=x a' 'file -C -m x' 'file --compile -m x' 'file -bC -m x'; do
    expect "reviewer blocks: $c" denied reviewer "$c"
done
for c in 'rg -n "a|b" src' 'git -C /x log --oneline' "awk '{ print \$1 }' f"; do
    expect "read-only allows: $c" run read-only "$c"
done

# write <role> <path>: the hook allows a Write of the path
write() { jq -n --arg p "$2" '{tool_name: "Write", tool_input: {file_path: $p, content: "x"}}' | (cd "$top" && sh "$hook" "$1" 2>/dev/null); }
write_denied() { write "$@" && code=0 || code=$?; [ "$code" = 2 ]; }
tmpdir=$(dirname "$(mktemp -u)")
expect "reviewer writes the review body in the temporary directory" write reviewer "$tmpdir/tmp.review.md"
for p in "$top/x.md" "$HOME/.gitconfig" "$top/../other-worktree/scripts/dev/review-tier.sh" "$tmpdir/../etc/x"; do
    expect "reviewer may not write: $p" write_denied reviewer "$p"
done
for c in 'sh scripts/dev/review-tier.sh --pr 12' 'mktemp' 'echo "$(ls)"' 'gh pr view 1'; do
    expect "read-only blocks: $c" denied read-only "$c"
done

finish_tests
