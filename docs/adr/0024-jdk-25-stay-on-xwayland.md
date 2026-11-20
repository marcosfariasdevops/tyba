# 0024: JDK 25 (Temurin), and the desktop app stays on XWayland

Status: accepted, 2026-11-20. Supersedes the JDK 21 of [0001](0001-stack.md).

## Context
The app was built with and bundled JDK 21. JDK 25 is the current LTS. The Flatpak also needs `--socket=x11 --share=ipc` because AWT draws only through X11, which keeps the app on XWayland: fractional scaling can blur, and X11 weakens the sandbox.

What the state of Wayland was on 2026-11-20:
- Upstream OpenJDK has no Wayland toolkit. Project Wakefield lives in `openjdk/wakefield`, with no JEP and not in JDK 25, 26 or 27.
- JetBrains Runtime 25 ships `WLToolkit`, and JetBrains IDEs use it by default from 2026.1.
- Compose Desktop draws through Skiko, whose JVM Linux backend uses JAWT and X11. Skiko has no WLToolkit support. Its only Wayland/EGL work is an open pull request for Kotlin/Native targets, not the JVM.
- The libmpv render path would also need EGL instead of GLX under Wayland. That is untested.

## Decision
- Build and bundle **Temurin 25**: `jvmToolchain(25)` in every module, the CI images, the Flatpak job and the portable JRE.
- Stay on **XWayland**. Keep `--socket=x11 --share=ipc`, and add no `--socket=wayland`.
- Bytecode targets 25 in `:extension-api` too. Its consumers are this repo's modules; `tyba-extensions` is TypeScript and does not use the jar.

## Alternatives
- **JetBrains Runtime 25 with WLToolkit.** It would allow native Wayland, but needs a patched Skiko, a `javaHome` override for the distributable and an EGL libmpv path. Rejected until Skiko supports it.
- **Stay on JDK 21.** It is supported, but gives up startup (AOT cache, JEPs 483/514/515) and memory (compact object headers, JEP 519) gains.

## Consequences
- Building needs JDK 25.
- Startup and memory can be tuned with the AOT cache and compact object headers in a later change.
- Revisit native Wayland when Skiko supports WLToolkit on the JVM (Skiko issue SKIKO-28, pull request #1224).
