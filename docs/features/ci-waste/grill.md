# Grill: ci-waste (#438)

The user approved all six items as listed ("faça tudo"); no interview round. Evidence: CI runs of 2026-11-29 (Forgejo actions, runs 736-792).

## Items

1. WIP skip: in `.forgejo/workflows/ci.yml`, skip only the Gradle step (keep commits, secrets, docs) when the pull request title starts with `WIP:`; add `types: [opened, synchronize, reopened, edited]` so retitling re-runs. The required check `ci / check (pull_request)` then passes on a WIP PR without Gradle; that is accepted, since a WIP PR is not merged.
2. Flaky tests in `sharedLogic` (jvm): `SyncServiceTest.aFullAddressLosesItsOldestSilentConnection` failed in runs 736 and 762, `ConnectionCheckTest.restartMidRunForgetsTheRoundBefore` in run 766, each under the CI's one-worker, loaded JVM. Find the race and fix the test (or the code if the code is wrong); no retries, no longer sleeps as the fix, no `@Ignore`.
3. Fast static step: a `static` step before `gradle` running `./gradlew --continue spotlessCheck <detekt tasks>`; the `gradle` step keeps `check coverageRatchet` (static tasks are then up to date). Same GRADLE_OPTS.
4. Version/changelog: `scripts/release/version.sh` and `scripts/release/changelog.sh` read git tags; their output goes into `aboutFiles` (sharedUI `composeResources/files/about`, so every sharedUI compile, test, screenshot and lint consumer) and into `allprojects { version = appVersion }` (Android versionName/versionCode, lint models, desktop packages). A new tag invalidates nearly the whole cache. Goal: a new tag leaves cache keys of tests, lint and detekt unchanged; only packaging tasks (APK, desktop distributions, Flatpak) see the real version.
5. Drop plain `detekt` from `check` (DetektPlugin); keep every type-resolved task.
6. Drop `push: branches: [master]` from ci.yml (branch protection requires only the pull_request check); stop androidApp lint from analysing the debug unit-test and android-test variants (androidApp has only `src/main` and `src/debug`).

## Assumptions

- Item 4: Settings > About must still show the real version and changelog in packaged builds (APK, desktop packages, Flatpak). In `./gradlew :desktopApp:run` and in tests it may show a fixed dev placeholder. Tests must not assert on the real version.
- Item 4: the Android `versionCode`/`versionName` stay exact in release APKs; a debug build may use the placeholder.
- No ADR contradicts these; if one does (ADR 0110 one gate, ADR 0107 screenshots, ADR 0109 Android release variants), the plan adds a new ADR.
- Local Gradle runs as `tyba-gradle <args>` (lock, waits for CI). Never `./gradlew check` or a whole module's tests in acceptance; name the tasks/tests touched.
