# 0016: Extensions claim URLs through an optional resolveUrl call

Status: accepted, 2026-11-19. Extends [0002](0002-extension-format.md). Research: [extension-url-claiming](../research/extension-url-claiming.md) (#13); feature: #14.

## Context
Links in descriptions, channel descriptions and community posts should open inside the app when an installed extension knows them (a video, a channel, a playlist). The host has no scraping code (ADR 0003), so only the extension can tell what a URL names. PeerTube instance hosts are user grants (ADR 0005) that a signed manifest cannot list. YouTube and YouTube Music share an `idSpace` and both know `youtube.com/watch?v=`.

## Decision
- The bundle may implement `resolveUrl(url, source?)` -> `UrlTarget | null`, in the `resolvePlaylist` (API 1.10.0) pattern: `null` means "not mine"; a throw means "mine, but it failed" (private, deleted) and the host shows that reason with an Open in browser action.
- `UrlTarget` is `{kind, id, timeSeconds?}`. `kind` is `item`, `creator` or `playlist`; `id` is what `detail`/`streams`, `creator` or `playlist` take. `timeSeconds` is a start time the link carries (`t=`), for items. A kind the host does not know reads as `other`, which the host treats as unclaimed.
- No capability and no `minApi` bump: the host checks the function exists. An extension without it claims nothing.
- The host resolves lazily, on tap, never on render: each installed extension in turn, at most 3 s for the whole tap, with a per-session cache of answers.
- Tie-break when several extensions claim a URL: the one whose `idSpace` (or id, without one) matches the current item's source wins; otherwise installation order.
- `resolvePlaylist` stays as it is; the import dialog keeps using it.
- A claim is not a fetch: the call may use `http` only within the extension's `domains` and grants, as every call.

The shape (the extension SDK copies it):
```ts
type UrlKind = "item" | "creator" | "playlist";
interface UrlTarget { kind: UrlKind; id: string; timeSeconds?: number | null }
// Extension gains:
resolveUrl?(url: string, source?: string): Promise<UrlTarget | null>;
```

## Alternatives
- **A URL pattern list in the manifest.** Cheap to match and signed, but it needs a pattern language the host owns forever, duplicates the parsers every bundle already has, and cannot name user-granted hosts (ADR 0005).
- **A manifest host list as a pre-filter, then `resolveUrl`.** Adds the cost of both; can be added later without breaking this if lazy resolution proves slow.

## Consequences
- The host cannot style a link as "opens in X" before the tap; every link looks the same until tapped.
- An extension can claim URLs outside its `domains`; this is accepted because claiming only leads to calls on its own allowlist.
- The extension implementations (YouTube, YouTube Music, Bilibili, PeerTube...) land in `tyba-extensions`.
