# 0105: Multiplatform test tasks are cached

Status: accepted, 2026-11-27. Issue #279. Amends [0093](0093-shared-modules-are-sharedlogic-and-sharedui.md).

## Context
ADR 0093 kept the multiplatform test tasks (`jvmTest`) out of the build cache. By default the Kotlin plugin's `allTests` sets `ignoreFailures` on every test task it aggregates and fails on its own instead. A test task with failing tests then ends as a success, and the cache would replay that run as a pass. The cost: `:sharedUI:jvmTest` and `:sharedLogic:jvmTest` ran again in every new worktree and every CI job, even when nothing they test had changed. They took 146 s of the 108 s wall time of a `check` that had everything else in the cache.

## Decision
- `kotlin.tests.individualTaskReports=true` in `gradle.properties`. Each test task then fails on its own failing tests, so a failure is never stored and the cache only holds runs that passed.
- The `doNotCacheIf` rule goes, both from `tyba.kmp` and from the root `subprojects {}` block that duplicated it.

## Consequences
- `check` in a new worktree at a commit that was already built takes 6 s instead of 108 s. In CI, whose Gradle home (and build cache) stays between jobs, the tests of a module run only when their inputs change.
- A failing test fails `jvmTest` and not `allTests`. `check` still fails, and the console lists the failed tests the same way.
- A change to `build-logic` changes the cache key of every task its plugins configure, so the tests run again once after such a change.

## Alternatives
- `doNotCacheIf { ignoreFailures }`: rejected. `check` puts `allTests` in the graph, so `ignoreFailures` is always on there, and nothing would be cached.
