# .github

Rules for work on the workflows and actions; the root `AGENTS.md` still applies.

- Pin every action by its full commit SHA with the version in a comment, keep the token read-only (`permissions: contents: read`) except where a job uploads, and check out with `persist-credentials: false`.
- The jobs run on `ubuntu-24.04`, except the gate's `static` and `tests` (`ubuntu-24.04-arm`, faster for them), the desktop package jobs (`.github/workflows/desktop.yml`), which also run on `ubuntu-24.04-arm`, `windows-2025`, `macos-15` and `macos-15-intel`, and the iOS app (`.github/workflows/ios.yml`), whose release build runs on `macos-26` and whose simulator, for the app and for the common tests, runs on `macos-15`, and the translation and speech recognition libraries (`.github/workflows/device-libraries.yml`), which take the runners of both. `.github/actions/gradle` sets up the JDK, Gradle and the Android SDK; those jobs skip the SDK install (`android-sdk: 'false'`) and use the runner image's.
- What each job runs and why: [ADR 0016](../docs/adr/0016-ci-pipeline.md) and [docs/testing.md](../docs/testing.md). For CI speed, use `.agents/skills/ci-optimization`, and compare a change with `sh scripts/dev/benchmark.sh` ([docs/build-performance.md](../docs/build-performance.md#ci-benchmark)).
