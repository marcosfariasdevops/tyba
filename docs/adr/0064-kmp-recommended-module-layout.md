# 0064: Module layout follows the Kotlin Multiplatform recommended structure

Status: accepted, 2026-11-23. Supersedes the `:android` and `:desktop` module names in ADR 0001. Issue #137.

## Context
JetBrains changed the default Kotlin Multiplatform project structure to match AGP 9, which no longer lets the KMP plugin share a module with `com.android.application` ([recommended structure](https://kotlinlang.org/docs/multiplatform/multiplatform-project-recommended-structure.html), [AGP 9 migration](https://kotlinlang.org/docs/multiplatform/multiplatform-project-agp-9-migration.html)). Each app's entry point lives in its own module, which depends on the shared KMP libraries. Tyba already had separate entry-point modules, shared code on `com.android.kotlin.multiplatform.library`, and an Android app without `kotlin.android`. Two things still differed: the module names, and a desktop module built as a KMP module with only `jvm()`.

## Decision
- The entry-point modules are `:androidApp` and `:desktopApp`, the names the structure uses.
- `:desktopApp` is a plain `kotlin("jvm")` module with `src/main` and `src/test`. Its tasks lose the `Jvm` suffix (`compileKotlin`, `test`), and its runtime configuration is `runtimeClasspath`.
- The shared modules (`:core`, `:ui`, `:extension-api`, `:testing`) keep their names and KMP layout.

## Alternatives
- **Keep `:android` and `:desktop`.** They work, but every guide and new project now uses the `*App` names, so the build looks different from the documentation.

## Consequences
- The build, scripts, CI, the Flatpak manifest, the skills and the READMEs name the new modules. Feature plans (since removed, #305) and earlier ADRs keep the old names as they were written.
- The release APKs come out as `androidApp-<abi>-release-unsigned.apk`. The release script renames them to `tyba-<version>-android-<abi>.apk` as before.
