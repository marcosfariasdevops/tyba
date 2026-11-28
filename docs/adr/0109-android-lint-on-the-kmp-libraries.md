# 0109: Android Lint on the KMP libraries, Android target only, no release-feed rules

Status: accepted, 2026-11-28. Issue #348. Amends [0099](0099-zero-findings-every-standard-rule.md) for Android Lint.

## Context
Android Lint ran on `androidApp` only (#294). `sharedLogic`, `sharedUI` and `extension-api` use the Kotlin Multiplatform Android library plugin, which registers no lint task, so their Android sources were never linted. Applying `com.android.lint` to them adds a lint task for the Android target, and it found real bugs on the first run: `readHead` called `ByteArrayOutputStream.toString(Charset)`, which exists from API 33 while minSdk is 26, so the WireGuard loopback proxy would fail with `NoSuchMethodError` on Android 8 to 12; and `sharedLogic` registered a network callback without declaring `ACCESS_NETWORK_STATE`.

The same plugin also lints the jvm target. There it reported over 5,000 findings, almost all `RestrictedApi` in Room's KSP-generated DAOs and in the JetBrains builds of AndroidX navigation, which our code cannot change. It also ran four rules that compare `gradle/libs.versions.toml` with the newest releases online (`AndroidGradlePluginVersion`, `GradleDependency`, `NewerVersionAvailable`, `OldTargetApi`). Those findings appear when someone else publishes a release, with no change in the tree.

## Decision
- The `tyba.kmp.library` convention applies `com.android.lint` with the same settings as `androidApp`: warnings are errors, there is no baseline, and `check` runs it.
- The lint tasks of the jvm target are disabled, because Android Lint is for Android code. The jvm code is covered by the compiler, detekt and the tests.
- One `config/lint/lint.xml` serves every module. It ignores the bcpkix trust-manager finding (#294) and turns off the four release-feed rules, each with a `why:`. Dependency and SDK updates are changes of their own.
- Every other finding is fixed. Where the rule's fix would be wrong, the code suppresses it at the declaration with a `why:`. Examples are a `remember` that must run before the first frame, a trust manager for self-signed sync peers, and a modifier after a positional parameter that most calls pass.

## Consequences
- A finding in the Android sources of any shared module fails CI.
- Lint does not say when a dependency or the target SDK falls behind, so those updates need their own reminder.
