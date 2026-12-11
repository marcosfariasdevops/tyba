# 0003: Sources are sandboxed JavaScript extensions with a versioned API

Status: accepted

## Context
Sources live outside the app, so the app ships no scraping code. Android APKs loaded by a classloader cannot run in a Flatpak or be sandboxed. Some extraction needs a site's player JavaScript, so a JS engine is needed anyway. No compatibility with other apps' plugins is required. Self-hosted and federated sources need user-supplied hosts and logins, and some sources need a real browser.

## Decision
- **Format.** An extension is one bundled `.js` plus `manifest.json` (`id`, `name`, `version`, `minApi`, `domains`, `capabilities`, and optional fields such as `sources`, `settings`, `strings`, `idSpace`, `userDomains`). Extensions are written in TypeScript against an SDK generated from `:extension-api` (`extension-api/src/commonMain/kotlin/Api.kt`, `API_VERSION` 1.39.0). The bundle sets `globalThis.extension` to an object of optional async functions returning plain JSON.
- **Sandbox.** Bundles run in QuickJS with 64 MB of memory. The host exposes only `http` (Ktor, every redirect hop checked against the allowlist, text or base64 bodies), `html`, `json`, a per-extension `store`, `settings`, `grants` and a few read-only globals. Nothing else is reachable. Podcasts over RSS/OPML are native, not an extension.
- **Versioning.** Semver. The app refuses an extension whose `minApi` is newer than the app's API. Within a major version changes are additive only; a function the host can check for (`resolveUrl`, `comments`, `series`, `pages`) needs no capability and no `minApi`. The `docs/` topic docs describe the individual calls.
- **URL claiming.** An extension may implement `resolveUrl(url)` returning `{kind, id, timeSeconds?}` or null. The host calls it lazily on tap, extension by extension, within 3 s in total, cached per session. A throw means "mine, but failed". Ties go to the extension whose `idSpace` (or id) matches the current source, then to installation order.
- **Settings.** Types `region`, `choice`, `toggle`, `text`, `secret` and `server`. `server` is an http(s) URL (IPv4/IPv6 literals and single-label LAN names allowed, matched exactly) that grants its host once the user saves it; only a manifest with `userDomains: true` may declare one. `secret` values live in the Secrets backup section (encrypted backups only), never in logs, crash reports or plain backups, and the settings screen warns when one would go to a non-private `http` host. Extensions read settings but never write them. The harness records secrets as `{{secret:<key>}}` placeholders.
- **WebView.** Capability `webview` (`minApi` 1.39.0) exposes a frozen `webview` global (`load`, `cookies`, `userAgent`, `clearCookies`) and an interactive sign-in window opened from the extension's settings page. The OS engine is used (Android WebView, WebKitGTK 6.0 or 4.1 on Linux, WebView2 on Windows, WKWebView on macOS), run in a helper process on desktop. Every layer enforces the extension's allowlist: host calls, navigation and sub-resources, and a per-session loopback proxy with a random credential that dials through the app's network (proxy, DNS-over-HTTPS, WireGuard, fail closed, public-only DNS). Cookies and the `User-Agent` are stored per extension in device-only preferences, excluded from sync and unencrypted backups, and wiped on uninstall, repo removal or "Clear browser data".

## Alternatives
- **Compiled Kotlin (dex and jar):** powerful, but no sandbox, so the allowlist would only be advisory.
- **WASM:** sandboxed, but a heavy authoring toolchain, and the host would still provide HTML parsing.
- **A URL pattern list in the manifest for claiming:** a pattern language the host owns forever, and it cannot name user-granted hosts.
- **Bundling JCEF or Chromium:** over 100 MB per platform.
- **One shared browser cookie store:** leaks sessions between extensions.
- **A sign-in flow per extension (device code, OAuth):** a larger host feature; a `secret` setting covers a password or token.

## Consequences
- One artifact runs on every platform and updates are a download, not an app release. JS is slower than native, so hot paths such as HTML parsing are host functions.
- A link cannot be styled as "opens in X" before the tap.
- One server per extension; several servers would need a list setting.
- WebView extensions need an OS engine at runtime (`webkitgtk` outside the Flatpak, WebView2 on Windows), and older hosts refuse them with an update prompt.
