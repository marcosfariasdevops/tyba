# 0003: Sources are sandboxed JavaScript extensions with a versioned API

Status: accepted

## Context
Sources live outside the app, so the app ships no scraping code. Classloaded APKs cannot run in a Flatpak or be sandboxed, and some extraction needs a site's player JavaScript, so a JS engine is needed anyway. Self-hosted and federated sources need user-supplied hosts and logins, and some need a real browser.

## Decision
- An extension is one JavaScript bundle and a manifest, written in TypeScript against an SDK generated from `:extension-api`.
- Bundles run in an embedded JS engine and reach only what the host exposes; the network is limited to an allowlist of hosts.
- The API is semver: the app refuses an extension that needs a newer API, and changes within a major version are additive.
- The host, not the extension, claims URLs, holds settings and secrets (extensions read, never write) and owns sign-in through the OS web engine.
- Podcasts over RSS/OPML and Telegram channels ([ADR 0029](0029-telegram-channels-built-in.md)) are native, not extensions.
- A source only the app can run (a library or an engine of its own) is Kotlin behind the calls an extension answers. Its id has a mark no extension's can have, and it has no signature, allowlist or relay, since it ships with the app.

The specification is in [docs/extensions.md](../extensions.md).

## Alternatives
- **Compiled Kotlin (dex and jar):** powerful, but no sandbox, so the allowlist would only be advisory.
- **WASM:** sandboxed, but a heavy authoring toolchain, and the host would still provide HTML parsing.
- **A URL pattern list in the manifest for claiming:** a pattern language the host owns forever, and it cannot name user-granted hosts.
- **Bundling JCEF or Chromium:** over 100 MB per platform.
- **One shared cookie store, or a sign-in flow per extension:** leaks sessions between extensions, or a larger host feature.

## Consequences
- One artifact runs on every platform and updates are a download, not an app release.
- JS is slower than native, so hot paths are host functions.
- Extensions that need a web engine need an OS engine at runtime.
