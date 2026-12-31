# Run and packaging

- `sh scripts/dev/setup.sh` sets up hooks and installs `tyba-gradle` after checking authenticated `gh`.
- `./gradlew :app:desktopApp:run` runs the desktop app and requires system libmpv for playback.
- `sh scripts/package/flatpak.sh` builds the Flatpak, which the release workflow runs; agents do not run it to hand work over. `./gradlew :app:desktopApp:packageReleaseDistributionForCurrentOS` builds the Windows MSI or macOS DMG on that OS.
- Issue to merge: `sh scripts/dev/start.sh <n>` (worktree from `origin/dev`), `sh scripts/dev/pr.sh --body-file <file>` (push and draft pull request), `sh scripts/dev/ci.sh <n>` (waits for CI, prints failed logs), `sh scripts/dev/finish.sh <n>` (auto-merge, then clean-up). Details: `scripts/README.md`.
- `gh pr checks <n> --watch` monitors GitHub checks. `gh run view <run> --log-failed` prints failed steps.
- `serena memories check` checks the project memory graph.