# 0002: Sources are sandboxed TypeScript/JS extensions

Status: accepted, 2026-11-17.

## Context
Sources live outside the app (as in Mihon), so the app ships no scraping code. Mihon's format is Android APKs loaded via a classloader, which can't run in a Flatpak or be sandboxed. YouTube extraction also needs to run the site's player JS, so a JS engine is needed anyway. No compatibility with other apps' plugins is required.

## Decision
- An extension is one bundled `.js` file plus `manifest.json`:
  - `id`, `name`, `version`, `minApi`
  - `domains`: the allowlist
  - `capabilities`: search, feed, creator, detail, streams, live
- Extensions are written in TypeScript against a typed SDK published to npm (Apache-2.0). The SDK is generated from `:extension-api`.
- They run in QuickJS (quickjs-kt). The host exposes only `http` (Ktor, limited to the manifest's `domains`), `html`, `json` and a per-extension store. Nothing else is reachable.
- The API is versioned with semver. The app refuses an extension whose `minApi` is newer than the app's API. Changes within a major version are additive only. Only a major version bump drops old extensions.
- Podcasts over RSS/OPML are native, not an extension: RSS is an open standard.

## Alternatives
- **Compiled Kotlin (dex + jar).** It's the most powerful, but has no sandbox, so the domain allowlist would only be advisory.
- **WASM.** Sandboxed and works with any language, but the authoring toolchain is heavy and the host still has to provide HTML parsing.

## Consequences
- One artifact runs on both platforms, and updates are a download, not an app release.
- JS is slower than native code. That's fine for scraping, but hot paths such as HTML parsing must be host functions.
