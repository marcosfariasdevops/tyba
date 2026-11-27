# Architecture

Kotlin Multiplatform with Compose Multiplatform ([ADR 0001](docs/adr/0001-stack.md)), in the module layout of [ADR 0064](docs/adr/0064-kmp-recommended-module-layout.md) and [ADR 0093](docs/adr/0093-shared-modules-are-sharedlogic-and-sharedui.md). The shared modules build for the JVM (the desktop) and Android; the Gradle setup they share is in the `build-logic` convention plugins.

## Modules

| Module | What it holds |
|---|---|
| `extension-api` | The contract between the app and an extension (`Api.kt`): capabilities, models, API versions. Apache-2.0, so extensions can depend on it. |
| `sharedLogic` | Everything below the UI. `library` is the Room database and `Library`, the one object the app is built around; `extension` runs extensions in QuickJS, checks signatures and trust, and fetches repos; `player` is the controller, queue, navigation and shortcuts over a platform engine; `download`, `sync` (device sync, pairing, relay), `network` (proxy, DNS-over-HTTPS, WireGuard), `trackers` (AniList, MyAnimeList), `integrations` (SponsorBlock, DeArrow, Return YouTube Dislike), `subtitle`, `lock`, `crash` and `diagnostics`. |
| `sharedUI` | Every screen, in Compose with Material 3 Adaptive, reading and writing through `Library`. |
| `androidApp` | The Android shell: activity, Media3 player engine, foreground services, notifications, QR scanner, background work. |
| `desktopApp` | The desktop shell: window frame, libmpv player engine, tray, notifications, picture-in-picture, packaging for Flatpak, Windows and macOS. |
| `testing` | Fakes shared by the tests: a fake player engine and its contract, a test `Library`, a fake tunnel, fixtures. |
| `harness` | `tyba-harness`, a CLI that records and replays an extension's HTTP traffic and signs a repo's `index.json`. |
| `baselineprofile` | Generates and measures the Android baseline profile. |

Extensions themselves live in the `tyba-extensions` repo, never here ([ADR 0003](docs/adr/0003-extension-trust.md)).

## How data moves

1. A repo's signed `index.json` lists extensions; an installed extension is a JS bundle run in QuickJS, and its HTTP goes through the app's own client, limited to the hosts it declares or the user grants ([ADR 0002](docs/adr/0002-extension-format.md), [ADR 0005](docs/adr/0005-user-granted-domains.md)).
2. `Library` calls extensions (and RSS feeds directly) to refresh subscriptions, search and resolve streams, and keeps the results in the database.
3. The UI observes `Library`'s flows; the platform shells pass `Library` down to it, with no DI framework ([ADR 0078](docs/adr/0078-no-di-framework-the-library-is-passed-down.md)).
4. The player controller in `sharedLogic` drives a platform engine (Media3 or libmpv) and writes history and progress back to `Library`.
5. Device sync exchanges database changes with the other paired devices directly, by table and with the device's choices of what it syncs ([ADR 0028](docs/adr/0028-device-sync.md), [ADR 0031](docs/adr/0031-selective-sync.md)).

## Module dependencies

<!-- mstack:begin dependencies -->
| module | stage | imports |
|---|---|---|
| `**` | alpha | - |
| `extension-api` | beta | - |
| `sharedLogic` | beta | `extension-api` (beta), `testing` (beta) |
| `testing` | beta | `extension-api` (beta), `sharedLogic` (beta) |
| `sharedUI` | alpha | `extension-api` (beta), `sharedLogic` (beta), `testing` (beta) |
| `androidApp` | alpha | `extension-api` (beta), `sharedLogic` (beta), `sharedUI` (alpha) |
| `desktopApp` | alpha | `extension-api` (beta), `sharedLogic` (beta), `sharedUI` (alpha), `testing` (beta) |
| `harness` | alpha | `extension-api` (beta), `sharedLogic` (beta) |
<!-- mstack:end dependencies -->
