# Grill: bilibili-host

Two batches share this grill: `bilibili-host`, which holds the tyba host and API changes in this repo, and `bilibili-full` in `~/Projects/tyba-extensions`, which holds the Bilibili extensions and runs after this one.

Context: `tyba-extensions` already ships `extensions/bilibili` (bilibili.com) and `extensions/bilibili-tv` (bilibili.tv), each a single source: search, feeds, channels, detail, DASH streams. See its README. Signed out, bilibili.com risk control needs WBI signing and browser fingerprint params. The user explicitly authorized imitating a browser.

## Questions and answers

1. **One extension, several sources.** API 1.14.0 (the current API_VERSION is 1.13.0). `manifest.json` declares `sources`: id, name (e.g. "Bilibili Live"), icon, capabilities. The app shows each source as its own entry everywhere: Browse, the search source picker, filters. The extension is installed, signed and configured once. Every call receives the source id. Item and creator ids stay unique per extension, so a channel is the same in Videos and Live and one subscription covers both. Extensions without `sources` stay a single source. **Yes.**
2. **Sources per extension.** Rule from the user: every content type that is different enough (different capabilities) is its own source.
   - `bilibili`: Bilibili Videos, Bilibili Live, Bilibili Anime (bangumi), Bilibili Movies & Series (other PGC: films, TV series, documentaries, guochuang). Add any other distinct playable type found live.
   - `bilibili-tv`: Bilibili Global Videos, Bilibili Global Anime (OGV), plus every other distinct type that exists: short dramas (`ogv/shorts`), and Live if bilibili.tv has a working public live API. The web bundle shows no live endpoint, only `live` fields on profiles, so verify live and report if it is absent.
   **Yes.**
3. **Multi-part videos (分P) and episodes.** One "parts/episodes" format, clearly distinct from a plain video or a playlist. `detail` gains `parts` (id, title, duration). The player shows a side panel, "Parts" or "Episodes" (below the video on mobile), with the current one highlighted and a label like "Part 3 of 12". Playback continues to the next part. In the library and history it is one item with per-part progress. Anime seasons use the same format, as Episodes. **Yes.**
4. **Time-synced comments (danmaku) as an app feature.** A new API: the extension returns comments with the video time at which they appear. A player "Comments" control with three modes: Off, Side panel (a list that follows playback) and Over the video (scrolling across the picture, Bilibili style). The app draws them itself, not as subtitles, so desktop and Android behave alike. Live chat (Twitch, Kick, Bilibili Live) moves onto the same two display modes. **Yes.**
5. **Bilibili Live chat.** Bilibili's live danmaku arrives as compressed binary WebSocket frames. The host passes binary frames to the extension, base64-encoded; today `Chat.kt` drops them. The extension decompresses. **Yes.**
6. **Global subtitle conversion.** `Subtitle` gets an optional `format` (`vtt`, `srt`, `ass`, `ttml`, `bcc` (Bilibili JSON), ...). Without it, the host sniffs the content. The host downloads the subtitle and converts what the engine cannot read to WebVTT: Media3 today picks the MIME type from the URL suffix, so a `.json` breaks. On desktop, ASS goes to mpv untouched. Offline downloads keep the converted file. Old extensions keep working. **Yes.**
7. **Rest of "everything".** bilibili.com channels get a Playlists tab (合集 collections and 系列 series) and a Community tab (动态 dynamics). bilibili.tv gets playlists where they exist. Out of scope: regular comments below the video, and login, so quality stays at 480p (CN) and 720p (global) signed out. **Yes.**

## Assumptions

- Batch order: `bilibili-host` (tyba) first, because the extensions need its API. `bilibili-full` (tyba-extensions) follows; its `sdk/tyba.d.ts` mirror moves to the new API version.
- Other agents have open tyba worktrees, including `feat/captions-language`, `feat/ui-player`, `feat/pip` and `feat/mihon-ui`. Plans touching the player UI or subtitles must expect `dev` to move, and must merge `dev` before finishing.
- The harness (`harness/`) must be able to record and replay the new calls (source id argument, parts, time-synced comments, binary chat frames), so the extensions batch can record them.
- Every new user-facing string goes through the app's existing i18n (the READMEs exist in en, pt-BR and zh-CN).
