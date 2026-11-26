# How extensions can claim URLs

Research for GitLab issue #13 (part of #3). Status: findings and a recommendation, no code changed, no ADR written.

## Question

To open a link found in a video description inside the app, the app must know which extension handles that URL. The extension API (`:extension-api`, `API_VERSION = "1.16.0"`) has no such method today. Compare a declarative URL pattern list in the manifest with a `resolveUrl` call into the extension, and check what the existing extensions need and how ADR 0002, 0003 and 0005 constrain the choice.

## What exists today (from the repo)

- `extension-api/src/commonMain/kotlin/Api.kt`: `Manifest` has `id, name, version, minApi, domains, capabilities, userDomains, segmentSources, icon, idSpace, settings, strings, sources`. Nothing about URLs. `Item`/`Detail` carry `description: String?` (lines 155, 174), so link text reaches the host as plain text.
- **Precedent already in the API.** ADR 0002, "API 1.10.0": optional `resolvePlaylist(url) -> PlaylistRef | null`, "null when the link is not this source's". It needs no capability and no `minApi` bump: the host checks that the function exists (`sharedLogic/src/commonMain/kotlin/extension/Runtime.kt:119-120`, with the comment "extensions before API 1.10.0 lack resolvePlaylist; calling it would be a JS error, not 'not mine'").
- The host side of that precedent is `Library.resolvePlaylistLink` (`sharedLogic/src/commonMain/kotlin/library/SyncedPlaylists.kt:18`): it loops over every installed extension, calls `resolvePlaylist(link)`, returns the first non-null `(extensionId, ref)`, and if an extension recognised the link but then threw (private or deleted playlist), it surfaces that error instead of "nobody knows this link". So the "ask each extension in turn" model is implemented and tested (`SyncedPlaylistsTest`, `ApiV14Test`).
- Sandbox (ADR 0002): extensions run in QuickJS and can only use `http` (limited to `domains` plus user grants), `html`, `json`, `store`, `settings`, `grants`. A `resolveUrl` call that only parses the string needs no network.
- `sources` (API 1.14.0): the host appends the source id as a last argument to every call, so a new call must follow that rule (`resolveUrl(url, source)`), as `resolvePlaylist` already does (`tyba-extensions/sdk/tyba.d.ts:92`).

## What the sibling repo needs (`../tyba-extensions`, available)

Manifests read from `extensions/*/manifest.json`; `sdk/tyba.d.ts` read for the typed surface.

| Extension | `domains` | `userDomains` | Has `resolvePlaylist` today | Notes for URL claiming |
|---|---|---|---|---|
| youtube | youtube.com | yes | yes (gated by `playlistIdOf(url)`) | Has the id parsers in `src/ids.ts`; would need `youtu.be`, `m.`, `music.`, `/shorts/`, `/live/`, `/channel/`, `/@handle` shapes. `youtu.be` is not in its `domains`, which only matters if it must fetch it (it need not: the short link carries the id). |
| youtube-music | youtube.com | no | no | Shares `idSpace: "youtube"` with youtube; both would claim `youtube.com/watch?v=`. Needs a tie-break (see Option B cons). |
| peertube | `[]` | yes | no | The hard case: instance hosts are the user's grants, not signed. Any `https://<host>/w/<id>` on a granted host is claimable; a static pattern cannot list them. |
| twitch, kick, odysee, bilibili, bilibili-tv | fixed | no | bilibili only | Fixed hosts, simple path shapes. |

Takeaways:
- Every extension already contains the URL-parsing knowledge (ids, `playlistIdOf`, `watchUrl`, `channelUrl`), because it must build and read its own URLs. A `resolveUrl` re-uses that code; a manifest pattern list duplicates it in a second, weaker form (regex) that can drift from the code.
- Two of eight extensions (youtube, peertube) are `userDomains: true`; for peertube the set of hosts is only known at runtime.
- Only bilibili and youtube implement `resolvePlaylist`; the rest would each need one new function (a few lines each, mostly delegating to their existing id parsers).

## Option A: declarative pattern list in the manifest

Sketch: `Manifest.urls: [{host, pathPattern, kind?}]`, matched by the host without running any JS.

Pros:
- No JS runtime start per URL: cheap to match a description with 30 links, works while extensions are not loaded, easy to render a "this link opens in X" hint.
- Covered by the signature (ADR 0003: the signature covers the manifest), so a repo cannot change claims without re-signing.
- Static, auditable: a user or reviewer can see what an extension claims.

Cons:
- Needs a pattern language the host must define, version and test (glob? regex? RE2 vs JS regex semantics differ between host and extension code). Today the manifest has no pattern language at all.
- Duplicates logic already in the bundle; two sources of truth per extension.
- **Does not fit ADR 0005.** `userDomains` hosts (PeerTube instances) are granted per device and "a repo update can't add, see or remove them". A signed manifest cannot list them. It would need a special case such as a `$userDomains` placeholder that the host expands from grants, and still cannot tell a PeerTube host from any other granted host without extension-specific path knowledge.
- Matching is only a claim, not a resolution: the host still needs a second step to turn the URL into an item/creator/playlist id (the extension must parse it anyway). So the list is an extra step, not a replacement.
- Cannot express short links that redirect, or id forms that need a request to classify.
- Adding fields is additive and needs no `minApi` bump, but the pattern semantics become permanent API surface (ADR 0002: additive-only within a major).

## Option B: a `resolveUrl(url)` call into the extension

Sketch (mirrors `resolvePlaylist`): optional `resolveUrl(url, source?) -> UrlTarget | null`, where `UrlTarget` is a small tagged result such as `{kind: "item" | "creator" | "playlist", id, ...}`; `null` means "not mine". The host asks installed extensions in turn, like `resolvePlaylistLink` does.

Pros:
- Proven shape in this codebase: same guard (`implements("resolveUrl")`), same "null is not mine" convention, same error-surfacing rule, same `sources` trailing argument. Lowest design risk.
- One source of truth: the extension's own id parsers.
- Handles `userDomains` (peertube checks the URL host against `grants.domains`), redirects and shorteners (the call may use `http`, within the allowlist), and extensions with several `sources`.
- No pattern language to design; sandbox unchanged (ADR 0002): no new host capability.
- Additive: no `minApi` bump needed (host checks the function exists); older extensions simply never claim.

Cons:
- Runs JS per candidate URL per extension: a description with many links could start every extension's runtime. Mitigation: resolve lazily on tap, not on render.
- The host cannot show "opens in X" styling before the user acts, unless it resolves eagerly.
- Two extensions may claim the same URL (youtube and youtube-music share `idSpace`); the host needs a deterministic tie-break (the source of the current item, `idSpace` match, or installation order).
- A slow extension can delay resolution; needs a timeout (the host bounds memory at 64 MB per ADR 0002; a time limit was not checked in this research).
- An extension can claim URLs outside its `domains` (a claim is not a fetch, so the allowlist is not breached, but it is broader than the manifest shows). Acceptable while the call has no side effects beyond `http` on allowed hosts.

## Option C: hybrid (not recommended as a first step)

Optional manifest `urlHosts: ["youtu.be", ...]` as a cheap pre-filter, then `resolveUrl` confirms. Worth it only if lazy resolution proves too slow. It adds the cost of A (a second, signed list kept in step with the code) to the cost of B. It can be added later without breaking B.

## How other systems handle it (concepts only; no code or setups reused)

Based on general knowledge of these systems' public designs. I did not fetch their docs for this note, so details are unverified: check the owner's docs before citing them in an ADR.

- **Declarative claim, host-side matching:** Android intent filters and web-extension match patterns let an app or extension register URL patterns in its manifest; the OS or browser matches and dispatches. Strength: cheap and inspectable. Cost: a pattern language the platform owns forever, and conflicts resolved by a chooser or priority rules.
- **Imperative claim, plugin decides:** media downloaders built from per-site extractors let each extractor expose a "do you handle this URL?" check, backed by a regex plus code; the host tries extractors in order. Strength: full logic for odd URL shapes. The regex is the extractor's own code, not a host-interpreted manifest field.
- **Hybrid:** URI-handler APIs in editor-style plugin hosts activate a plugin on a registered scheme or authority, then hand it the full URI to interpret.
- Common lessons: (1) claims conflict, so every system needs a tie-break policy; (2) a pattern language is hard to keep stable; (3) systems with user-defined hosts (self-hosted or federated) end up needing the code-decides path.

## Interaction with the ADRs

- **ADR 0002 (format, sandbox, additive API):** B follows the 1.10.0 pattern exactly (optional function, no capability, no `minApi` bump, `sources` trailing argument). A adds a manifest field plus a host-defined pattern language, both permanent. Either is a legal additive minor bump (1.17.0); B adds less surface. No contradiction in either, so no new ADR is strictly forced, but a short one extending 0002 would be the right place to record the `UrlTarget` shape.
- **ADR 0003 (trust, signing, domain re-approval):** A is covered by the signature, but a changed claim list is not a domain increase, so it would not trigger re-approval: a repo update could silently widen which URLs an extension intercepts. B keeps claims in signed bundle code, equally covered. Neither puts source or scraping code in this repo (AGENTS.md): the host side is generic dispatch. A claimed URL leads only to requests on the extension's `domains` plus grants, so ADR 0003's guarantee holds.
- **ADR 0005 (user-granted domains):** the decisive one. Grants are device-local and invisible to repo updates, so a signed pattern list cannot name them. A needs a special placeholder and still cannot decide the path shape; B reads `grants.domains` directly. Ids from such extensions embed the host (`host/...`), which `resolveUrl` can produce naturally.

## Recommendation

Option B: add an optional `resolveUrl(url, source?) -> UrlTarget | null` in API 1.17.0, modelled on `resolvePlaylist` (which can later be treated as the playlist case of it, kept for compatibility).

Reasons: it reuses a pattern already implemented and tested in `:sharedLogic`; it is the only option that works for `userDomains` extensions (PeerTube) without special cases; it keeps one source of truth per extension; it needs no `minApi` bump and leaves older extensions loading.

Decisions to settle before implementing:
1. `UrlTarget` shape: reuse `Item`/`CreatorRef`/`PlaylistRef` refs vs a new tagged type.
2. Resolve lazily on tap, with a per-call time limit and a host-side cache of recent results.
3. Tie-break when several extensions claim a URL (suggest: same `idSpace` as the current item's source, else installation order).
4. Whether `resolvePlaylist` stays separate (suggest yes, no breakage).
5. Revisit option C only if measured resolution cost matters.

## Gaps

- Other systems' details are from general knowledge, not fetched primary sources.
- Per-call time limits for extension calls were not checked in `:sharedLogic`.
- Which URL shapes each extension should claim was inferred from manifests and `ids.ts`, not tested against real descriptions.
