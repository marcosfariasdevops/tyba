---
name: project-cleanup
description: Clean up a repository after its work has landed - delete local and remote branches whose pull request merged (squash included) and the worktrees they sit in, fast-forward local dev/master, close open issues a merged pull request closes (GitHub does so only for a merge into the default branch, so check which one that is), and flag pull requests already in their base and stale branches, pull requests and issues. GitHub and Forgejo/Gitea. Use when the user asks to clean up, tidy or prune a repo, its branches, worktrees, issues or pull requests ("close what is done", "delete merged branches", "which issues can be closed", "project cleanup", "housekeeping").
---

# project-cleanup

Paths below are relative to this skill's directory. Run the scripts from the repository being cleaned.

## Steps

1. **Read the repo's rules.** `AGENTS.md`, `GEMINI.md`, `CLAUDE.md`, the user's global instructions: the integration and default branches, branches that must stay (release branches), and whether issues close on the merge into the integration branch or only on a release. Done when you know the branches to keep and when an issue counts as done.

2. **Scan.**

   ```sh
   python3 scripts/scan.py --plan <scratchpad>/cleanup.json [--integration dev] [--default master] [--keep BRANCH]... [--stale-days 30] [--remote origin] [--no-fetch]
   ```

   It runs `git fetch --prune` and changes nothing else. The forge comes from the remote URL: `gh` for github.com, `tea api` for anything else. In tyba the forge is GitHub only ([ADR 0017](../../../docs/adr/0017-github-forge.md)), so it uses `gh`; the `tea` paths are for other repositories. Integration defaults to `dev` when the remote has it, default to the remote's HEAD. Each action is:
   - **safe**: the evidence is complete. A branch in a base branch, or whose latest pull request merged at the branch's own commit; a clean worktree of such a branch; a base branch behind its remote and not ahead; an open issue that a merged pull request closes (`Closes/Fixes/Resolves #n`, or a `<type>/<n>-slug` head branch).
   - **ask**: likely, but a person decides. A dirty worktree, a branch with commits after its merged pull request, a pull request closed without merging, a branch in a base with no pull request that sits in a worktree (maybe work not started), an issue a merged pull request only refers to (`Refs #n`), an open pull request whose head is already in its base, and the main checkout sitting on a merged branch (clean: switch it to the integration branch, fast-forward it, delete the branch).
   - **info**: no command. The main checkout on a merged branch with uncommitted changes, base branches that diverged, unpushed or remote branches with no pull request, and pull requests and issues with no activity for `--stale-days`.

   Anything with an open pull request is left alone. Done when the report is printed.

3. **Check before you show it.** Drop or move to "ask" anything the repo's rules contradict: an issue that should stay open until a release, an umbrella or follow-up issue, a branch the user named. Done when every "safe" item is something you would delete or close without asking.

4. **Confirm.** Show the report grouped by level, and ask once (one question, multi-select): apply every safe action; which ask items to add. If the user already asked to clean up, the safe actions need no question; ask items always do. Remote branch deletions and issue closes are visible to others: say so.

5. **Apply.**

   ```sh
   python3 scripts/apply.py <scratchpad>/cleanup.json --safe [--ids issue:12,remote:feat/3-x] [--dry-run]
   ```

   Actions run in plan order, fast-forwards first; an action stops at its first failing command and the rest go on. Exit 1 if any failed. Done when every chosen action is done or its failure is explained.

6. **Report.** What was deleted, closed and fast-forwarded, what failed and why, and the ask and info items left, each with the one command or decision that would settle it. Re-run the scan with `--no-fetch` to show what is left.

## Rules

- Never touch the integration branch, the default branch, a `--keep` branch, or anything with an open pull request.
- Never switch the branch of the main checkout (it may be shared) or force-remove a dirty worktree without the user's yes: both are "ask" items, never "safe".
- A closed issue gets a comment naming the pull request that did the work.
