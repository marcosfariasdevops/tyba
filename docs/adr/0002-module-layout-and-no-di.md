# 0002: Modules follow the recommended KMP layout, with no DI framework

Status: accepted

## Context
AGP 9 no longer lets the Kotlin Multiplatform plugin share a module with `com.android.application`, so the recommended structure puts each entry point in its own module over shared KMP libraries. Every module also needs the same Kotlin and Android setup. The shared code is JVM-based on both targets, and screens need a few platform services (player engine, camera scanner, OS auth, background reach).

## Decision
- Each entry point is its own module over shared KMP libraries.
- The shared modules target the JVM and Android only, and `commonMain` may use JDK APIs. A non-JVM target is its own decision that first moves JDK-backed code behind `expect`/`actual`.
- Directories are relative to the module's base package, not the full package chain.
- Shared Gradle setup lives in `build-logic` convention plugins, so a new module declares one plugin; `tyba.compose` adds Compose to a module that draws UI.
- No DI container: entry points build the graph once and pass it down as parameters or a `CompositionLocal`. Tests build the same graph with fakes.

Modules, packages and conventions: [ARCHITECTURE.md](../../ARCHITECTURE.md).

## Alternatives
- **Mirror the full package path in directories:** a mechanical move of about 600 files for no compile-time or runtime difference.
- **Everything behind `expect`/`actual` now:** dozens of files for a target no plan needs.
- **An intermediate `jvmSharedMain` source set:** with two JVM targets it holds what `commonMain` holds.
- **Koin or another container:** a service locator over a graph of one `Library`, resolved at runtime where the compiler cannot check it.

## Consequences
- Portability to a non-JVM target would be a refactor, not a style rule.
- IDE new-package helpers do not line up with the package; navigation goes through the declaration or file name.
- `App` carries the union of what the entry points provide, with defaults; a screen's needs show in its signature.
- Nothing persisted depends on package names.
