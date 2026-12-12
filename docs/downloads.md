# Downloads and archive

How Tyba downloads streams and comic chapters, and how it archives what the user watched.

## Downloader

- The built-in downloader fetches the streams an extension resolved. DASH audio and video are muxed with ffmpeg on desktop and the Media3 MP4 muxer on Android.
- HLS and DASH manifests download on desktop only; on Android a manifest-only item is "Download unavailable".
- An optional desktop setting may use a yt-dlp the user installed. Tyba never bundles it.
- Files live in app storage, movable to an SD card or the desktop Videos folder. There is no re-encoding.
- Each archived item costs a second fetch of the stream.
- Downloads are not synced.

## Archive as you go

- Off by default: a card on the feed offers it once, and it lives in Settings > Downloads.
- It triggers after 30 s of playback, or for every new item of an "always archive" creator, as a background download at the watched quality. Live streams are not archived.
- A 10 GB default cap evicts the oldest-watched first. Pinned items and manual downloads are never evicted.
- An item evicted from the archive goes on the removed list and is not downloaded ahead again until restored.

## Archive rules

- Ordered, first match wins, stored as the synced setting `downloads.archiveRules`.
- A rule matches source, content type (video, music, podcast) and length (longer than 15 min, 30 min, 1 h, 2 h; unknown length never matches).
- A rule acts as archive, never, audio only, or at most a height (360p to 1080p, lowering only).
- Manual downloads ignore the rules. A rule change affects only later items. An item the rules skip is not on the removed list.

## Comic chapters

- A chapter is an ordinary `downloads` row (`type = COMIC`) whose `path` is a directory of page files with `pages.json`. Pages are fetched into `<fileBase>.chapter.part/`, renamed when complete; `pagesDone` and `pageCount` track progress.
- A directory is deleted or moved only under a managed location, never at a location root, and only when it holds `pages.json`.
- The reader reads local pages first, so chapters work offline.
- Signed page URLs can expire: a resumed row may fail, and a changed page list restarts the chapter.
- Chapters are picked by hand on the series page (Unread, Read or All; first 5, 10, 20 or all) or by volume.
- Comic downloads have no free-space cap of their own beyond archive eviction for rows ahead.

## Download ahead and delete after read

- Two synced global settings in Settings > Downloads > Comic chapters: **Download ahead** (off, 1, 2, 3, 5, 10) and **Delete chapters once read** (off).
- Both run when this device's latest history row names another comic chapter, never from a synced row. The walk matches the reader's Next (`nextEntry`, or `nextUnreadEntry` with "skip read chapters").
- Chapters ahead are archive rows: they wait for Wi-Fi, count toward archive space and are evicted oldest-watched first. Existing rows and removed-list items are skipped.
- Delete after read removes the work's finished, unpinned chapter downloads of any kind (manual ones too; pinning keeps one), except the open chapter and those ahead. It does not put them on the removed list.
- A chapter finished on another device is deleted here when a chapter of the work next opens.
- Book entries stay manual.

## Decisions

- [0010: Built-in downloads, archive-as-you-go and chapter downloads](adr/0010-downloads-and-archive.md)
