# Verification and handoff

- Before implementing an issue, check local and remote branches, worktrees, stashes and open PRs. Use an issue-numbered branch from `dev`.
- Write failing tests first. Keep test commits test-only and place implementation in a later commit. Use Conventional Commits and the actual model's AI co-author trailer.
- GitHub CI is the gate. Push to a draft PR targeting `dev`, use its checks and reviewer feedback, and batch fixes into one push. Do not run local Gradle formatting, tests, lint, detekt, coverage or `check`. See `docs/testing.md`.
- For a desktop handoff, build the Flatpak via `mem:suggested_commands`. Group real-screen manual checks at the end of the batch. Use the verification skill for offscreen checks.