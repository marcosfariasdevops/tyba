# Player batch (build order step 5): grill

Scope: player features ([PRD](../../PRD.md) § Player), plus a History tab.
Base branch: `feat/player` (finished into `dev` after the last wave).

Repo state at the start: no player in the app (only `spikes/desktop-player-mpv`), no Media3/mpv dependency in the app modules, no content detail screen, no history table. A feed item tap opens its URL externally. `extension-api` already has `Detail.chapters` and `Streams` (streams, subtitles, playerHeaders, live).

## Decisions

1. **Entry point.** Tapping a feed item opens an in-app player screen: video on top, then title, creator, description (`Detail`) and the chapter list. RSS podcasts play their enclosure directly; extension items call `detail` and `streams`. "Open in browser" moves to the item menu.
2. **History table.** One row per (source, itemId): position, duration, `lastWatchedAt`, `finished`. Included in the backup. Resume when position > 10 s and not in the last 5 % (that counts as finished). Live keeps no position. Step 6 will use it for the 30 s archive rule.
3. **History tab** under Library (next to Subscriptions and Groups): newest first, grouped by day (Today, Yesterday, date); each row shows thumbnail, title, creator, progress bar; tap resumes; menu: remove, add to queue, play next; search by title. "Clear history" with a confirm. "Pause history" (in Settings and on the tab): while paused nothing is recorded, not even position. The feed marks watched items (progress bar on the thumbnail, "Watched" when finished).
4. **Queue.** One queue, persisted in a table, auto-advance to the next item. "Add to queue" and "Play next" in the feed item menu; a queue panel in the player reorders and clears. No named playlists in this step.
5. **Skip segments hook.** New capability `segments` in `extension-api`, API 1.1.0 (minor, compatible): `segments(source, itemId, url) -> List<Segment(start, end, category)>`. The manifest declares `segmentSources` (source ids it covers). Fixed categories: sponsor, intro, outro, selfpromo, interaction, preview, filler. Per-category action in Settings: skip / ask / ignore, default skip with a "Skipped: sponsor · Undo" toast. Segments are drawn on the seek bar. Tested in the harness with a fixture extension; no real segment extension in this step.
6. **Global player.** One player state for the app. Leaving the player screen shows a mini-player (bottom bar / rail) on both platforms and playback continues. Android: Media3 `MediaSessionService` with notification and lock-screen controls; PiP enters automatically when leaving the app with video playing. An "audio only" mode requests only the audio stream.
7. **Quality and tracks.** Picker with "Auto" (adaptive, DASH/HLS) plus fixed heights; default in a global setting, "best up to 1080p". Audio track by language, default system language, then the original. Subtitle picker from `Streams.subtitles`.
8. **Screenshot** on both platforms. Desktop: `~/Pictures/tyba/`, Flatpak permission `--filesystem=xdg-pictures/tyba:create`, recorded as an addendum to ADR 0001 (which lists the permissions). Android: MediaStore Pictures/tyba.
9. **Keyboard shortcuts**, fixed (not remappable in v1), desktop and hardware keyboards on Android: `space`/`k` play/pause; `j`/`l` ±10 s; `←`/`→` ±5 s; `↑`/`↓` volume; `f` fullscreen; `t` theater; `m` mute; `c` subtitles; `,`/`.` frame step (paused); `<`/`>` speed; `0`–`9` seek to 0–90 %; `Shift+N`/`Shift+P` next/previous in queue; `Ctrl+S` screenshot; `i` stats overlay.
10. **Desktop render** stays on the spike's path (render API in software). Hardware decoding and an OpenGL path are a manual-checklist item on real hardware; they don't block this step.
11. **Live** opens at the live edge, allows seeking back as far as the stream allows (DVR), shows a "Live" button to return to the edge; no speed, no resume.

## Assumptions (planner applies)

- Speed: 0.25–3×, step 0.25, remembered globally (not for live).
- Stats overlay: resolution, codec, fps, dropped frames, buffer, bitrate, stream kind.
- Theater mode (desktop): player full width, details below; fullscreen hides the rest of the window. Android: fullscreen = landscape immersive.
- The player engine sits behind one interface in `:core` or `:ui` (common), with Media3 (Android) and libmpv (desktop) implementations; logic that can be unit-tested (resume rule, segment skip decisions, queue order, track/quality selection, history grouping) lives in `:core` with tests. No UI tests (PRD).
- The PRD manual player checklist (DASH separate A/V, live HLS, podcast MP3) is extended with the new features; it is written as a doc, not automated.
