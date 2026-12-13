# Run and packaging

- `sh scripts/dev/setup.sh` sets up hooks and installs `tyba-gradle` after checking authenticated `gh`.
- `./gradlew :desktopApp:run` runs the desktop app and requires system libmpv for playback.
- `sh scripts/package/flatpak.sh` builds the playback-capable desktop handoff. `--fast` skips ProGuard for a local test. `./gradlew :desktopApp:packageReleaseDistributionForCurrentOS` builds the Windows MSI or macOS DMG on that OS.
- `gh pr checks <n> --watch` monitors GitHub checks. `gh run view <run> --log-failed` prints failed steps.
- `serena memories check` checks the project memory graph.