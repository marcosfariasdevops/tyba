# Run and packaging

- `sh scripts/dev/setup.sh` sets up hooks and installs `tyba-gradle` after checking authenticated `gh`.
- `./gradlew :desktopApp:run` runs the desktop app and requires system libmpv for playback.
- `sh scripts/package/flatpak.sh` builds the playback-capable desktop handoff. `--fast` skips ProGuard for a local test. `sh scripts/package/portable.sh` builds Windows/macOS artifacts.
- `gh pr checks <n> --watch` monitors GitHub checks. `gh run view <run> --log-failed` prints failed steps.
- `serena memories check` checks the project memory graph.