# androidApp

Rules for work in the Android shell; the root `AGENTS.md` still applies.

- Only what is Android-specific lives here: the activity, the Media3 player engine, foreground services, notifications, the QR scanner and background work. Anything another platform could share goes down to `sharedUI` or `sharedLogic`.
- Package `io.gitlab.marcosfariasdev.tyba`; a file's directory is its package relative to it ([ARCHITECTURE.md](../ARCHITECTURE.md#conventions)).
- What is platform-specific in the shared graph comes from `androidModule` (`AndroidModule.kt`: the database, cache and books paths and Room's builder through `androidCoreModule`, the sync host and sockets, the network engine and the loopback proxies, the tunnel, the player engine, the download host, the tracker sign-in's loopback receivers); Android components take what they need with `get()` or `inject()` ([ADR 0002](../docs/adr/0002-module-layout-and-di.md)).
- How it behaves: [docs/player.md](../docs/player.md) (the engine), [docs/platforms.md](../docs/platforms.md) (builds, the baseline profile, the release APK). Playback changes add their hardware checks to [docs/player-checklist.md](../docs/player-checklist.md).
