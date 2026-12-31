# desktop-webview

Rules for work on the desktop web engines; the root `AGENTS.md` still applies.

- The `WebViewBackend` of the desktop, which `desktopApp` and `harness` share: one driver per system (`WebKitGtkDriver.kt`, `WebView2Driver.kt`, `WkWebViewDriver.kt`), the helper process they run in and its JSON protocol. A plain `kotlin("jvm")` module, package `io.gitlab.marcosfariasdev.tyba.desktop.webview`.
- It depends only on `sharedLogic`, never on Compose, Koin or `desktopApp`, so the harness stays a small command line tool (`ArchitectureTest.desktopWebViewIsSharedByTheDesktopAppAndTheHarness`). Only `DesktopWebViewBackend` is public.
- The helper starts by the name of its main class, on the class path of the process that starts it. `scripts/package/WebViewSmoke.java` names that class and writes the protocol by hand: change all three together. The packages keep every class under `io.gitlab.marcosfariasdev.tyba` (`app/desktopApp/proguard-rules.pro`), and the JDK modules a driver needs go in `runtimeModules` in `app/desktopApp/build.gradle.kts`.
- `WebView2Loader.dll` comes with the Windows package (`app/desktopApp/build.gradle.kts`), which hands its path over in `tyba.webview2`; the harness's user names it.
- Tests drive fakes of the native bindings and shell scripts in place of the helper; no job but the nightly packages opens a real engine ([docs/testing.md](../../docs/testing.md#desktop-packages)).
- The app's sessions last and the harness's do not (`keepsSessions`): what a driver keeps outside the storage folder it is given must honour that.
- Its coverage counts under `desktopApp`'s floor, whose package it shares. How a session works: [docs/extensions.md](../../docs/extensions.md), and per system [docs/platforms.md](../../docs/platforms.md).
