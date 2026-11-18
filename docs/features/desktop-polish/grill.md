# Grill: desktop-polish

The user accepted every recommendation (2026-11-17).

## Q1 Window header
Undecorated desktop window. The existing `DesktopShell` header becomes the title bar: drag to move, double-click to maximize/restore, minimize/maximize/close buttons on the right, app-drawn resize edges (undecorated Compose windows lose DE resize). Android unchanged.

## Q2 Player control bar
One bottom overlay like typical players: seek bar on top, one row below it. Left: play/prev/next, volume, time. Right: captions, gear (speed/quality), queue, fullscreen. Shared gradient; fades as one unit.

## Q3 Playlists
New `playlists` + `playlist_items` tables. Built-in "Liked" and "Watch later" playlists (not deletable or renameable). Player and item overflow menus get a like toggle, a watch-later toggle and "Save to playlist…" (dialog with checkboxes + "New playlist"). Library gets a Playlists section (view, play, remove items). Playlists go into the backup.

## Q4 Source in search
Search every searchable source at once and merge the results. Each result card shows a source badge. Source chips filter the merged results; default chip "All".

## Q5 Channel matches
No extension API change. Distinct creators from the result items, plus subscriptions whose name matches the query, show as a row of channel chips above the videos. A `searchCreators` capability is out of scope.

## Q6 One search bar
On desktop the header search is the only search bar; it drives Browse and Browse hides its own field. Android keeps its in-screen field.

## Q7 Channel page
Clicking a creator name/avatar anywhere (feed, search, player, subscriptions, channel chips) opens a channel page: banner, avatar, name, subscriber count, description, Subscribe/Unsubscribe, paged uploads grid via `creator()` + `uploads()`. Sources without `CREATOR` fall back to that channel's local feed items.

## Assumptions
- Undecorated window resize: own edge handles; if a platform limitation blocks it, keep the window decorated on that platform and record why.
- Channel chips from Q5 open the Q7 channel page.
