# 0018: Comments below the video through an optional comments call

Status: accepted, 2026-11-19; where the comments show is superseded by [0020](0020-full-width-player-page.md). Extends [0002](0002-extension-format.md); takes up what [0011](0011-timed-comments.md) left out of scope. Feature: #24.

## Context
YouTube (and most sources) have comments that are not tied to a moment of the video: a ranked thread list with replies, paged by an opaque token. ADR 0011 covers only time-synced comments.

## Decision
- The bundle may implement `comments(id, cursor, source?)` -> `Page<Comment>` (API 1.18.0). `cursor` null is the first page; a `Comment.repliesCursor` passed as `cursor` returns that comment's replies, paged the same way.
- No capability and no `minApi` bump, as `resolveUrl` ([0016](0016-url-claiming.md)): the host checks the function exists. Without it the item has no comments.
- `Comment` is `{id, text, author?, publishedAtMillis?, likes?, replies?, repliesCursor?, pinned, byCreator, hearted}`. `author` is a `CreatorRef`; `byCreator` marks the video's own channel. Counts are null when the source hides them.
- The host shows them read-only in a Comments tab of the player's side panel, for on-demand items only; the first page loads when the tab opens, the next pages as the list nears its end, replies when the user expands a comment. Time-synced comments keep their own tab.
- `id` is what `detail` takes (the item id, not a part id).

## Alternatives
- **Comments inside `Detail`.** One call fewer, but every play would pay for a page most people never open.
- **A separate `replies(id, cursor)` call.** Same power; one function with the cursor carrying the thread is smaller and is how sources page replies anyway.

## Out of scope
Posting, liking and translating comments. Sorting was out of scope at first and came with API 1.21.0 (amendment below).

## Amendment 2026-11-20: comment sort orders (API 1.21.0, #42)
- An extension advertises the orders its `comments` accepts in `Manifest.commentSorts` (per source: `SourceSpec.commentSorts`): `top` and `newest`, default first. It is static manifest data, so the host knows whether to show a switch before any call. Alternative rejected: a `commentSorts()` function, one more call per item for what never changes.
- The host passes the order as a third argument of `comments`, before `source`, only when the manifest lists orders; older extensions keep `comments(id, cursor, source?)` and get no switch.
- The Comments section shows a Top/Newest switch when a source lists more than one order. Changing it starts a new list at the first page (cursors belong to one order). The last pick is remembered per source as a device-only setting; no pick or one the source no longer lists uses the first listed order.
- tyba-extensions implements it (#44); until then no source lists orders and nothing shows.

## Amendment 2026-11-24: the comment order is host-side and global (#131)
- The Top/Newest pick per source above is replaced by one global, synced setting `player.commentOrder`: Most liked, Most recent, Hearted by creator. Why: the bubbles sort the loaded comments by likes, recency or heart on the host, so an order chosen per source no longer applies. The per-source `device.ext.*.commentSort` pref is removed; a stored value is ignored.
- `commentSorts` stays in the manifest and the API unchanged. The host no longer shows a switch for it: it maps the chosen order to a source order (Most recent asks for `newest`, the others ask for `top`) and passes it only when the source lists that order, else the first listed one. A source with no `commentSorts` is asked for nothing, and the host sorts the loaded comments itself (stable, missing values last, pinned threads first). A source that gives the order is kept as it came.
- Hearted by creator filters only the pages loaded so far; it grows as more pages load.
