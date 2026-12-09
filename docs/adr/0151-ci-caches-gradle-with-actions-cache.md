# 0151: CI caches Gradle with actions/cache, not setup-gradle's proprietary provider

Status: accepted, 2026-12-09. Issue #559. Supersedes the `setup-gradle` cache points of [0146](0146-github-is-the-only-forge.md) and [0149](0149-ci-keeps-the-configuration-cache.md); the encryption key of 0149 stays.

## Context
`setup-gradle` v6 saves the Gradle home through its default "enhanced" provider, `gradle-actions-caching`, which is proprietary and closed source (the action's `DISTRIBUTION.md`). It is free for public repositories, and private ones get it as a preview with pricing planned. The project keeps its CI on open tools. The MIT provider, `basic`, saves `~/.gradle/caches` and `~/.gradle/wrapper` as one entry keyed by the build files' hash, with no restore keys: the build cache inside it would only refresh when a build file changes, the three jobs of [0150](0150-ci-runs-static-tests-and-lint-side-by-side.md) would race for the one key, and a pull request could not keep its own build (#544). Neither provider saved the project's configuration cache: with the key of 0149 every run still logged "no cached configuration is available" (#554).

## Decision
- `.github/actions/gradle` keeps `setup-gradle` (with `cache-provider: basic`, `cache-disabled: true`) to install Gradle, and caches with `actions/cache` (MIT) in two entries per job:
  - `gradle-home-<job>-<build files' hash>`: dependencies, transforms, generated Gradle API jars, Kotlin DSL accessors and the wrapper. A miss restores the job's newest entry, and the job saves the grown one.
  - `gradle-build-<job>-<commit>`: the build cache, the project's `.gradle/configuration-cache` and `build-logic/convention/build` with its execution history (`build-logic/.gradle/<version>/executionHistory`), which the first Gradle call needs to check a configuration cache entry. Every run writes it; a miss restores the job's newest entry on the same branch, then the base branch's.
- The `GRADLE_ENCRYPTION_KEY` secret reaches Gradle as the environment variable of that name, so an entry one run saves is readable by the next.

## Consequences
- The Gradle cache no longer runs proprietary code: with `basic` and the cache disabled, `setup-gradle` does not load `gradle-actions-caching`. `cache-provider` is the place to look first if `setup-gradle` changes its default again.
- Each job's Gradle home entry is about as large as the one `setup-gradle` wrote (600 to 800 MB), and only a build file change writes a new one: about 2 GB for the three `ci` jobs per scope, plus the nightly jobs' in theirs. The build entries measured 40 to 130 MB; Gradle's cleanup drops build cache entries unused for 7 days, which is the only bound on their growth. All of it shares the repository's 10 GB with the Android SDK and nightly state, and GitHub evicts the least recently used entries beyond it.
- `actions/cache` saves whole entries, so a job that adds a few dependencies uploads its whole Gradle home again; `setup-gradle`'s enhanced provider saved only the parts that changed.
- Whether the configuration cache is now reused, and what it saves, is measured in [build performance](../build-performance.md#configuration-cache-and-the-seconds-long-checks).
