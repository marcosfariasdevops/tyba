# tyba: product requirements

Status: agreed 2026-11-17 (design interview), kept current with the app. Decisions with trade-offs live in [adr/](adr/README.md).

## What it is

A content aggregator for **video, live, podcasts, comics and books** (manga, webtoon, comics; EPUB books and HTML chapters), with the data model open to more types later. Releases ship an **Android APK**, a **Flatpak** for Linux and portable **Windows** and **macOS** packages ([ADR 0106](adr/0106-windows-and-macos-portable-packages.md)). The UI is one adaptive Material 3 UI in Compose Multiplatform. "Native" here means not Electron/web, not a platform-specific look.

## Principles

- **No built-in sources.** The app has no scraping code. It ships one repo pre-added, the official one, limited to own-server and public-domain sources; users add any other repo. ([ADR 0002](adr/0002-extension-format.md), [0003](adr/0003-extension-trust.md), [0120](adr/0120-official-extension-repo.md))
- **No required server.** All data stays on the user's devices unless the user turns on the optional media graph service ([ADR 0072](adr/0072-media-graph-service.md)): no telemetry, and an account only for that service. Device sync goes straight between them ([ADR 0028](adr/0028-device-sync.md)). Crashes are saved as reports on the device (the newest 20, plus a small error log) that the user can read, share or save from Settings > About; the app offers to share the last one after a crash and never sends anything itself.
- **Own design.** FreeTube, Materialious, Grayjay and Mihon are studied for UX and architecture. Their code is never copied.
- **License.** App GPL-3.0, extension API and SDK Apache-2.0.

## v1 scope

### Platforms
- Android 10+ (API 29): bottom nav on phones and portrait tablets, navigation rail on landscape tablets; Settings can pin either layout.
- Player touch gestures, each switchable in Settings > Watching & listening > Gestures: swipe up for fullscreen, swipe down to leave it (middle third in fullscreen) or, outside fullscreen, to shrink to the mini-player, drag the left third of the fullscreen video for brightness and the right third for volume (app only or system on Android, ADR 0044), double-tap the left or right half to go back or forward 10 s, hold on the video to play faster, and pinch to zoom between Fit and Fill.
- Desktop (Linux, Windows, macOS): navigation rail plus a side panel, keyboard shortcuts for the app and the player, listed by `?` ([navigation](navigation.md)).
- Three destinations on every size (Feed, Library, Browse), with Settings on the rail or behind a gear on phones. Subscriptions is a sub-screen of Feed, opened from its top bar. ([navigation](navigation.md))
- Out of v1: Android TV, iOS.
- UI in English, Brazilian Portuguese and Simplified Chinese, following the system language or picked in Settings, with all strings in resources. More languages later via Weblate.

### Extensions
- Capabilities: search, home feed, creator page (info, tabs: videos, shorts, live, playlists, community posts; members-only flag), content detail, stream resolution (progressive, HLS, DASH, separate audio/video, qualities, subtitles), live.
- An optional icon in the manifest, shown on search results; suggested items with the detail (API 1.3.0); chapter thumbnails and like counts (API 1.4.0); named feed sections such as Trending or Recent, shown on Browse (API 1.5.0); the content types a source and each of its sections offer (API 1.31.0), which Browse groups by ([ADR 0100](adr/0100-browse-by-type.md)).
- Series with seasons (API 1.24.0): each episode is its own item, a series page lists seasons and watched episodes ([ADR 0074](adr/0074-series-page-layout.md) for its layout), and a series can be followed like a channel ([ADR 0066](adr/0066-series-and-seasons.md)). Continue carries on from the last watched episode, and every list names an episode's series ([ADR 0067](adr/0067-series-continue-from-history.md)). A series names its own terms (season and episode, volume and chapter, …) ([ADR 0068](adr/0068-series-in-generic-terms.md)).
- Image sources (API 1.26.0): a comic work is a series of chapters made of page images, read in a reader with vertical, left-to-right and right-to-left modes, one page or a two-page spread by window size, and the page remembered ([ADR 0069](adr/0069-image-sources-and-the-reader.md)); tap zones in six layouts (edges, inverted, L-shaped, Kindle-like, left and right, off), shown once in an overlay on each device and again from the reader sheet ([ADR 0138](adr/0138-tap-zone-layouts-and-the-zones-overlay.md)).
- Reading to music: what plays keeps playing while a comic or book reader is open (a video as audio only), with a floating toolbar over the page (cover in a progress ring, play or pause, next) that tucks into an edge handle ([ADR 0145](adr/0145-audio-keeps-playing-under-the-readers.md)).
- Book sources (API 1.34.0): a book work is a series of entries, each an EPUB file or an HTML chapter, read in a reader with its own renderer, paged (one page or a two-page spread by window size) or scrolled, with bundled SIL OFL 1.1 and system fonts, fine text size, alignment, line and paragraph spacing, column width, margins, seven themes, status footer, jump-back history, keyboard and mouse-wheel navigation, fullscreen, orientation lock and volume-key paging per work, and the place remembered as a text offset ([ADR 0124](adr/0124-books-and-the-epub-reader.md), [0162](adr/0162-ebook-reader-spreads-typography-and-controls.md)).
- Audiobook sources (API 1.35.0): an audiobook's chapters play one after another as one work, with its narrators next to the author, the time left in the whole book, chapters marked heard, and the place resumed per book; a source that keeps the listening position syncs it both ways, the newer place winning ([ADR 0148](adr/0148-audiobooks.md)).
- Chapter counts and unavailable chapters (API 1.29.0): a source can show an entry's views, likes and comments beside its chapter, and mark an entry it lists but cannot open, with a reason; the app keeps it listed, marks it and never opens it.
- Tags (API 1.31.0): a series' genres and tags show as chips on its page; a source that lists works by tag opens them from the chip.
- Titles and descriptions in a preferred language (the app language by default, or as the creator wrote them), for sources that translate them ([ADR 0041](adr/0041-content-language.md)).
- Reading languages and an age rating limit: sources that publish in several languages show entries in the user's, and items rated above the limit, or adult sources below Erotica, are hidden ([ADR 0075](adr/0075-content-languages-and-age-ratings.md)); a work can override them from its page ([ADR 0089](adr/0089-per-work-reading-languages.md)).
- Comments ([ADR 0018](adr/0018-comments.md)) and live chat ([ADR 0010](adr/0010-live-chat.md)), read-only. Extensions that declare `webview` (API 1.39.0) can extract pages headlessly or open an isolated interactive browser session to sign in, sharing cookies and `User-Agent` back to the extension while upholding the domain allowlist and `AppNetwork` routing ([ADR 0158](adr/0158-extension-webview.md)).

### Library
- Podcasts via native RSS and OPML. RSS is an open standard, not a source.
- One merged, chronological Subscriptions feed with filters by type (video/live/podcast) and by source, plus per-source browse tabs. The source filter and hide watched are chips beside the other filters, View holds the layout options as on every screen, and Refresh all is in the bar's overflow menu ([ADR 0054](adr/0054-one-bar-pattern.md)). The Feed's own search filters it locally, and hands the same query to Browse search across the sources. No recommendation algorithm.
- User-created groups: all channels, or an optional rule (terms or a regex over the channel's name, description, tags or item categories; new subscriptions that match join on their own) plus channels added by hand, minus channels banned; a rule can leave out the channels of other groups ([ADR 0042](adr/0042-group-exclusions.md)); optionally narrowed by type and source ([ADR 0033](adr/0033-group-rules.md)). OPML export writes a rule group's current channels as a plain folder. A channel can be in several groups; the editor shows which. Group chips sit above the type/source chips.
- Auto categories (Settings > Library & feed > Subscriptions, By channel) belong to the app, apart from user groups: never adopted into a user group of the same name, shown as category chips only, and listed under their own section in Manage groups, where each can be hidden from the chips, copied into a new user group, or have channels removed for good. Turning categorization off hides them without deleting them; *Clear categories* deletes them. A one-off split kept every group the user had edited as their own group. ([#6](https://gitlab.com/marcosFariasDev/tyba/-/work_items/6))
- Liked and Disliked built-in playlists (mutually exclusive), beside Watch later.
- Tracking lists for series (and comics): In progress, Planned, Completed, On hold, Dropped and Again, named by type (Watching, Reading), with a score, progress, rewatch count and start and finish dates, kept up to date by what is watched; the statuses head Library's list, the series page has one Add to library button, and Statistics reads them. Pushed to AniList and MyAnimeList when the user signs in, write-only ([ADR 0097](adr/0097-anilist-and-myanimelist-write-only-sync.md)); Trakt later. Personal tags on tracked works, such as "Best adaptations", each a view of its own in Library ([ADR 0084](adr/0084-tracked-work-tags.md)).
- Playlist folders as tags, and smart playlists that collect matching items from the subscriptions' feed by channel, type, title and duration ([ADR 0023](adr/0023-playlist-folders-and-smart-playlists.md)).
- Media links ([ADR 0071](adr/0071-media-links.md), superseding 0027): the user joins channels and series of any source and type, followed or not, into one row and one page: a creator's main, clips and live channels, a series and its comic adaptation, or one work on two sources. The page has a Continue per series, a Recent tab merged by date and a tab per member; a member can be in several media links. Linking is never silent: the app suggests channels with similar names and matching videos, and series with similar titles, for the user to confirm or dismiss ([ADR 0040](adr/0040-linked-creator-matching.md)). A video on several sources, or a chapter or episode with the same number in two copies of a series, shows, notifies and counts as watched once, played from the preferred source. Groups hold a media link only when it is ticked; watch stats count a subscription under its oldest media link.
- Import: OPML, YouTube Takeout `subscriptions.csv`, FreeTube export, NewPipe export, and a Mihon backup: works become tracked comics, categories become tags or statuses, sources are matched by address, read chapters wait until each work's chapters load, and tracker links are kept ([ADR 0087](adr/0087-importing-a-mihon-backup.md)).
- Books on this device: an .epub opened from Library is copied into the app and kept in the library under On this device; its library row and progress sync, the file does not ([ADR 0124](adr/0124-books-and-the-epub-reader.md)). DRM-protected and fixed-layout books are refused.
- Backup: one gzipped JSON file in sections the user picks (Titles, History and progress, Playlists and bookmarks, Extensions, App settings, Personalization, Network; no media and no extension code), restored section by section, merged with this device by default or replacing it ([ADR 0085](adr/0085-backup-sections-and-merge.md)); optionally encrypted with a password, and only then may it carry Secrets (proxy login, app lock, extension store) ([ADR 0086](adr/0086-encrypted-backups-and-secrets.md)); plus optional periodic auto-backup to a folder the user picks.

### Device sync
[ADR 0028](adr/0028-device-sync.md), [ADR 0030](adr/0030-pairing-qr-and-network-check.md), [ADR 0102](adr/0102-sync-on-battery.md).
- The user's devices, in any mix, keep one library with no server: settings, subscriptions, groups, playlists, bookmarks, history, watch stats, the queue, repos and extensions, and the feed cache, so a refresh on one device shows on the others. Downloads, device settings, search history and books opened from a device's files stay on each device.
- Devices find each other with mDNS on the local network; for a VPN (Tailscale, ZeroTier, WireGuard) a device takes a manual address. A device can also be paired by scanning its QR code with the phone camera. Pairing compares a 6-digit code on both devices, and a device paired with one member joins the whole group.
- History and watch stats remember the device each item was watched on ([ADR 0039](adr/0039-history-by-device.md)): with more than one device, chips show all of them, this device, each other device (removed ones while they have entries), or entries from before devices were recorded.
- A connection check shows what works: listening, LAN and VPN addresses, discovery, and a test connection to each address of each device.
- Each paired device has a page: its platform and app version, its addresses (tap to copy), when it was paired, last connected and last synced, what it sent and received, what it syncs, whether it relays, a check of that device alone, its VPN address and Remove.
- Handoff: a device with nothing playing takes up what another played in the last 6 hours, paused at its position; playing it there pauses the other device.
- A source that blocks one device can load, play and download through another paired device that is not blocked ([ADR 0037](adr/0037-stream-relay.md)): the other device opts in to relay, each source on this device is automatic (retry once through a relaying device after a block, never while this device has a proxy set), never, or always through one device, and only public addresses on 80 and 443 are relayed.
- Each device picks what it syncs and can pause ([ADR 0031](adr/0031-selective-sync.md)): one switch per data type (settings, subscriptions and groups, playlists and bookmarks, history and progress, queue, extensions, feed cache, handoff); a type that is off is neither sent nor taken there, and turning it back on fetches it again in full. A status view shows each device's state, pending changes and catch-up progress, with Sync now.

- Android can stay reachable in the background ([ADR 0038](adr/0038-android-reachable.md)): "Keep this device reachable" runs sync (and relaying) in a foreground service with an ongoing notification and a Stop action, asks for the battery-optimisation exemption when turned on, and starts again after a reboot. Off, Android syncs while the app is on screen and a minute after.
- Sync spares the battery ([ADR 0102](adr/0102-sync-on-battery.md)): failed dials back off per member (15 s up to 15 min), an idle phone pings every 4 min and sends changes every 2 min, and the network policy (Automatic, Only these Wi-Fi networks, Always) plus Android battery saver pause sync outside it. One device refreshes the feed for the group, and the others skip their background round.

### Player
Media3 on Android, libmpv on desktop (vlcj as fallback, [ADR 0001](adr/0001-stack.md)). The target feature set matches FreeTube's player:
- quality and audio-track picker, video scale mode (Fit, Fill / Crop, Stretch), volume boost up to 200%, subtitle styling (size and background opacity) and subtitle delay
- chapters on the seek bar, and a frame preview over its buffered part ([ADR 0132](adr/0132-seek-bar-frames-from-the-buffer.md), [0143](adr/0143-android-seek-bar-frames-from-hls-and-dash-segments.md))
- skip segments (a "segment provider" extension hook, plus built-in SponsorBlock, [ADR 0007](adr/0007-third-party-integrations.md), and AniSkip for anime, [ADR 0118](adr/0118-aniskip-read-only-opt-in.md))
- DeArrow titles and thumbnails ([ADR 0007](adr/0007-third-party-integrations.md))
- Return YouTube Dislike counts ([ADR 0008](adr/0008-return-youtube-dislike.md))
- fine speed control (`0.25×`–`3×` in `0.05×` steps) and hold-to-speed, A–B loop, lock controls, remaining and speed-adjusted finish time, resume position (an item shorter than 5 min, or left past 90 % of its length, starts over), a persisted queue that keeps played items dimmed above the current one (up to 50), with a snackbar and a Library nav bounce when something is added; a video above one scrolling page of details and comments, with a side panel of Chapters, Up next (the source's suggestions, tap to play, no autoplay) and Queue tabs beside it on two-pane windows and as a bottom sheet under the video on one-pane windows; adaptive Material 3 Expressive player controls with a side sheet (medium/expanded) or bottom sheet (compact) in fullscreen and theater modes ([ADR 0160](adr/0160-material3-expressive-player-controls.md))
- background audio, PiP (Android)
- keyboard shortcuts, screenshot, theater/fullscreen, stats overlay

Casting comes later.

### Downloads and archive-as-you-go
[ADR 0004](adr/0004-downloads-archive.md).
- A built-in downloader works from streams the extensions resolve and muxes DASH (ffmpeg on desktop, Media3 muxer on Android).
- Optional: use the user's own yt-dlp on desktop.
- A comic chapter downloads as a folder of its pages ([ADR 0079](adr/0079-comic-chapter-downloads.md)). While a chapter is read, the next ones can download ahead as archived items, and read chapters can be deleted once another chapter of the work opens ([ADR 0142](adr/0142-download-ahead-and-delete-after-read.md)).
- A book entry downloads as its EPUB file, or as its chapter's HTML and images, as a manual download that is never archived ([ADR 0124](adr/0124-books-and-the-epub-reader.md)).
- An audiobook downloads as one item, a folder of its chapters' audio, and plays from it offline; it is a manual download that is never archived ([ADR 0148](adr/0148-audiobooks.md)).
- Archive-as-you-go is off by default:
  - It saves an item after 30 s of watching, or every item from creators marked "always archive".
  - It saves at the quality being watched, with a 10 GB default cap that evicts the oldest-watched first.
  - Pinned items and manual downloads are never evicted.
  - Ordered archive rules by source, type and length decide never, audio only or a quality cap ([ADR 0036](adr/0036-archive-rules.md)).
  - An item the user or the cap removed is not archived again until it is restored from Settings › Downloads & data › Archive (or downloaded by hand).

### Privacy
- An app lock, off by default, hides the whole UI at every start and after a timeout away; it never stops playback or downloads, and an item opened from outside waits for the unlock. Android unlocks with the device credential, the desktop with an app PIN or password and a one-time recovery code. It gates the UI only: data on disk is not encrypted. ([ADR 0017](adr/0017-app-lock-gates-ui.md))
- A proxy (HTTP or SOCKS5) and DNS-over-HTTPS (Cloudflare, Google, Quad9 or a custom URL) cover every request: feeds, extensions, images, playback and downloads. Both fail closed, and they apply without a restart. A custom resolver set by a backup or another device waits for confirmation. ([ADR 0024](adr/0024-proxy-and-dns-over-https.md))
- An optional built-in WireGuard tunnel carries the app's own traffic, switches server when a source refuses, fails closed and stays on the device. Servers come from imported config files or from one Mullvad or Windscribe account, filtered by country or city, and can change for each video, on a timer or at start. ([ADR 0092](adr/0092-wireguard-tunnel.md), [ADR 0094](adr/0094-wireguard-providers.md))

### Updates
- Linux: Flathub, once public. Until then, a `.flatpak` bundle from releases.
- Windows and macOS: the packages from releases, updated by hand.
- Android: the APK from releases; an in-app check of new releases and F-Droid later.
- Extensions: a daily index check.
- New uploads (off by default): a background check of the subscriptions every 30 min to 12 h notifies about new items, per channel muteable. A channel that posts on the same weekday at the same time is checked right after that slot. On the desktop, closing the window can minimize the app (to the system tray where there is one) instead of quitting.

## Testing
- Unit tests in `:sharedLogic`: feed merge, archive eviction, imports, manifest and signature checks.
- An extension harness runs an extension's JS against recorded HTTP responses, so CI never hits live sites.
- The player is covered by a manual checklist: DASH with separate A/V, live HLS, podcast MP3 ([checklist](player-checklist.md)).
- UI tests in `:sharedUI` run screens with Compose's test rules on the JVM; the `verify-tyba` skill drives the real desktop app for end-to-end checks.

## Infrastructure
- `tyba` is public on GitHub; `tyba-extensions` stays private. Rename or move `tyba-extensions` to a separate group before it goes public, so the app project is shielded from takedowns.
- GitHub Actions runs the full check on every pull request and every push to `dev` and `master`, and a `v*` tag builds every package (APK, Flatpak, Windows, macOS) and attaches it to the GitHub release. The APK signing key lives in a CI secret, with an offline backup.
- `tyba-extensions` builds, signs and publishes its `index.json` with its own release. Dev builds can load a repo from a local file or localhost.
