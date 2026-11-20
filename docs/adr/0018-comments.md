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
Posting, liking, sorting (the source's default order is used) and translating comments.
