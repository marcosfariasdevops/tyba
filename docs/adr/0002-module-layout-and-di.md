# 0002: Modules follow the recommended KMP layout, with Koin for dependency injection

Status: accepted

## Context
AGP 9 no longer lets the Kotlin Multiplatform plugin share a module with `com.android.application`, so the recommended structure puts each entry point in its own module over shared KMP libraries. Every module also needs the same Kotlin and Android setup. The shared modules compile for the JVM and Android today, and screens need a few platform services (player engine, camera scanner, OS auth, background reach).

## Decision
- Each entry point is its own module over shared KMP libraries.
- `commonMain` is platform-neutral and holds no JDK API (`java.*`, `javax.*`), as the Kotlin Multiplatform docs recommend. Platform code lives in `androidMain` and `jvmMain` behind `expect`/`actual` functions or interfaces, and common code uses multiplatform libraries. A Konsist rule rejects JVM imports in every common source file.
- The default hierarchy template applies, plus one custom group: `jvmSharedMain`, an intermediate source set of the JVM and Android targets (`tyba.kmp.library`), for an `actual` that is byte for byte the same on both. The measured duplication was 13 pairs in `:sharedLogic` (589 lines) and 1 in `:sharedUI` (18 lines), moved with the Android copies deleted. `commonMain` stays platform-neutral and `jvmSharedMain` may use JDK API. A pair that differs stays in `jvmMain` and `androidMain`.
- Directories are relative to the module's base package, not the full package chain.
- Shared Gradle setup lives in `build-logic` convention plugins, so a new module declares one plugin; `tyba.compose` adds Compose to a module that draws UI.
- Koin builds the graph with its DSL, without annotations or KSP: a module per domain in `sharedLogic`, the UI module in `sharedUI`, a platform module per app. The entry points call `startKoin`; `App` takes the graph with `koinInject` and passes it down, and no other composable reaches the container.

Modules, packages and conventions: [ARCHITECTURE.md](../../ARCHITECTURE.md).

## Alternatives
- **Mirror the full package path in directories:** a mechanical move of about 600 files for no compile-time or runtime difference.
- **A hand-built graph:** it grew with each platform object, ran through `App`'s parameters and `CompositionLocal`s, and ViewModels would need hand-written factories.
- **Hilt or Koin Annotations:** compile-time checks, but Hilt is Android-only and both need annotation processing.

## Consequences
- JDK-backed code needs a multiplatform library or an `expect`/`actual` pair before it can be shared.
- IDE new-package helpers do not line up with the package; navigation goes through the declaration or file name.
- A missing definition fails at runtime; the module tests catch it in CI.
- `App` keeps as parameters only what an Activity or window provides; a screen's needs show in its signature.
- Nothing persisted depends on package names.
