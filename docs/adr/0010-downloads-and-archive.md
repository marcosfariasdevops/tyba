# 0010: Built-in downloads, archive-as-you-go and chapter downloads

Status: accepted

## Context
The app needs manual downloads and "archive as you go": keep what the user watched without downloading by hand. Bundling yt-dlp would put about 1,800 extractors in the app, against the extension trust model, and on Android needs an embedded Python and a JS runtime. Comics add a different unit: a chapter is many images, and reading on the go wants the next chapters on the device and read ones gone.

## Decision
- The built-in downloader fetches the streams an extension resolved. DASH audio and video are muxed with ffmpeg on desktop and the Media3 MP4 muxer on Android. HLS/DASH manifests download on desktop only; on Android a manifest-only item is "Download unavailable". An optional desktop setting may use a yt-dlp the user installed; Tyba never bundles it.
- Archive-as-you-go is off by default (a card on the feed offers it once; it lives in Settings > Downloads). It triggers after 30 s of playback or for every new item of an "always archive" creator, as a background download at the watched quality. Files live in app storage, movable to an SD card or the desktop Videos folder. A 10 GB default cap evicts the oldest-watched first; pinned items and manual downloads are never evicted. Live streams are not archived.
- Archive rules are ordered, first match wins, stored as the synced setting `downloads.archiveRules`. They match source, content type (video, music, podcast) and length (longer than 15 min, 30 min, 1 h, 2 h; unknown length never matches) and act as archive, never, audio only, or at most a height (360p to 1080p, lowering only). Manual downloads ignore them. A rule change affects only later items; an item the rules skip is not on the removed list. No re-encoding.
- A comic chapter is an ordinary `downloads` row (`type = COMIC`) whose `path` is a directory of page files with `pages.json`, fetched in `<fileBase>.chapter.part/` and renamed when complete. `pagesDone` and `pageCount` track progress. A directory is deleted or moved only under a managed location, not at a location root, and only with `pages.json`. The reader reads local pages first, so chapters work offline. Downloads are not synced.
- Chapters are picked by hand on the series page (Unread, Read or All; first 5, 10, 20 or all) or by volume. Two synced global settings in Settings > Downloads > Comic chapters add automation: **Download ahead** (off, 1, 2, 3, 5, 10) and **Delete chapters once read** (off).
- Both run when this device's latest history row names another comic chapter (never from a synced row). The walk matches the reader's Next (`nextEntry`, or `nextUnreadEntry` with "skip read chapters"). Chapters ahead are archive rows: they wait for Wi-Fi, count toward archive space and are evicted oldest-watched first; existing rows and removed-list items are skipped. Delete-after-read removes the work's finished, unpinned chapter downloads of any kind except the open chapter and those ahead, without putting them on the removed list. Book entries stay manual.

## Alternatives
- Bundled yt-dlp: breaks the extension trust model and adds runtimes.
- One row per page, or a CBZ per chapter: hundreds of rows, or an archive reader on both platforms.
- Manual rows for chapters ahead: never evicted, ignore the Wi-Fi rule.
- Per-work settings: a choice most users make once.

## Consequences
- Each archived item costs a second fetch of the stream.
- Signed page URLs can expire; a resumed row may fail and a changed page list restarts the chapter.
- A chapter evicted from the archive goes on the removed list and is not downloaded ahead again until restored.
- Delete-after-read also removes manual chapter downloads; pinning keeps one. A chapter finished on another device is deleted here when a chapter of the work next opens.
- Comic downloads have no free-space cap of their own beyond archive eviction for rows ahead.
