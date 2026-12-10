# 0153: Clickable @handle mentions resolved by extensions with Browse search fallback

Status: accepted, 2026-12-09. Issue #575. Extends [0002](0002-extension-format.md) and [0016](0016-url-claiming.md).

## Context
`LinkedText` turns web URLs and timestamps into tappable spans across descriptions, comments, community posts and page headers, but `@handle` mentions stay plain text. Because tyba keeps source-specific handle formats and lookups inside extensions ([ADR 0003](0003-extension-trust.md)), the host cannot map a `@handle` to a channel ID on its own.

## Decision
- `:extension-api` bumps to `1.36.0` with an optional bundle call `resolveHandle(handle, source?) -> UrlTarget | null`, following the same additive pattern as `resolveUrl` ([ADR 0016](0016-url-claiming.md)): no new capability and no `minApi` bump; `ExtensionRuntime.resolveHandle` checks `implements("resolveHandle")` and returns `null` when absent.
- `findLinks` in `LinkedText` detects `@handle` spans across every `LinkedText` surface when `@` appears at the start of text or after whitespace or opening punctuation, excluding email addresses (`user@domain.com`) and spans inside URLs or timestamps, and trimming trailing `.` or `-`.
- Tapping a `@handle` resolves lazily against the current `LinkContext` source through `LinkResolver.resolveHandle` (3 s wall-clock timeout and per-session LRU cache), showing the inline resolving spinner while in flight.
- A claimed `UrlTarget` opens through the same navigation path as `resolveUrl` (`ChannelRoute`, item chooser, playlist, or series). When the extension does not implement `resolveHandle` or returns `null`, the tap falls back to opening `BrowseResultsRoute` scoped to that source with `@handle` as the query.

## Consequences
- Every extension gets working `@handle` search navigation immediately without code changes, and extensions that implement `resolveHandle` open the exact channel page directly.
- Handles are scoped to the current `LinkContext` source rather than broadcast across every installed extension, avoiding ambiguous cross-platform handle collisions.
