# 0093: The shared modules are `:sharedLogic` and `:sharedUI`

Status: accepted, 2026-11-26. Supersedes the "shared modules keep their names" bullet of ADR 0064 and the module base package in ADR 0077. Issue #236.

## Context
The [recommended KMP structure](https://kotlinlang.org/docs/multiplatform/multiplatform-project-recommended-structure.html) splits shared code into `sharedLogic` and `sharedUI` when the entry points share both, and the official template and wizard use those names. Tyba already had that split as `:core` and `:ui`, so only the names were different from the documentation. Compose Multiplatform 1.10 also deprecated the `compose.*` dependency accessors in favour of version catalog coordinates, and the wizard keeps the SDK levels and the JDK in the catalog.

## Decision
- `:core` becomes `:sharedLogic`, and `:ui` becomes `:sharedUI`. The directories move with them.
- Kotlin packages (`io.gitlab.marcosfariasdev.tyba.core`, `...tyba.ui`), Android namespaces and the `Res` package stay. Renaming them would rewrite the `package` and `import` lines of about 600 files, and every open branch would conflict on each one, for no runtime difference. ADR 0077's base package for `:sharedLogic` is `...tyba.core`, and for `:sharedUI` it is `...tyba.ui`.
- Modules depend on each other through type-safe project accessors (`projects.sharedLogic`).
- Compose libraries come from the version catalog (`libs.compose.*`). `compose.desktop.currentOs` stays, because it is not deprecated and picks the host's Skia.
- The JDK, `compileSdk`, `minSdk` and `targetSdk` are catalog versions (`jdk`, `android-*`).
- `scripts/migrate-shared-modules.sh` applies the rename to a branch cut before it.

## Alternatives
- **Keep `:core` and `:ui`.** This is what ADR 0064 chose. The split was already right, but the names were the one thing still different from every guide.
- **Rename the packages too.** Nothing external pins them: sync messages carry explicit `@SerialName`s and `tyba-extensions` imports only `extension-api`. Even so, it would touch about 600 files and conflict with every open branch, so it is better done later as a separate change, if ever.
- **A `build-logic` convention plugin for the shared Kotlin and Android setup.** Four modules repeat five lines. Catalog versions remove the duplicated numbers without a second build to keep in step with AGP's KMP DSL.

## Consequences
- Gradle task paths change (`:sharedLogic:jvmTest`, `:sharedUI:jvmTest`). Earlier ADRs, feature plans and the changelog keep the old names as written.
- An open branch runs `sh scripts/migrate-shared-modules.sh`, commits, then merges `dev`. Git's rename detection carries most of its edits across.
- The directory name and the package tail differ for the two shared modules, which ADR 0077 already accepts for navigation.
