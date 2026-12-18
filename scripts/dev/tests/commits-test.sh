#!/bin/sh
# why: commit-msg and commits.sh enforce Conventional Commits, issue references and valid Co-Authored-By trailers (#1263)
# Usage: sh scripts/dev/tests/commits-test.sh
. "$(dirname "$0")/lib.sh"
hook=$scripts/hooks/commit-msg

setup_repo() {
    new_repo
    mkdir -p scripts/check scripts/hooks
    cp "$scripts/check/commit-header.sh" "$scripts/check/commits.sh" scripts/check/
    cp "$hook" scripts/hooks/
    git add scripts && git commit -q -m "chore: install commit checks"
    git branch -f base HEAD
}

# commits.sh: valid header with Refs #n and valid Co-Authored-By passes
setup_repo
git commit -q --allow-empty -m "feat(ci): add check

Refs #12

Co-Authored-By: Test Model <noreply@example.com>"
expect "valid commit with Refs and Co-Authored-By passes" sh scripts/check/commits.sh base..HEAD

# commits.sh: human commit with Refs #n and no Co-Authored-By passes
setup_repo
git commit -q --allow-empty -m "fix(ui): align icon

Refs #12"
expect "commit without Co-Authored-By passes" sh scripts/check/commits.sh base..HEAD

# commits.sh: missing issue reference fails
setup_repo
git commit -q --allow-empty -m "feat(ci): no issue reference"
expect "commit without issue reference fails" ! sh scripts/check/commits.sh base..HEAD

# commits.sh: Revert commit without issue reference passes
setup_repo
git commit -q --allow-empty -m 'Revert "feat(ci): something"'
expect "revert commit without issue reference passes" sh scripts/check/commits.sh base..HEAD

# commits.sh: malformed Co-Authored-By fails (case-insensitive)
setup_repo
git commit -q --allow-empty -m "feat(ci): bad trailer

Refs #12

co-authored-by: not-an-email"
expect "malformed Co-Authored-By fails commits.sh" ! sh scripts/check/commits.sh base..HEAD

# commit-msg hook: rejects malformed Co-Authored-By
setup_repo
git checkout -q -b feat/42-demo
msg="$tmp/msg-bad"
printf 'feat(ci): bad trailer\n\nCo-Authored-By: missing-angle\n' > "$msg"
expect "commit-msg rejects malformed Co-Authored-By" ! sh scripts/hooks/commit-msg "$msg"

# commit-msg hook: accepts valid case-insensitive Co-Authored-By and inserts Refs #42 before trailers
msg="$tmp/msg-ok"
printf 'feat(ci): valid trailer\n\nco-authored-by: Test Model <noreply@example.com>\n' > "$msg"
expect "commit-msg accepts valid Co-Authored-By" sh scripts/hooks/commit-msg "$msg"
expect "commit-msg inserts Refs #42" has "$(cat "$msg")" "Refs #42"

finish_tests
