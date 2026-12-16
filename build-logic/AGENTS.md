# build-logic

Rules for work on the Gradle build; the root `AGENTS.md` still applies.

- Shared Gradle setup (plugins, JDK, `jvm()`, Android SDK levels, namespace) lives in the convention plugins `tyba.kmp`, `tyba.kmp.library`, `tyba.jvm` and `tyba.android.application` ([ADR 0002](../docs/adr/0002-module-layout-and-di.md); the full list is in [ARCHITECTURE.md](../ARCHITECTURE.md#conventions)). Put a setting here when more than one module needs it.
- The build runs with the configuration cache and Isolated Projects: a build script never reaches into another project, and reads repo files through `layout.settingsDirectory`. [docs/build-performance.md](../docs/build-performance.md) lists the settings and the measurements behind them; measure before and after a build change (`--profile`).
- `build-logic` is its own build: CI adds its spotless, detekt and test tasks when it changes ([docs/testing.md](../docs/testing.md)).
