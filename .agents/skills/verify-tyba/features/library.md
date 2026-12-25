# Library

Library holds what the user keeps: the collection of saved works (All works, a page per type of media, tags), the play Queue, watch History with Stats, Bookmarks grouped by channel, Downloads, and Playlists (built-in Liked, Disliked and Watch later, plus their own and imported ones).

## Sub-features

- `lib-collection`: All works, where Library opens with the room for two panes (a phone opens on tiles, `library-tile-WORKS` and one per type), with its search, status chips, sort, Statistics in the overflow (tag `collection-more`), and what to continue on top.
- `lib-media`: Music and Videos, each a page with chips for its parts (`media-part-ITEMS`), quick cards and shelves.
- `lib-queue`: Queue lists queued items.
- `lib-history`: History lists watched items, with search (the `Search history` field opens a search view; type there) and `Stats` (7 days, `30 days`, `1 year`).
- `lib-bookmarks`: Bookmarks grouped by channel. A channel card opens its bookmarks, with `Play all`.
- `lib-downloads`: Downloads, finished and in progress (the Library tab badge counts the ones in progress).
- `lib-playlists`: Playlists, the playlist page (`Shuffle`, `Sync now` for synced ones), and the FAB menu (`tag create-fab`) with New playlist, New smart playlist, New folder and Add from link.

## How to get to it (user POV)

- Choose `Library` in the top bar, then a section.

## Driving it with journey.sh

Preconditions:

- `seed showcase`, which holds queue, history, bookmark, download and playlist rows.

- **Collection.** `journeys/tracking-desktop.journey` and `journeys/tracking-phone.journey`.
- **Queue.** Commands: `library Queue`, `shot queue`.
- **History stats.** Commands: `history-stats` (`library History`, then `Stats` in the bar's overflow menu), `click 30 days`, `shot history-stats-30d`.
- **Bookmarks.** Commands: `library Bookmarks`, `expect-card Retro Bytes`, `card Retro Bytes`, `expect Play all`, `shot bookmarks-channel`.
- **Playlists import dialog.** Commands: `library Playlists`, `expect-card Disliked`, `tag create-fab`, `click Add from link`, `expect Add a playlist from a link`, `shot playlist-import`.
- **Proof.** `journeys/library-tour.journey`.

## Gotchas

- Playlist cards are found by description: use `card Retro computing`, not `click`. A playlist far down the grid may need `scroll` first.
- Downloads never run in a journey (the fake host neither fetches nor muxes). Seeded rows stay in their seeded state, so download progress is a live-path claim.
- The `3` badge on Library is three seeded in-progress downloads, not a bug.
