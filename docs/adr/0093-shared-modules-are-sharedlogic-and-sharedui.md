# 0093: The shared modules are `:sharedLogic` and `:sharedUI`, configured by convention plugins

Status: accepted, 2026-11-26. Supersedes the "shared modules keep their names" bullet of ADR 0064 and the module base packages in ADR 0077. Issue #236.

## Context
The [recommended KMP structure](https://kotlinlang.org/docs/multiplatform/multiplatform-project-recommended-structure.html) splits shared code into `sharedLogic` and `sharedUI` when the entry points share both, and the official template and wizard use those names. Tyba already had that split as `:core` and `:ui`, so only the names were different from the documentation. Compose Multiplatform 1.10 deprecated the `compose.*` dependency accessors in favour of version catalog coordinates. Every module also repeated its Kotlin and Android setup: plugins, JDK toolchain, `jvm()`, SDK levels and namespace. A root `subprojects {}` block configured the multiplatform test tasks from outside their projects.

## Decision
- `:core` becomes `:sharedLogic`, and `:ui` becomes `:sharedUI`. Their packages and Android namespaces follow: `io.gitlab.marcosfariasdev.tyba.sharedlogic` and `...tyba.sharedui`, and `Res` moves to `...tyba.sharedui.resources`. The Room schema directory moves with the database class.
- Nothing persisted depends on those packages. Sync messages carry explicit `@SerialName`s, WorkManager workers and manifest components live in `:androidApp`, and `tyba-extensions` imports only `extension-api`.
- The shared setup lives in convention plugins in the included build `build-logic`, the location [Gradle recommends](https://docs.gradle.org/current/userguide/best_practices_structuring_builds.html):
  - `tyba.kmp`: Kotlin Multiplatform, `jvm()` and the catalog JDK. It also keeps the multiplatform test tasks out of the build cache.
  - `tyba.kmp.library`: `tyba.kmp` plus the Android library target, with SDK levels from the catalog and the namespace `io.gitlab.marcosfariasdev.tyba.<project name, lowercase, no dashes>`.
  - `tyba.jvm` and `tyba.android.application`: the same setup for the desktop app, the harness and the Android app.
- The JDK and the SDK levels are catalog versions (`jdk`, `android-*`). Compose libraries come from the catalog (`libs.compose.*`). `compose.desktop.currentOs` stays, because it is not deprecated and picks the host's Skia.
- Modules depend on each other through type-safe project accessors (`projects.sharedLogic`).
- `scripts/migrate-shared-modules.sh` applies the renames to a branch cut before them.

## Alternatives
- **Keep `:core` and `:ui`.** This is what ADR 0064 chose. The split was already right, but the names were the one thing still different from every guide.
- **Keep the old packages under the new module names.** That would make for a smaller diff, but directory, module and package would disagree forever. With no branch open, the one-time cost was the cheapest it will be.
- **Catalog versions without convention plugins.** That is the wizard's way. It removes the duplicated numbers, but every module still repeats the same five lines of setup, and the test-cache rule still configures across projects.

## Consequences
- Gradle task paths change (`:sharedLogic:jvmTest`, `:sharedUI:jvmTest`). Earlier ADRs, feature plans and the changelog keep the old names as written.
- A new shared module is `plugins { id("tyba.kmp.library") }` and nothing else.
- `build-logic` compiles against the Kotlin and Android Gradle plugins with `compileOnly`, so the versions in the catalog stay the only ones.
- ADR 0077's rule still holds: a directory is the package relative to the module's base package.
