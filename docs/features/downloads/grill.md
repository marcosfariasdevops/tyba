# Downloads batch (build order step 6): grill

Scope: downloads and archive-as-you-go ([PRD](../../PRD.md) § Downloads, [ADR 0004](../../adr/0004-downloads-archive.md)).
Base branch: `feat/downloads` (finished into `dev` after the last wave).

Repo state at the start: player done (history with position and `lastWatchedAt`, queue, controller, Media3 on Android, libmpv on desktop). No downloader, no downloads table, no onboarding screen. `extension-api` `StreamKind`: progressive, hls, dash, video-only, audio-only. The Flatpak gets FFmpeg from the runtime (codecs-extra) and has file access only to `xdg-pictures/tyba`. Subscriptions have no archive flag.

## Decisions

1. **Formats.** Both platforms: `progressive`, and a `video-only` + `audio-only` pair muxed (ffmpeg on desktop, Media3 muxer on Android). HLS/DASH manifests: desktop only, through ffmpeg. On Android, an item that only has a manifest shows "Download unavailable". Live is never downloadable.
2. **Manual download.** "Download" in the item menu (feed, history, queue) and a button on the player screen. Quality comes from a "Download quality" setting (default: the same as the playback default, "best up to 1080p"); "Audio only" is in the menu. No per-download picker.
3. **Downloads tab** under Library, next to History, with two sections: "Downloads" (manual) and "Archive" (archive-as-you-go). Each row: progress, pause/resume/cancel, delete, pin. The header shows the space used and the cap.
4. **30 s rule.** Counts the item's accumulated playback time (paused time and seeks don't count); fires once, the first time it passes 30 s. Downloads at the height being played (with "Auto", the current height). In audio-only mode it archives audio only. Live and already-downloaded items are skipped. Gated by the "Archive as you go" toggle (off by default).
5. **"Always archive" creators.** A flag on the subscription, set from the subscription menu. A feed refresh queues the new items (published after the flag was set; nothing retroactive). Works even with the 30 s toggle off.
6. **Cap and eviction.** The 10 GB default cap (configurable) counts only evictable archived files; manual and pinned files don't count and are never evicted. The oldest `lastWatchedAt` goes first; never-watched items (from "always archive") use their download time. Eviction runs before each new archive download.
7. **Location.** Default: app storage. Desktop: "Move to ~/Videos/tyba" with a static Flatpak permission `--filesystem=xdg-videos/tyba:create`, recorded as an addendum to ADR 0001 (no FileChooser portal). Android: a choice among the `getExternalFilesDirs` volumes (SD card included). Moving copies the existing files.
8. **Background.** Android: WorkManager, a foreground worker with a progress notification. Desktop: an in-process queue while the app is open, resumed at the next launch. 2 downloads at once. Archive downloads are Wi-Fi only by default (setting); manual ones use any network.
9. **Offline playback.** An item with a local file always plays the file through the same engine, without calling `detail`/`streams`. Metadata (title, chapters, description) is stored with it. The feed shows a "Downloaded" badge. Subtitles: sidecar files for the default language and the original.
10. **yt-dlp** (desktop option) is out of this step: it needs `--talk-name=org.freedesktop.Flatpak`, which escapes the sandbox. Later, with its own ADR.
11. **Onboarding.** No onboarding screen: a one-time card on the feed on first run ("Archive what you watch?" Turn on / Not now). The toggle also lives in Settings › Downloads.
12. **Backup** keeps the metadata (always-archive flags, pinned items, download settings), not the files. After a restore, a download without its file shows as "missing" with "Download again".

## Assumptions (planner applies)

- The logic that can be unit-tested lives in `:core` with tests: stream choice for a download (format/quality rules), the 30 s trigger, eviction order and cap accounting, the new-item rule for always-archive, download state transitions. Platform download/mux code sits behind an interface in `:core`, implemented in `:desktop` and `:android`. No UI tests (PRD).
- Failed downloads retry 3 times with backoff, then show "Failed" with "Retry". Partial files are written to a temp name and renamed when complete.
- Deleting a subscription or clearing history keeps the files; deleting a download removes its file.
- Request headers from `Streams.playerHeaders` are sent when downloading.
- The manual player checklist gets a downloads section (manual download, mux of separate A/V, archive after 30 s, offline playback, eviction).
