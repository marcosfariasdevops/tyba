# channel-polish: grill

Features (user request, 2026-11-17):
1. Channel page tabs, incl. Lives and Community.
2. Members-only videos tagged with an outline and a lock icon.
3. Subscribing shows existing categories (Groups) and a create-new button, so a new subscription gets a category upfront.
4. No layout shift on load: placeholders filled in place on first load; a cache so a second opening shows cached content and updates.

## Facts found in the repo

- `ui/src/commonMain/kotlin/ChannelScreen.kt` has no tabs; it lists uploads via `library.channelUploads`, header from `library.channelInfo`.
- `extension-api/src/commonMain/kotlin/Api.kt` (API_VERSION 1.1.0): `Item` has no members-only flag; no creator-tab or post types.
- "Categories" are library Groups (`core/.../library/Groups.kt`); a channel can be in several groups (PRD).
- Subscribe is a single button calling `Library.subscribe` (`core/.../library/Browse.kt:68`).
- Extensions live in `~/Projects/tyba-extensions` (TS, `sdk/tyba.d.ts` mirrors the API; youtube + peertube; has a `dev` branch). No source/scraping code in tyba (ADR 0003).

## Questions and answers

Q1 Extension side in scope? Yes: both repos. Order: API contract in tyba first, then the YouTube extension in tyba-extensions, then the UI.
Q2 Which tabs? Videos, Shorts, Lives, Playlists, Community; a tab shows only when the extension reports content for it; Videos is the default.
Q3 Community scope? Read-only post cards: text, images, like/comment counts, embedded-video links that open the video. Polls show static results. No voting, no comment threads.
Q4 Members-only? Outline + lock everywhere an item card appears (channel, feed, search); still clickable; a clear "Members only" message if streams fail.
Q5 Subscribe picker? Dialog with group checkboxes (multi-select) + "New group" inline create that ticks it + Subscribe. Subscribing with none ticked is allowed. Same dialog on every subscribe entry point.
Q6 Cache? Persistent (local DB), survives restarts; channel header + first page of each tab; shown instantly, then refreshed in place. Skeletons sized like the real header, tabs and cards on channel, feed and search.

## Assumptions (not asked; planner applies)

- Cache refreshes on every open (stale-while-revalidate); no TTL. Only the first page of each tab is cached; "load more" always hits the extension.
- Extensions without the new capabilities keep working: old manifests (minApi 1.0.0) still load; missing tabs are hidden; members-only defaults to false.
- The tyba-extensions work is its own branch/batch in that repo; tyba UI work can proceed against the contract using the harness/fake extension.
- Peertube extension is untouched except what the contract forces (it reports no new tabs).
