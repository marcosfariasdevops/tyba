# 0062: The cache stands in for the source while it is fresh

Status: accepted, 2026-11-23. Builds on [0028](0028-device-sync.md) and [0031](0031-selective-sync.md). Issue #134.

## Context
The cache exists first to spare the sources: what this session, an earlier one or another device in the group already fetched should not be asked of the source again. The feed already works that way (the smart refresh waits for the group, then skips channels a peer refreshed). Elsewhere the cache only filled the screen while the source was asked anyway: a channel page always called `creator()` and its first tab page, Explore was memory-only and fetched everything at each start, and Coil's disk cache sat in the temp dir, which the Flatpak sandbox wipes when the app closes (and which is RAM on a tmpfs), so every session downloaded every image again.

## Decision
- **A fresh row is the answer.** Within its freshness window a cached page is shown and the source is not called; past it, the cached page is drawn and the fetch replaces it, as before.
  - Two synced settings under Settings › Updates › Smart updates set the windows. **Reuse pages for** (Never, 15 min, 30 min by default, 1 h, 3 h): channel tab first pages, whose cursor comes along so paging continues from the source, and Explore section first pages. **Reuse channel headers for** (Never, 6 h, 1 day by default, 1 week): channel headers and Explore's list of sections. Never brings back the old behaviour.
  - A row stamped ahead of this device's clock is not fresh.
- **Explore pages live in `channel_cache`** with the source as owner (`creatorId` empty, keys `explore:sections` and `explore:feed:<section>`). They travel with the feed cache sync type, so a device that opens Explore after a peer did is served by the peer's fetch. No schema change, so peers stay on one database version.
- **Pull-style refreshes still ask the source**: the channel page's refresh, the feed refresh rounds and every page after the first.
- **Rebuildable files go to the platform cache dir** (`Library.cacheDir`: `$XDG_CACHE_HOME/tyba`, in the Flatpak `~/.var/app/<id>/cache/tyba`; Android's `cacheDir`): images (Coil, 256 MB), converted subtitles, podcast transcripts.
- **Pruning**: once a day, `channel_cache` rows and cache files older than 30 days go.
- Search stays in memory (10 min), bounded to the 64 lists used last.

## Alternatives
- **A new table for source pages.** Cleaner name, but a schema bump makes every peer upgrade before syncing again; `channel_cache` already has the shape and the sync role.
- **Longer windows.** Explore and tabs show new uploads; 30 min keeps them close to live while a quick back-and-forth, a restart or a second device costs nothing.
- **Keep search on disk.** Repeated searches after a restart are rare, and results go stale fast.

## Consequences
- Reopening a channel or Explore within the window makes no source call, on this device or on a synced one.
- A channel's new upload can take up to the page window (30 min by default) to show on its page, unless the user refreshes; the feed is unaffected.
- The feed cache sync carries Explore pages too: a few hundred KB per source.
