# 0002: Modules follow the recommended KMP layout, with Koin for dependency injection

Status: accepted

## Context
AGP 9 no longer lets the KMP plugin share a module with `com.android.application`. Modules need the same setup. Kotlin rebuilds a whole compilation on any `commonMain` edit.

## Decision
- Each entry point is its own module over shared KMP libraries. `desktop-webview` is JVM, for `desktopApp` and `harness`.
- `commonMain` is platform-neutral, without JDK APIs (`java.*`, `javax.*`). `expect`/`actual` holds small stateless functions; a platform service with state is a `commonMain` interface the platform Koin module binds, faked in `testing`. No `expect` types (Room's constructor aside) or service factories; `ArchitectureTest` checks.
- The default hierarchy template applies, plus `nonWebMain` (all targets but the web: libraries with no web artifact, as Room's runtime, SQLite and QuickJS, and the code over them), `jvmSharedMain` below it (JVM and Android; [unsupported by Kotlin](https://kotlinlang.org/docs/multiplatform/multiplatform-hierarchy.html), accepted over duplicate JDK code) and `skiaMain` (desktop and iOS, over Skia).
- Directories are relative to the module's base package, not the full package chain.
- `sharedLogic` and the UI have one package per feature (`history/`, `feed/`) with its models, repository, Koin module, ViewModel and screens; shared code in `core/`, Room entities, DAOs, converters and migrations in `database/`; `ArchitectureTest` checks.
- `sharedLogic` stays one module over one Room `TybaDatabase`. The UI splits into `ui-core`, feature modules over it alone, and the `sharedUI` shell; each has a `Res`, packages keep their names. Numbers: [build performance](../build-performance.md#feature-modules).
- Shared Gradle setup lives in `build-logic` convention plugins; a module declares one.
- Data lives in repositories, one per data type: an interface over its Room DAOs, declared in Koin.
- Koin builds the graph with its DSL: a module per domain in `sharedLogic`, `uiModule` in `sharedUI`, a platform module per app. Classes take dependencies as constructor parameters. `App` takes the graph with `koinInject`, each destination its ViewModel with `koinViewModel`; no other composable reaches the container.
- Destinations keep state in a multiplatform `ViewModel` with a `SavedStateHandle`.

Modules, packages and conventions: [ARCHITECTURE.md](../../ARCHITECTURE.md).

## Alternatives
- **Feature modules in `sharedLogic`:** every domain shares one Room `TybaDatabase`.
- **One `sharedUI`:** every edit rebuilt it whole.
- **A hand-built graph:** ViewModels would need hand-written factories.
- **`expect` service factories:** cannot be faked.
- **Hilt or Koin Annotations:** Hilt is Android-only; both need annotation processing.

## Consequences
- JDK-backed code needs a multiplatform library, an `expect` function or a Koin-bound interface before sharing.
- A Kotlin or AGP update may break `jvmSharedMain`, or `nonWebMain` without `-Pios`.
- Declarations shared across UI modules are public: Kotlin has no friend modules.
- A missing definition fails at runtime; the module tests catch it.
- `App` keeps as parameters only what an Activity or window provides.
