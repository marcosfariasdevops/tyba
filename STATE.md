# State

## Working

Everything the [PRD](docs/PRD.md) puts in v1 works on Android and the Linux desktop, except what Not yet lists below. Windows and macOS run the same desktop app and are tested less ([ADR 0106](docs/adr/0106-windows-and-macos-portable-packages.md)). How each part behaves, and why, is in the [ADRs](docs/adr/README.md).

## Not yet

- Updates: no in-app check of new releases on Android; no Flathub or F-Droid listing; the Windows and macOS packages are not signed ([ADR 0106](docs/adr/0106-windows-and-macos-portable-packages.md)).
- Casting.
- Signing in to a source.
- Trakt for tracking lists (AniList and MyAnimeList are in, [ADR 0097](docs/adr/0097-anilist-and-myanimelist-write-only-sync.md)).
- The rest of the reader features from the Mihon comparison (#307).

## Known limits

- Hidden words: the feed filters titles after SQL and reads up to 32 pages of rows to fill a page, so a very broad word can leave a short page; diacritic folding covers Latin letters only and regexes see the text as written; smart playlists keep what they collected before a word was added and do not backfill when it is removed; a hidden channel's entry stays when you subscribe (it just stops applying). Not run on Android or a device here.

- Podcast chapters and transcripts: the best timed transcript wins (text/vtt, then application/x-subrip, then application/json); text/html has no timing and is never shown, and the next one that fetches is used. Chapters and transcript are fetched before playback starts, each capped at 8 s together, and not cached or downloaded: an offline or downloaded episode shows neither. The transcript track has language "und", so it is never picked by the caption-language preference; `itunes:episode`, `itunes:season` and `podcast:person` are not read.

- Sleep timer and audio switches: the timer counts wall time (it keeps going while paused, and fires without effect if playback is already paused) and is not backed up; a skip to another item keeps an armed End of current item; the music player screen has no sleep entry. Desktop skip silence cuts audio only when there is no video (cut audio keeps contiguous timestamps, which would drift from the picture), so a video is not affected, and the position of an audio item lags the source while silence is cut; it needs the mpv build to include the lavfi filters (silenceremove, dynaudnorm), and neither mpv chain nor the Android LoudnessEnhancer was run on a real device or libmpv here. Android normalization is a fixed +6 dB gain behind the enhancer's limiter, not true loudness matching, and is skipped if the device refuses the effect.
- Description links: every tyba-extensions extension implements `resolveUrl` (#23), but b23.tv short links, Bilibili favlists and PeerTube accounts and playlists stay unclaimed and take the "open in browser?" path; a `t=` on a link to another video is ignored (it plays from the start or its resume point).
- Smart updates: stats count calls since the app started each round, by hour, on this device only; the feed strip shows only while a round runs; a source-limit retry is lost if the app closes before it.
- Color correction: Windows registry values and KDE `kwinrc` keys are unverified on real systems; tritan correction brings some green/blue pairs closer; in Whole app an image inside a popup without `Modifier.mediaCorrection()` stays uncorrected.
- Comments: read-only; the source's default order unless it lists `commentSorts`, which no tyba-extensions extension does yet (#44 tracks it); hidden for live items and on sources without `comments` (only YouTube has it so far).
- Live rewind: YouTube's HLS playlist holds one hour, so older parts of a longer live are out of reach for now (#25); desktop seeks land on a 5 s segment boundary and a seek outside the cache rebuffers; Android relies on Media3's own window (not checked on a device).
- App lock: it hides the UI only, data on disk is not encrypted; Android's own Auto Backup (allowBackup defaults on) copies the database, lock settings included, to a new phone; the desktop has no OS prompt (Windows Hello, Touch ID) yet.
- Upload frequency: the gap comes from the feed's last 90 days, so a channel that uploads every two months or less usually reads as Rarely with no gap shown; after the upgrade every channel reads as Rarely until the first refresh round ends.
- Smart playlists: rules see only subscriptions' feed items, so items the feed never fetched (older uploads) are not collected; a refresh round appends in batch order, not strictly by publish date.
- Proxy and DoH: the proxy password is stored in plain text in the device-only table; only Basic auth for HTTP proxies (no NTLM or Digest); SOCKS5 login goes through the JDK's process-wide Authenticator, not checked on Android; a stream already playing keeps its route until the next load; DoH answers are not cached, so each new connection asks the resolver; the proxy's own host uses the system resolver; not checked on a device or with a real Tor yet.
- Search suggestions: no tyba-extensions extension implements `suggestions` yet, so only the history shows until they do; history keeps the last 50 searches.
- Notifications: a desktop notification opens the item (the Feed for a summary) only through org.freedesktop.Notifications, which needs `gdbus`; the tray balloon fallback just opens the window; GNOME without a tray extension has no tray, so Minimize when closed only minimizes there; Android does not post while the activity is visible, even on another screen than the feed; not checked on a device or on KDE/GNOME yet.
- History by device: rows from before database 24, and older backups, have no device and stay under Earlier (unknown device); a history row keeps the device that wrote it last, so a play under 10 s on another device (no session) moves the item there and the first device keeps it only through its sessions; a removed device that was renamed keeps the name its rows carry. Not run on two real devices here.
- Watch stats: only playback after the upgrade counts (the older history has no watch time); a session counts on the day it started; live items count too; the daily average divides by the whole period, so it reads low while the history is younger than the period.
- Bookmarks: not on the music player screen (audio-only music items; use the full player) nor in picture-in-picture; a multi-part item's bookmark holds the position inside the part that was playing and reopens at that position of the part the item resolves to; notes are plain text, 200 characters at most; deleting an item from History does not delete its bookmarks; By channel keeps a media link's channels apart and names a channel as its newest bookmark stored it; the By channel / All pick and the open page last until the app closes.

- Media link copies: History lists each copy (both read watched); watch sessions and part progress stay on the copy that played; two copies of a series entry can show different positions; a mirror with a reworded title, a duration over 2 s off or a date over 3 days apart shows twice; suggestions compare the latest 200 known uploads of each subscription, and only feed items (not channel pages); not checked on a device.
- Media links: unfollowed members show only their first page (a channel's uploads, a series' latest section) on the page and are not in the Feed, notifications, Updates or groups; progress is not mapped across an adaptation (episode to chapter); checked on desktop with the verify-tyba journey, not on a device.
- Device sync: restoring a backup on one device restores it on all of them; a change travels through a device only for the types that device syncs, so a type off on the only device between two others does not reach them until they meet; changes to send are known only for peers connected in this run; devices sync only at the same database version; the QR code needs a camera app that reads QR codes (there is no scanner in the app) and still asks for the code on both; the same queue edited on two devices offline keeps a mix of rows; a device whose clock runs far ahead wins every conflict; tombstones older than 90 days are dropped, so a device away that long can bring back a row deleted meanwhile; a removed device keeps what it had and is only refused by the others; extension storage (an extension's own settings) stays on each device; Android with targetSdk 37 will need the local network permission; mDNS across VLANs or on networks that block multicast finds nothing (type the address). Not run on Android, a VPN or two real machines here; the tests pair and sync over loopback TLS.
- Device details: platform and version show only for a peer on this version or later, after it connected once; what it syncs, whether it relays and the sent and received counts are as of its last connection (counts are per connection, not per batch); the platform is the OS name (os-release on Linux, the Flatpak host's when inside one), not a device model, on the desktop; the This device addresses show only while sync is listening. Not run on Android or two real machines here.
- Stream relay: the retry covers single extension calls (browse, search, detail and streams, refresh of one subscription), not batch calls; a tunnel dials the address the peer's sync session comes from, so a peer reached only through a NAT that does not let a second connection in cannot relay. Tested over loopback TLS only, not on two real networks.
- Shortcut remap: only letters, digits, `, . / - =`, arrows, Space, F1-F12, Enter, Tab, Delete, Home, End and Page Up/Down can be recorded; Ctrl+K, Ctrl+L, Esc and 0-9 cannot be changed; Android has no remap page; a hardware keyboard there follows the keys synced from the desktop.

## Modules

<!-- mstack:begin modules -->
| module | path | stage | since | flag | notes |
|---|---|---|---|---|---|
| `**` | `**` | alpha | 2026-11-19 |  |  |
| `extension-api` | `extension-api/**` | beta | 2026-11-19 |  |  |
| `sharedLogic` | `sharedLogic/**` | beta | 2026-11-26 |  |  |
| `testing` | `testing/**` | beta | 2026-11-26 |  |  |
| `sharedUI` | `sharedUI/**` | alpha | 2026-11-26 |  |  |
| `androidApp` | `androidApp/**` | alpha | 2026-11-26 |  |  |
| `desktopApp` | `desktopApp/**` | alpha | 2026-11-26 |  |  |
| `harness` | `harness/**` | alpha | 2026-11-26 |  |  |

Release channel: **alpha** (the lowest stage among reachable modules).
<!-- mstack:end modules -->
