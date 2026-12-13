# Project map

- `ARCHITECTURE.md` owns the module graph, `docs/PRD.md` owns scope, and `docs/adr/` records decisions. A new decision gets a new ADR; a changed one edits its ADR in place.
- Shared modules target desktop JVM and Android. `androidApp` owns the activity, Media3, services and background work. `desktopApp` owns the window, libmpv, tray and packaging.
- `extension-api` is the versioned extension contract. Extension sources and scraping implementations live in `tyba-extensions`. `testing` holds shared fakes; `architecture` holds the Konsist rules. `harness` handles extension HTTP record/replay and repo signing.
- Business logic and persistence placement: `mem:sharedLogic/core`. Shared screens and platform UI adaptations: `mem:sharedUI/core`.
- Build conventions and version ownership: `mem:tech_stack`. Repository conventions and semantic navigation: `mem:conventions`. Run and packaging entry points: `mem:suggested_commands`. Change verification and handoff: `mem:task_completion`.