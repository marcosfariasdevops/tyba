# 0123: CI builds only the modules a pull request affects

Status: accepted, 2026-11-30. Issue #451. Amends [0110](0110-one-gate-for-every-module.md) (CI runs `check coverageRatchet` on every pull request) and [0122](0122-ci-skips-gradle-on-wip-and-master-pushes.md) (an edit runs Gradle only when it takes `WIP:` off the title). Amended by [0134](0134-ci-reuses-configuration-and-skips-unaffected-self-checks.md) (the self-tests run only when a file they read changed). Amended by [0146](0146-github-is-the-only-forge.md) (a push to `dev` or `master` runs every module).

## Context
After ADR 0122 a pull request still ran `check` over every module. Run 799 changed only `.forgejo/workflows/ci.yml` and docs and spent 10 minutes on `:sharedLogic:jvmTest`, `:sharedUI:jvmTest` and `:sharedUI:verifyScreenshots`, because the earlier runs of those inputs had been cancelled. The runner has one slot, so while other sessions opened pull requests in parallel, every such run held up the rest. A run whose tasks all come from the build cache takes under a minute (run 800); the time goes to tasks that miss it. There was also a gap: a description edit ran only the seconds-long checks, which posted success on the required check even when the head's build had failed.

## Decision
- `scripts/ci/affected.sh` maps the pull request's changed files (`origin/<base>...HEAD`) to Gradle tasks, and `scripts/ci/affected-test.sh` tests the mapping in the job before it runs.
  - Files Gradle does not read (`docs/`, Markdown outside the modules, `scripts/` other than `scripts/ci/` and `scripts/release/changelog.sh`, `packaging/`, `.claude/`, the nightly and release workflows, GitHub's issue and pull request templates) run no Gradle step. The job still runs, so `ci / check (pull_request)` reports.
  - A file in a module directory runs `check` and the static tasks of that module and of every module that depends on it, read from the `projects.*` accessors and `":module"` paths in the build files. `CHANGELOG.md`, `LICENSE` and `scripts/release/changelog.sh` count as `sharedUI` (About screen), `harness/fixtures/` also as `desktopApp`. `:testing` always runs, since `ArchitectureTest` (Konsist) reads every module's sources.
  - Two files feed one root task each (#545): `config/coverage/floors.properties` adds only `coverageRatchet`, and `config/detekt/` runs `detektChecks` for every module and no `check` of its own.
  - Any other file (root build files, `gradle/`, `build-logic/`, the rest of `config/`, `.editorconfig`, `ci.yml`, `scripts/ci/`, or a path the script does not know) runs `check coverageRatchet` for the whole build, as before.
- `coverageRatchet` runs whenever Gradle runs and reads every measured module: Kover's merged report credits a module's classes with every module's tests, so a partial report would change the numbers. The modules a change leaves alone take their test results from the build cache.
- `:testing:jvmTest` declares the repo's Kotlin files as inputs, and `:desktopApp:test` declares `harness/fixtures`, so the cache cannot replay a pass after a file they read but do not have on their classpath changes.
- Every event except a `WIP:` title runs the affected Gradle tasks, an edit included. A passing head takes them from the cache in under a minute; a failed one fails again.
- `concurrency` (group per pull request, `cancel-in-progress`) cancels a pull request's running job when a newer event for it arrives.

## Consequences
- A docs-only pull request finishes in seconds; a change to one app module skips the libraries' lint, detekt and screenshot tests.
- A wrong mapping skips checks silently. Unknown paths count as global, and the test script covers each rule; a new module is picked up from `settings.gradle.kts`, a new cross-module file read needs a rule.
- A module's build file that reads another module's files without a project dependency must be listed in `affected.sh` by hand.
- An edit to a ready pull request costs a cached Gradle run (about a minute) instead of seconds.

## Alternatives
- Gradle's own up-to-date checks and the build cache alone: they already skip unchanged work, but a run whose earlier result was cancelled or failed reruns every module's tests, and lint and the Android tasks of every module still run.
- A ratchet over the affected modules only: wrong numbers (above).
- A path filter on the workflow (`paths:`): the job would not run and the required check would never report.
