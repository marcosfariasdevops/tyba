# Documentation

How Tyba works today, one doc per area. What it is for: [PRD](PRD.md). Why it is built this way: [ADRs](adr/README.md). What works and what does not yet: [STATE](../STATE.md).

## Start here

- [PRD](PRD.md): scope, audience and what v1 holds
- [Architecture](../ARCHITECTURE.md): modules and their dependencies
- [Glossary](../GLOSSARY.md): the terms the code and docs use
- [Platforms](platforms.md): what Tyba runs on, how each build is made, and how the interface differs

## App

- [UI](ui.md): destinations, bars, panes, dialogs, Settings and the desktop shell
- [Library](library.md): shelves and series, media links, history, tracking, covers and filters
- [Player](player.md): playback, controls, the video page, subtitles, comments and live rewind
- [Reader](reader.md): comics and books
- [Extensions](extensions.md): the sandbox, the API and signed repos
- [Downloads and archive](downloads.md): downloading streams and chapters, archiving what was watched
- [Device sync](sync.md): peer-to-peer sync between a user's own devices
- [Backup and restore](backup.md): the backup format, restore and the Mihon import
- [Network and cache](network.md): proxy, DNS-over-HTTPS, the WireGuard tunnel and the cache

## Quality and speed

- [Testing and bug hunting](testing.md): the checks, the CI jobs and the coverage floors
- [Player manual checklist](player-checklist.md): what is checked by hand on real hardware
- [App performance](performance.md): runtime speed and memory, measured
- [Build performance](build-performance.md): Gradle settings and the measurements behind them

## Contributing

- [Contributing](../CONTRIBUTING.md) and [AGENTS.md](../AGENTS.md): how work lands
- [ADR index](adr/README.md): every decision and its status
