# 0002: Modules follow the recommended KMP layout, with Koin for dependency injection

Status: accepted

## Context
AGP 9 no longer lets the KMP plugin share a module with `com.android.application`, so each entry point gets its own module over shared KMP libraries. Every module needs the same Kotlin and Android setup. Screens need platform services (player engine, OS auth).

## Decision
- Each entry point is its own module over shared KMP libraries.
- `commonMain` is platform-neutral, without JDK APIs (`java.*`, `javax.*`), and uses multiplatform libraries. Per Kotlin's docs, `expect`/`actual` holds small stateless functions; a platform service with state or dependencies is a `commonMain` interface the platform Koin module binds, faked in `testing`. No `expect` types (Room's constructor aside) or `expect` service factories; `ArchitectureTest` checks.
- The default hierarchy template applies, plus `jvmSharedMain`, the intermediate source set of the JVM and Android targets (`tyba.kmp.library`), for code identical on both; code that differs stays in `jvmMain` and `androidMain`.
- Directories are relative to the module's base package, not the full package chain.
- `sharedLogic` and `sharedUI` have one package per feature (`history/`, `feed/`) with its models, repository, Koin module, ViewModel and screens; shared code in `core/`, Room entities, DAOs, converters and migrations in `database/`; `ArchitectureTest` checks.
- Shared Gradle setup lives in `build-logic` convention plugins, so a new module declares one plugin.
- Data lives in repositories, one per data type: an interface over its Room DAOs, declared in Koin.
- Koin builds the graph with its DSL, without annotations or KSP: a module per domain in `sharedLogic`, `uiModule` in `sharedUI`, a platform module per app. Classes take dependencies as constructor parameters; no facade hands out the graph. `App` takes the graph with `koinInject`, each destination its ViewModel with `koinViewModel`; no other composable reaches the container.
- Destinations keep state in a multiplatform `ViewModel` with a `SavedStateHandle`.

Modules, packages and conventions: [ARCHITECTURE.md](../../ARCHITECTURE.md).

## Alternatives
- **Mirror the full package path in directories:** a move without build or runtime gain.
- **Gradle feature modules:** not yet: every domain shares one Room `TybaDatabase`, so the gain is build time against a large move.
- **A hand-built graph:** it ran through `App`'s parameters; ViewModels would need hand-written factories.
- **`expect` factories for services:** cannot be faked or injected.
- **Hilt or Koin Annotations:** compile-time checks, but Hilt is Android-only and both need annotation processing.

## Consequences
- JDK-backed code needs a multiplatform library, an `expect` function or a Koin-bound interface before sharing.
- IDE new-package helpers do not line up with the package.
- A missing definition fails at runtime; the module tests catch it.
- `App` keeps as parameters only what an Activity or window provides.
- Nothing persisted depends on package names.
