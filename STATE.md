# State

## Working

- Navigation (#9): three destinations (Feed, Library, Browse) on every layout; Subscriptions is a sub-screen of Feed opened from its top bar, with groups and the group editor under it.
- Chip rows on pointer devices (#7): `OverflowChipRow` fits Feed, Subscriptions and Browse section chips on one line with a "+N" popup grouped by segment; picks stay inline; no sideways scrolling; the group editor's chips wrap.
- Auto categories vs user groups (#6): categories are app-owned rows, never adopt a user group, show only as category chips, and sit in their own Manage groups section (By channel) with Hide/Show, Copy to a new group and Remove channels; Off hides them, Settings > Data > Subscriptions > Clear categories deletes them. A one-off split at the first app start keeps edited groups as the user's.
- Description links (#14, ADR 0016): links and timestamps are tappable in player, music player, channel and post text; a link an extension claims through `resolveUrl` (API 1.17.0) opens in the app (video: item menu with Play on top; channel, playlist: their page); other links ask first, with per-domain trust in Settings > Playback > Links (backed up).
- Smart updates (#20): refresh walks watch tiers (Frequent, Occasional, Rare from history), skips channels by tier cadence and upload cadence (2/3 of the median gap, never over 30 days unchecked); Refresh all, a channel page and a new subscription always refresh. Heavy load per source (300+ subscriptions, repeated refusals, 10%+ failures) defers avatars and categorizing and drops thumbnails one step; a source limit reads as a limit with its retry time. Settings > Updates has the toggle, tier cadences, per-source stats and per-channel cadence lines.
- Upload frequency filter (#30): Feed chips Daily, Few a week, Weekly and Rarely keep items from channels by the median gap between their known uploads (≤ 1.5 days, ≤ 4, ≤ 14, longer or under 3 known uploads); the gap is stored per subscription after each feed write and round, and Subscriptions shows it ("every ~3 days").
- Color correction (#5, ADR 0014/0015): protan/deutan/tritan at three intensities over any theme, picked with color plates in Accessibility settings; App colors everywhere, Whole app (images and video too) on desktop where the OS has no readable correction; OS state read on Android, Windows and KDE.
- Comments below the video (#24, ADR 0018): a Comments tab in the player's side panel for on-demand items whose extension implements `comments` (API 1.18.0); pages load as the list scrolls, replies expand per thread, pinned, creator and hearted marks, links and timestamps tappable. YouTube implements it (local and Piped).
- Live rewind on desktop (#25): the seek bar covers a live HLS playlist's whole window (YouTube: the last hour); a seek outside mpv's cache reopens the stream that many segments back (`live_start_index`), Go live reopens at the edge.
- App lock (#17, ADR 0017): Settings › Privacy & security; locks at start and after a timeout away, playback and downloads go on. Android uses BiometricPrompt with the device credential and hides the app in Overview; the desktop uses a PBKDF2-hashed PIN or password with a rate limit, a one-time recovery code and Ctrl+L.
- Playlist folders and smart playlists (ADR 0023): folders tag any playlist (a playlist can be in several) and show as chips above Library's playlists; a smart playlist collects every feed item from the chosen subscriptions that matches its type, title (contains, starts with, ends with, regex, each negatable) and duration rules, and keeps it; a rule change flags items that no longer match, with a Remove them action; an item removed by hand never returns. Backed up.
- Proxy and DNS-over-HTTPS (ADR 0024): Settings › Privacy & security › Network. An HTTP or SOCKS5 proxy (device-only) and a DoH resolver (Cloudflare, Google, Quad9, AdGuard, CleanBrowsing or OpenDNS, each with its filtering variants, or a custom URL; backed up) apply to every request through one OkHttp client: Ktor, extensions, Coil, Media3. On the desktop, mpv and ffmpeg go through a loopback bridge with a password. Both fail closed and apply without a restart.
- Watch stats (#31): the player records a watch session per item load, counting only time the picture moves (pauses and buffering left out, a gap between engine ticks counts at most 5 s, sessions under 10 s dropped); Library › History has Watched/Stats chips, and Stats (7 days, 30 days, 1 year or all time) shows tiles for watch time, daily average, busiest day and items · channels, a donut of the top five channels' share with the rest as Other, a bar chart per day (7 and 30 days, dashed daily average) or per month (1 year, all time, last 24 months), and channels ranked by watch time; on desktop the donut and chart sit side by side and channels run in two columns. Sessions follow history: paused history records none, Remove and Clear delete them, backups carry them.
- App start-up: once per run, whatever screen opens first, the app runs the one-time migrations, a smart refresh (its failures and missing extensions as snackbars), the avatar prefetch, then playlist sync every 30 minutes and a due auto-backup check every hour.
- Search history and suggestions (#32): focusing a search field offers the latest searches; typing offers matching past searches, then the suggestions of the sources in scope (API 1.20.0 `suggestions`, after a 250 ms pause, 2+ characters, at most 3 s, 8 shown). Up/Down and Enter pick one; a past search has an X to remove it. Settings › Privacy & security › Search turns history and source suggestions off and clears the history, which stays on the device (not in backups).
- Mark watched (#33): every item menu (feed, search, channel, playlists, history) has Mark as watched / Mark as unwatched, also while history is paused; watched writes a finished history row, unwatched removes the row and resume points but keeps the watch time in Stats. Feed › More › Hide watched (kept as a setting, backed up) leaves finished items out in SQL; an eye-off button in the bar shows them again.

## Not yet


## Known limits

- Description links: every tyba-extensions extension implements `resolveUrl` (#23), but b23.tv short links, Bilibili favlists and PeerTube accounts and playlists stay unclaimed and take the "open in browser?" path; a `t=` on a link to another video is ignored (it plays from the start or its resume point).
- Smart updates: stats count calls since the app started each round, by hour, on this device only; the feed strip shows only while a round runs; a source-limit retry is lost if the app closes before it.
- Color correction: Windows registry values and KDE `kwinrc` keys are unverified on real systems; tritan correction brings some green/blue pairs closer; in Whole app an image inside a popup without `Modifier.mediaCorrection()` stays uncorrected.
- Comments: read-only, the source's default order (no Top/Newest switch); hidden for live items and on sources without `comments` (only YouTube has it so far).
- Live rewind: YouTube's HLS playlist holds one hour, so older parts of a longer live are out of reach for now (#25); desktop seeks land on a 5 s segment boundary and a seek outside the cache rebuffers; Android relies on Media3's own window (not checked on a device).
- App lock: it hides the UI only, data on disk is not encrypted; Android's own Auto Backup (allowBackup defaults on) copies the database, lock settings included, to a new phone; the desktop has no OS prompt (Windows Hello, Touch ID) yet.
- Upload frequency: the gap comes from the feed's last 90 days, so a channel that uploads every two months or less usually reads as Rarely with no gap shown; after the upgrade every channel reads as Rarely until the first refresh round ends.
- Smart playlists: rules see only subscriptions' feed items, so items the feed never fetched (older uploads) are not collected; a refresh round appends in batch order, not strictly by publish date.
- Proxy and DoH: no proxy authentication; a stream already playing keeps its route until the next load; DoH answers are not cached, so each new connection asks the resolver; the proxy's own host uses the system resolver; not checked on a device or with a real Tor yet.
- Search suggestions: no tyba-extensions extension implements `suggestions` yet, so only the history shows until they do; history keeps the last 50 searches.
- Watch stats: only playback after the upgrade counts (the older history has no watch time); a session counts on the day it started; live items count too; channels are grouped by source, so one creator on two sources is two rows; rows do not open the channel; the daily average divides by the whole period, so it reads low while the history is younger than the period.

## Modules

<!-- mstack:begin modules -->
| module | path | stage | since | flag | notes |
|---|---|---|---|---|---|
| `**` | `**` | alpha | 2026-11-19 |  |  |
| `extension-api` | `extension-api/**` | beta | 2026-11-19 |  |  |

Release channel: **alpha** (the lowest stage among reachable modules).
<!-- mstack:end modules -->
