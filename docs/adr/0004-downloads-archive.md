# 0004: Built-in downloader and archive-as-you-go

Status: accepted, 2026-11-17.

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
