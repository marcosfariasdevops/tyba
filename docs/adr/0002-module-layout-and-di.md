# 0002: Modules follow the recommended KMP layout, with Koin for dependency injection

Status: accepted

## Context
AGP 9 no longer lets the KMP plugin share a module with `com.android.application`, so each entry point gets its own module over shared KMP libraries. Every module needs the same Kotlin and Android setup. Screens need a few platform services (player engine, camera scanner, OS auth, background reach).

## Decision
- Each entry point is its own module over shared KMP libraries.
- `commonMain` is platform-neutral and holds no JDK API (`java.*`, `javax.*`). Platform code lives in `androidMain` and `jvmMain` behind `expect`/`actual` functions or interfaces, and common code uses multiplatform libraries.
- The default hierarchy template applies, plus one custom group: `jvmSharedMain`, an intermediate source set of the JVM and Android targets (`tyba.kmp.library`), for an `actual` that is byte for byte the same on both. A pair that differs stays in `jvmMain` and `androidMain`.
- Directories are relative to the module's base package, not the full package chain.
- `sharedLogic` and `sharedUI` group code by feature, one package per feature (`history/`, `feed/`, `subscriptions/`) with its models, DAO, repository, Koin module, ViewModel and screens, and shared code in `core/`; a file moves in the pull request that touches its feature.
- Shared Gradle setup lives in `build-logic` convention plugins, so a new module declares one plugin.
- Data lives in repositories, one per data type: an interface over its Room DAOs, declared in Koin.
- Koin builds the graph with its DSL, without annotations or KSP: a module per domain in `sharedLogic`, one in `sharedUI` with each feature's ViewModels (`viewModelOf`), a platform module per app. The entry points call `startKoin`; `App` takes the graph with `koinInject` and each destination its ViewModel with `koinViewModel`, and no other composable reaches the container.
- Each destination keeps its state in a multiplatform `ViewModel` exposing a `StateFlow` of its UI state, with what must survive process death in its `SavedStateHandle`; it depends on repositories, not on `Library`.

Modules, packages and conventions: [ARCHITECTURE.md](../../ARCHITECTURE.md).

## Alternatives
- **Mirror the full package path in directories:** a mechanical move for no compile-time or runtime difference.
- **Gradle feature modules:** not taken for now: every domain shares one Room `TybaDatabase`, so the gain is build time against a large move. Revisit once the packages are clean.
- **A hand-built graph:** it grew with each platform object and ran through `App`'s parameters; ViewModels would need hand-written factories.
- **Hilt or Koin Annotations:** compile-time checks, but Hilt is Android-only and both need annotation processing.

## Consequences
- JDK-backed code needs a multiplatform library or `expect`/`actual` before sharing.
- IDE new-package helpers do not line up with the package.
- A missing definition fails at runtime; the module tests catch it in CI.
- `App` keeps as parameters only what an Activity or window provides.
- Nothing persisted depends on package names.
