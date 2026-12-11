# 0010: Built-in downloads, archive-as-you-go and chapter downloads

Status: accepted

## Context
The app needs manual downloads and "archive as you go": keep what the user watched without downloading by hand. Bundling yt-dlp would put about 1,800 extractors in the app, against the extension trust model, and on Android needs an embedded Python and a JS runtime. Comics add a different unit: a chapter is many images, and reading on the go wants the next chapters on the device and read ones gone.

## Decision
- A built-in downloader fetches the streams an extension resolved. A user-installed yt-dlp is optional on desktop and never bundled.
- Archive-as-you-go is opt-in. Archived items are ordinary downloads with a size cap, evicted oldest-watched first, and ordered rules decide what is archived.
- A comic chapter is one download whose files are a directory of pages, so the reader works offline.
- Chapters ahead of the reader are archive items, not manual ones; deleting read chapters is a global opt-in setting.
- Both run only from this device's own latest history row, never from a synced one.

Rules, limits, triggers and file layout are in [docs/downloads.md](../downloads.md).

## Alternatives
- Bundled yt-dlp: breaks the extension trust model and adds runtimes.
- One row per page, or a CBZ per chapter: hundreds of rows, or an archive reader on both platforms.
- Manual rows for chapters ahead: never evicted, ignore the Wi-Fi rule.
- Per-work settings: a choice most users make once.

## Consequences
- Each archived item costs a second fetch of the stream.
- Signed page URLs can expire, so a resumed chapter may fail.
- An evicted chapter is not downloaded ahead again until restored.
- Delete-after-read also removes manual chapter downloads; pinning keeps one.
