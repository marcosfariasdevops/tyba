# 0158: Sandboxed multiplatform WebView for extensions

Status: accepted, 2026-12-10. Issue #584. Extends [0002](0002-extension-format.md), [0005](0005-user-granted-domains.md), [0024](0024-proxy-and-dns-over-https.md) and [0092](0092-wireguard-tunnel.md).

## Context
Extensions run inside QuickJS with Ktor `http.fetch` and `ksoup` HTML parsing ([ADR 0002](0002-extension-format.md)). Some sources require a browser DOM/JS runtime to render dynamic pages or intercept media stream requests (such as `.m3u8` and `.mpd` URLs), and others require an interactive browser session for sign-in or anti-bot cookies whose cookies and `User-Agent` must be reused by subsequent `http.fetch` calls.

Any browser runtime embedded or driven by `tyba` must preserve the extension sandbox's guarantees:
- Strict domain allowlist enforcement (`manifest.domains` plus user grants and `server` settings).
- Fail-closed `AppNetwork` routing (HTTP/SOCKS5 proxy, DNS-over-HTTPS, WireGuard tunnel, and public-only DNS) without bypassing the proxy or leaking system DNS.
- Per-extension storage and cookie isolation.
- Zero portable package bloat ([ADR 0106](0106-windows-and-macos-portable-packages.md)): use each operating system's native WebView engine rather than bundling Chromium/JCEF.

## Decision

### API 1.39.0 (`Capability.WEBVIEW`)
- `Capability.WEBVIEW` (`"webview"`): declared in `manifest.json` when an extension needs WebView access; requires `minApi` `1.39.0` or newer.
- Optional `Manifest.webViewUrl`: optional starting URL for interactive sessions; when omitted, interactive sessions open `https://<first-allowed-domain>` (or the extension's `server` setting URL). Must be `http(s)` and, when `domains` is non-empty, permitted by `domains`.
- New `:extension-api` models: `WebViewRequest`, `InterceptedRequest`, `WebViewCookie`, and `WebViewResult`.
- When `Capability.WEBVIEW` is declared on a `1.39.0+` manifest, QuickJS exposes a frozen `globalThis.webview` object (`undefined` otherwise):
  - `webview.load(url, opts?)`: loads an allowlisted URL off-screen with optional `headers`, `waitForSelector`, `script`, `intercept` URL patterns, and `timeoutMillis` (capped at `CALL_TIMEOUT_MILLIS`), returning `WebViewResult`.
  - `webview.cookies(url)`: returns non-expired cookies matching an allowlisted URL from that extension's isolated jar.
  - `webview.userAgent()`: returns the extension's captured `User-Agent`, or `null`.
  - `webview.clearCookies()`: clears that extension's isolated cookie jar and `User-Agent`.
- Interactive WebView sessions open from the extension's page in Settings (`ExtensionPage`) on user action, load the allowlisted starting URL in a visible in-app window, and sync the resulting cookies (propagating deletions/clears) and `User-Agent` back into the extension's isolated jar on close.

### Strict Domain Allowlist & Sandboxing
- `WebViewPolicy` enforces the extension's allowlist (`manifest.domains` + usable grants + `server` settings) across every layer:
  1. QuickJS host calls (`webview.load`, `webview.cookies`) validate URLs before invoking any backend (`http`/`https` only, no `userInfo`, host matched by `hostAllowed` or exact `server` host).
  2. Native WebView navigation and sub-resource hooks block non-allowlisted navigations, redirects, sub-resources, popups (`new window` ignored), and non-HTTP schemes (`file://`, `content://`, `intent:`, `javascript:`, `data:`).
  3. The loopback proxy (`LoopbackProxy` / `WebViewProxy`) enforces `allowHost` on every `CONNECT` and plain-HTTP request and rejects disallowed hosts with `403 Forbidden` before dialing.
  4. Backend results (`intercepted` requests and `cookies`) are filtered again by `WebViewPolicy` in `sharedLogic` before reaching QuickJS or disk. An `intercept` regex gets 50 ms per URL; a match past that budget counts as no match.

### Fail-Closed `AppNetwork` Routing via `LoopbackProxy`
- Every WebView session runs behind a per-session `WebViewProxy` (`LoopbackProxy` on `127.0.0.1` with a random per-run Basic `Proxy-Authorization` credential).
- `WebViewProxy` dials upstream through `dialWebViewUpstream`:
  - Checks `AppNetwork.ensureTunnel()` first so an active-but-down WireGuard tunnel fails closed (`TunnelDownException`).
  - Uses `AppNetwork.proxy()` when an HTTP/SOCKS5 proxy or WireGuard tunnel is active (`dialLikeApp`).
  - Otherwise resolves names through `PublicOnlyDns` backed by `AppNetwork.lookup` so DoH applies and public domains cannot DNS-rebind to loopback or LAN addresses.
- Each native backend configures its proxy settings with implicit loopback bypasses removed where applicable and answers proxy authentication challenges strictly for `127.0.0.1` with realm `"tyba"`.

### Per-Extension Cookie & Storage Isolation
- WebView disk state lives under `<cacheDir>/webview/<sanitizedExtensionId>`.
- Synchronized cookies and `User-Agent` are stored per extension in device-only preferences (`device.ext.<id>.webview.cookies` and `device.ext.<id>.webview.userAgent`), excluded from device sync and unencrypted backups.
- `CookieJarHttp` wraps the extension's HTTP fetcher inside `AllowlistedHttp` when `Capability.WEBVIEW` is enabled, automatically sending matching cookies and `User-Agent` on `http.fetch` calls and persisting `Set-Cookie` updates (including deletions).
- Uninstalling an extension, removing its repo, or tapping "Clear browser data" wipes its cookies, `User-Agent`, and native WebView storage directory.

### Native Multiplatform Backends
- **Android**: `android.webkit.WebView` with `androidx.webkit` `ProxyController` (`removeImplicitRules()`) and `ProfileStore` multi-profile isolation when available, serialized with a mutex when falling back to shared cookie/proxy state.
- **Linux (Desktop & Flatpak)**: `WebKitGTK` 6.0 (or 4.1 fallback) loaded via JNA inside an isolated child JVM process so GTK4/GTK3 never collides with AWT/Swing; the Flatpak runtime moves to `org.gnome.Platform` `51` so WebKitGTK 6.0 is available from the runtime without bundling a browser.
- **Windows**: Edge `WebView2` driven via PowerShell STA (`Add-Type` WinForms + `WebView2Loader.dll` COM interop) inside the isolated helper process with per-extension `userDataFolder` and `--proxy-server`.
- **macOS**: `WKWebView` + `Network.framework` (`nw_proxy_config_create_http_connect` + credentials) driven via `osascript` JXA Objective-C bridge inside the isolated helper process with per-extension `WKWebsiteDataStore`.

## Alternatives
- **Bundling JCEF or Chromium.** Rejected: adds >100 MB per platform and breaks portable packaging size goals ([ADR 0106](0106-windows-and-macos-portable-packages.md)).
- **Sharing a single global browser cookie store across extensions.** Rejected: leaks session cookies between untrusted or separate extensions.
- **Direct proxy configuration without `LoopbackProxy`.** Rejected: native WebViews cannot speak SOCKS5 authentication, DoH, or `AppNetwork` WireGuard failover directly.

## Consequences
- Extensions declaring `Capability.WEBVIEW` require `minApi` `1.39.0` and an available OS WebView engine at runtime; older hosts refuse them with an update prompt.
- Linux desktop users running outside Flatpak need `webkitgtk-6.0` (or `webkit2gtk-4.1`) installed by their distribution; Windows users need the system WebView2 runtime; macOS provides `WKWebView` as part of the OS.
- Desktop interactive/headless WebView sessions run in a short-lived helper JVM process, allowing hard timeout termination and avoiding GUI toolkit conflicts in the main AWT process.
