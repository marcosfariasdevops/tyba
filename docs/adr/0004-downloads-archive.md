# 0004: Built-in downloader and archive-as-you-go

Status: accepted, 2026-11-17. The "never archived" of the comic chapters addendum is superseded by [0142](0142-download-ahead-and-delete-after-read.md) for chapters downloaded ahead.

## Context
The app needs manual downloads, plus "archive as you go": keep files for what the user watched without downloading by hand. yt-dlp was requested. But bundling it puts about 1,800 extractors in the app, which breaks [0003](0003-extension-trust.md). On Android it also needs an embedded Python and a JS runtime (Deno) for YouTube.

## Decision
- The built-in downloader fetches the streams an extension resolved. It muxes DASH audio and video with ffmpeg on desktop (the Flatpak ffmpeg extension) and with the Media3 MP4 muxer on Android. DASH muxing is in v1, because archiving video needs it.
- On desktop, an optional setting uses the yt-dlp the user installed, reached from the Flatpak via a host command. tyba never bundles it.
- Archive-as-you-go:
  - **Off by default**, offered as one toggle during onboarding.
  - **Trigger:** 30 s of playback, or every new item from creators marked "always archive".
  - It runs as a background download at the quality being watched. Recording the playback stream breaks on separate DASH tracks.
  - Files go in app storage, which can be moved to an SD card or the desktop Videos folder via the portal.
  - The 10 GB default cap evicts the oldest-watched items first. Pinned items and manual downloads are never evicted.

## Consequences
- Archived items play offline through the same player path as downloads.
- Each archived item costs a second fetch of the stream, which is acceptable for a background job.

## Addendum 2026-11-17: downloads step
- Location: app storage by default; desktop can move to `~/Videos/tyba` via a static permission instead of the portal ([0001 addendum](0001-stack.md)); Android picks among the app's external volumes (SD card included).
- The yt-dlp option is deferred to its own ADR.
- No onboarding screen: the toggle is offered once as a card on the feed, and lives in Settings › Downloads.
- HLS/DASH manifests download on desktop only (ffmpeg); on Android a manifest-only item is "Download unavailable".

## Addendum 2026-11-24: comic chapters
- A comic chapter downloads as a folder of page files, as a manual download that is never archived. See [0079](0079-comic-chapter-downloads.md).
