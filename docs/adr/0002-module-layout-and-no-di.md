# 0002: Modules follow the recommended KMP layout, with no DI framework

Status: accepted

## Context
AGP 9 no longer lets the Kotlin Multiplatform plugin share a module with `com.android.application`, so the recommended structure puts each entry point in its own module over shared KMP libraries. Every module also needs the same Kotlin and Android setup. The shared code is JVM-based on both targets, and screens need a few platform services (player engine, camera scanner, OS auth, background reach).

## Decision
- **Modules:** `:extension-api` (the extension contract, Apache-2.0), `:sharedLogic`, `:sharedUI`, `:androidApp`, `:desktopApp`, `:testing`, `:harness`, `:baselineprofile`. `:desktopApp` is a plain `kotlin("jvm")` module with `src/main` and `src/test`. `ARCHITECTURE.md` has the dependency table.
- **Packages:** `io.gitlab.marcosfariasdev.tyba.sharedlogic`, `...sharedui` (resources in `...sharedui.resources`), `io.gitlab.marcosfariasdev.tyba` for `:androidApp` and `...tyba.desktop` for `:desktopApp`. A source file's directory is its package relative to the module's base package (`sharedLogic/src/commonMain/kotlin/library/Database.kt`), never the full `io/gitlab/...` chain.
- **Targets:** the shared modules target `jvm()` and Android only. `commonMain` may use JDK APIs Android also ships, `java.io.File` included. A non-JVM target (iOS, native, wasm) is its own change that first moves JDK-backed code behind `expect`/`actual`.
- **Convention plugins** in the included build `build-logic`: `tyba.kmp`, `tyba.kmp.library` (adds the Android library target, SDK levels from the catalog, namespace `io.gitlab.marcosfariasdev.tyba.<lowercase project name>`), `tyba.jvm` and `tyba.android.application`. A new shared module is `plugins { id("tyba.kmp.library") }` and nothing else. The JDK and SDK levels are catalog versions, Compose libraries come from the catalog, and modules depend on each other through type-safe project accessors (`projects.sharedLogic`).
- **No DI container.** Entry points (`MainActivity`, `Main.kt`) build the graph once. `App`, the screens and the platform interfaces take what they need as parameters or, for the whole tree, through a `CompositionLocal` (`LocalPlayerUi`, `LocalDesktop`). Tests build the same graph with `testLibrary(...)` and `AppFixture` from `:testing`.

## Alternatives
- **Mirror the full package path in directories:** a mechanical move of about 600 files for no compile-time or runtime difference.
- **Everything behind `expect`/`actual` now:** dozens of files for a target no plan needs, and an interface hop at every call site.
- **An intermediate `jvmSharedMain` source set:** with two JVM targets it holds exactly what `commonMain` holds.
- **Koin or another container:** a service locator over a graph of one `Library`, resolved at runtime where the compiler cannot check it.

## Consequences
- Shared code uses the JDK freely; portability would be a refactor, not a style rule, and a new target needs a new decision.
- IDE new-package helpers do not line up with the package; navigation goes through the declaration or file name.
- `App` carries the union of what the entry points can provide; defaults keep tests and both entry points calling it. What a screen uses is visible in its signature.
- Gradle task paths are `:sharedLogic:jvmTest`, `:sharedUI:jvmTest`. Nothing persisted depends on package names: sync messages carry explicit `@SerialName`s.
