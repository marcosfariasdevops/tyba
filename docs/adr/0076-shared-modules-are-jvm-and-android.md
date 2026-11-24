# 0076: The shared modules target the JVM and Android only

Status: accepted, 2026-11-24. Revisits the portability assumption of ADR 0064.

## Context
The recommended KMP structure treats a shared module as platform-agnostic. `:core` and `:ui` are not: `commonMain` reads files, opens sockets, formats `Instant` and signs with cryptography through the JDK - in `:core`, 45 files import `java.*` (39 `java.io`, 33 `java.net`, 31 `java.time`, 25 `java.security` imports); in `:ui`, 14 files do. Both targets are JVM-based (`jvm()` and the Android target), so the gate is green and nothing forces the issue today.

## Decision
- `:core` and `:ui` are multiplatform in layout, not in API surface: `commonMain` may use the JDK APIs that Android also ships, `java.io.File` included.
- The targets stay `jvm()` and Android. A non-JVM target (iOS, native, wasm) is its own change, and it moves the JDK-backed code behind `expect`/`actual` or an intermediate source set first.
- The PRD keeps iOS, Windows and macOS out of v1.

## Alternatives
- **Move every `java.*` use behind `expect`/`actual` now.** 45 files of `:core` plus 14 of `:ui`, for a target no plan needs, and every call site becomes an interface hop.
- **An intermediate `jvmSharedMain` source set.** States the truth in the build, but with two JVM targets it holds exactly what `commonMain` holds: one more source set and no check.

## Consequences
- Shared code uses the JDK freely; portability would be a refactor, not a style rule.
- Adding a native or web target needs an ADR that revisits this one.
