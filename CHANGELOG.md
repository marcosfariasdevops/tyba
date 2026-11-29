# Changelog

Releases after 0.9.0 are in the notes of their `v*` tags (`scripts/release/tag.sh`); `scripts/release/changelog.sh` merges both for Settings > About.

## 0.9.0 - 2026-11-21

### Added

- ui: nav icons fill up with a pop when picked
- sync: every refresh first catches up from the other devices
- ui: hover preview grows from the card with Watch later, Save and Queue buttons
- ui: stats row under the player title
- ui: show comment votes as tonal pills and pluralise reply counts
- player: bounce the logo after 3 s of loading
- ui: group rule editor, matched/added ticks and banned channels
- desktop: show the native tray item when a StatusNotifierWatcher runs
- desktop: native StatusNotifierItem tray over D-Bus
- core: groups as an optional rule plus added and banned channels
- ui: sync switches and status in Settings > Devices
- sync: connection check and pairing QR code
- sync: per-device type switches, pause and full re-pull
- sync: address probe, known addresses and pairing links
- search: loc key filters the Feed from the main search bar
- api: optional tags on a channel's Creator (API 1.22.0)
- ui: leading icon on every dialog confirm button

### Changed

- desktop: drop the tray bitmap painter and time the first-close notice by a delay

### Fixed

- ui: stats cells share the width, likes match the actions bar
- ui: keep the hover card buttons in one row with short labels
- ui: tint confirm button icons with the button colour
- desktop: send the first-close notice once the tray is composed
- ui: load the channel avatar on the player page
- desktop: show tray icon only while hidden, render it as straight ARGB

## 0.8.0 - 2026-11-21

### Added

- desktop: write uncaught crashes to a local crash log and tell the user on out of memory
- feed: search the feed and go to the newest items after an import or refresh
- ui: pick a group's channels by name match
- core: groups that take channels by name match
- ui: hover preview waits for the pointer to rest
- ui: channel avatar on feed, search and explore cards, hover preview wiring
- ui: desktop hover preview timing and card
- distractions: hide members-only content

### Fixed

- extension: stop leaking every fetched body inside the extension runtime
- feed: keep shown items in place while pages and refreshes land
- player: finite action snackbars, dark snackbar, scroll to video after timestamp seek, follow chapters, hide empty bookmarks tab
- ui: selectable link text, overflow-only Show more, changelog by version

## 0.7.2 - 2026-11-21

### Fixed

- sync: pair over a VPN with LAN access by trying every announced address

## 0.7.1 - 2026-11-20

### Fixed

- android: release APK builds again, dropping the duplicate BouncyCastle META-INF/LICENSE.md

## 0.7.0 - 2026-11-20

### Added

- sync: Settings › Devices and handoff
- sync: run device sync in both apps
- sync: device identity, pairing by code, TLS sessions and mDNS
- sync: change log, row-level merge and ids unique across devices
- ui: creator rows, creator page, link dialog, clickable stats rows
- ui: hidden words and hidden channels in Settings, item menu and channel page; ADR 0026
- core: hide by keyword and channel (feed, search, Explore, Up next, smart playlists, notifications)
- core: link subscriptions across sources into one creator
- ui: bookmarks in the player, seek bar and Library (#39)
- ui: Transcript tab in the player side panel, ADR 0025 and STATE
- core: read podcast chapters and transcripts from RSS and fetch them when an item plays
- core: bookmarks table, store, backup and start-from-position (#39)
- ui: proxy username and password in Network settings; ADR 0024 update
- ui: sleep timer and audio switches in the player menu and Settings > Playback (#37)
- ui: Top/Newest switch above the comments, remembered per source
- api: comment sort orders advertised in the manifest (API 1.21.0)
- core: proxy login for HTTP and SOCKS5, device-only, fail closed
- player: skip silence and volume normalization in the Media3 and mpv engines (#37)
- player: sleep timer, skip-silence and volume-normalization prefs in core (#37)
- desktop: clicking a new-upload notification opens the item
- desktop: Minimize when closed setting, independent of notifications
- harness: record and replay the suggestions call (API 1.20.0)
- desktop: system tray, close to tray, background checks and freedesktop notifications for new uploads
- android: periodic background refresh and new-upload notifications that open the item
- settings: Updates › Notifications (new uploads, check interval, close to tray) and a per-channel notify toggle
- core: detect new uploads in refresh rounds for notifications; per-channel notify flag (db 16)
- ui: Mark as watched in the item menu and Hide watched in the feed
- history: mark watched or unwatched by hand; Hide watched leaves finished items out of the feed
- search: past searches and source suggestions under the search field; Privacy › Search switches
- api: search suggestions from sources (API 1.20.0) and a device-only search history
- AdGuard, CleanBrowsing and OpenDNS DoH presets, picked by service then filtering
- ui: Stats tab as a full-width dashboard with summary tiles, channel donut, per-day or per-month bars
- DNS-over-HTTPS presets for Cloudflare and Quad9 filtering variants
- ui: Proxy and DNS-over-HTTPS rows under Settings > Privacy & security
- images, Android playback and the desktop player and downloads use the app network
- core: one app network with a proxy and DNS-over-HTTPS for every Ktor client
- ui: Stats tab in History with watch time, items, channels, per-day bars and channel ranking
- core: record watch sessions of real playback time and summarize them per channel and day
- player: Double-tap the left or right half of the video on touch to skip 10 s
- player: Click the video to play or pause, double-click for fullscreen, and a center play button on touch

### Changed

- player: PlayerScreenState holds the expanded player's view state and rules (#48)
- testing: one app fixture with named scenarios for the shots and the ui tests (#48)
- ui: item menu and player actions render core ItemActions (#48)
- ui: navigation policy moves out of App into a plain Navigator (#48)
- sync: session protocol over a message channel (#48)
- core: ItemActions lists, performs and reports an item's actions (#48)
- core: one table registry for backup, sync and renumbering (#48)
- visibility: one Surface-based rule module for ADR 0026 (#48)
- flatpak: train and use a JDK 25 AOT cache to halve time to the first window
- archive offer as shown/accept/decline; drop functions that only forward to a public Pref
- ui: Feed, Channel and Browse render the core view state
- core: Feed, channel tab and Browse view states, one-step archive offer accept
- ui: language, lock timeout and search trigger rows use rememberPref
- settings rows use rememberPref; drop wrappers that only forward to a Pref
- ui: launch start-up once from App and drop the Feed screen's start-up refresh
- core: collect into a smart playlist by reading only the matching items' entries
- core: app start-up as one Library.start module with startup notices
- core: storeFeed as the one feed write path with its three effects named
- core: every Pref declares its scope; one registry lists them all
- core: move the refresh round out of Feed.kt into FeedRefresh.kt
- ui: Feed and Subscriptions render LibraryScope and send toggles
- core: LibraryScope owns the Feed and Subscriptions filter selection
- player: controls auto-hide as a tested state machine in core
- core: isLive moves next to CommentSurfaces
- ui: side panel tab row and enabled tabs come from one panelTabs rule
- core: decide Watch stats buckets, average and breakdown in a StatsReport
- core: network preferences own the DoH catalogue, picks and atomic custom URL

### Fixed

- shots: mark the library started instead of a Feed field that is gone (#48)
- core: migration 20 renumbers only the tables of database 20 (#48)
- visibility: smart playlist collection keeps ignoring the Shorts and lives switches (#48)
- sync: take up a peer's playback only while sync is on; Devices shots
- sync: dial a device added mid-round at once; register sync prefs
- android: app_name is not translatable, so lint accepts the new pt and zh strings
- drop the Mullvad DNS-over-HTTPS preset, Mullvad is sunsetting it

## 0.6.0 - 2026-11-20

### Added

- ui: Upload frequency chips in the Feed and each channel's upload gap in Subscriptions
- core: store each channel's upload gap and filter the feed by upload frequency
- library: folder chips, smart playlist editor and unmatched flags in Library
- library: playlist folders as tags and smart playlists that collect from the feed
- settings: Distractions category hides comments, Shorts, lives, Up next and Explore feeds
- api: Item.short (API 1.19.0) and Distractions prefs; the feed leaves out hidden Shorts and lives
- settings: global comments-below switch under Playback
- settings: autoload under Updates, pauses on busy sources; per-source comments toggle
- player: title bar over the side panel, video to the window's top
- settings: per-list autoload, with a Load more button when off
- player: keep the side panel beside the video
- player: full-width video above one page of details and comments
- ui: mouse back and forward buttons navigate
- harness: comments call; STATE for comments below the video
- player: Comments tab with paged threads and replies
- api: comments below the video, API 1.18.0
- nav: Subscriptions becomes a sub-screen of Feed; three destinations
- ui: OverflowChipRow for filter bars; form chip rows wrap
- groups: Your groups and Categories sections; hide, copy, remove channels; Clear categories
- library: categories apart from user groups; hide, copy, remove channel, clear, one-off split
- ui: trusted link domains in Settings > Playback > Links
- ui: links in player, music player, channel and post text
- ui: tappable links and timestamps with chooser and external-link confirmation
- lock: desktop lock on minimise or unfocus, Ctrl+L to lock now
- lock: Android device credential through BiometricPrompt, hidden from Overview
- lock: lock screen, Privacy & security settings and PIN setup with recovery code
- core: resolve claimed links with a 3 s limit, idSpace tie-break and trusted domains
- queue: snackbar, nav bounce and +1 badge when adding; Remove from queue in the item menu
- queue: enqueue and playNext report what happened; ItemActions.queued
- lock: app lock state machine, PBKDF2 secret, rate limit and recovery code
- queue: keep played items in the queue behind a persisted pointer
- player: movable floating mini player
- api: optional resolveUrl and UrlTarget in extension API 1.17.0
- ui: Settings > Updates, feed heavy-load strip and Refresh all
- library: save-to-playlist picker as a card grid in a sheet or dialog
- player: mini player anchors, snapping and the device-local anchor pref
- core: update overview per source and per-channel cadence lines
- core: heavy load per source and source limits
- core: smart refresh round by watch tier and upload cadence
- player: desktop picture-in-picture as an always-on-top corner window
- player: picture-in-picture button and desktop overlay in the shared UI
- apply the color filter to images and video in whole app scope
- add color correction settings rows and plate dialog
- add the color plate canvas and correction type labels
- ui: apply whole-app correction at the window root
- ui: window-root color filter for whole-app correction
- ui: whole-app mode turns per-role color correction off
- ui: apply color correction to theme, segment and live colors
- ui: color correction matrices
- read and open Windows and KDE color correction setting
- read and open Android color correction setting
- OS color correction state model and wholeAppOffered
- core: color correction prefs

### Changed

- ui: render every paged list through one PagedList footer
- core: sessions own their page puller
- core: one page-pull policy behind a PagedList seam
- library: inline the playlistItems combine
- ui: render pages that Distractions already filtered
- core: publish pages already filtered by Distractions
- library: smart playlist entries carry their own unmatched flag from core
- ui: App reads theme, accessibility and layout as one Appearance flow
- core: playlist sync loop moves from App into Library.runPlaylistSync
- player: decide the comment surfaces for an item in core
- groups: drop a doc comment on a private composable; keep Group.autoCategory's doc
- lock: why-comments in the lock screen
- lock: why-comments instead of internal docs
- correct theme roles in both scopes and filter only media in whole app
- feed: page the feed grid, asking for the next page near the end
- feed: filter and limit the feed in SQL, batch refresh and categorize writes
- desktop: cap heap, Coil memory cache and mpv demuxer; real error text instead of null

### Fixed

- core: start session collectors after the page puller exists; scope comment threads per item
- ui: build tab list from the channel tabs holder and start Distractions collectors last
- library: draw the no-longer-matches badge above the dimmed item
- library: centre the synced status chip beside the channel chip
- player: name external subtitles by their language, not mpv's URL title
- player: rewind desktop lives across the playlist window
- lock: fragment 1.9.1, so registerForActivityResult works with biometric 1.1.0
- lock: Immediately never relocks on coming back
- hide whole-app scope until the OS color correction is read
- player: strip chapter list lines from the shown description
- ui: themed snackbars on both hosts, hide built-in playlists in save picker
- ui: explicit layout mode wins over window size, center rail items
- player: mpv buffered range from playhead plus cache, clamp seek bar label

## 0.5.0 - 2026-11-18

### Added

- ui: restore dialog picks the repos to trust; errorText in ui; ADR 0013
- extension: install rules, grants and restore trust in Trust.kt
- player: Controller performs PlayerActions and exposes derived ControlState
- core: item actions read model shared by the item menu and the player action row
- library: prune feed items not fetched for 90 days after a full refresh
- core: SearchSession and ExploreSession holders
- core: item status lookup read by MediaEntry
- player: playback planner (resolveMedia, playbackPrefs, pure plan); download ManifestFetcher seam; desktop metered flag
- ui: rememberPref and typed prefs across the settings screens
- desktop: MpvPort seam, mpv setVolume unmutes and state reflects mute/volume at once; mpv contract test
- core: typed Pref API and migrated core settings
- testing: :testing module with shared FakeEngine, testLibrary and EngineContract; Media3 and UI follow the volume-unmutes rule
- settings: Data saver category with image quality and mobile-data choices
- player: audio quality and data saver choices for metered networks
- player: side panel and details follow the capped video size
- ui: failed subscriptions page, badge and Show action
- core: observeFailed and single-subscription refresh
- subscriptions: background job fetches missing channel icons after import and at startup
- player: cap expanded video at 70% of window height, centred; side panel beside it above 1200dp
- ui: floating mini player controls get a dark scrim and shadowed white icons
- feed: determinate refresh progress bar with n / total
- ui: image quality per kind in Settings > Appearance; ADR 0002 API 1.16.0
- settings: Interface offers Desktop, Tablet and Phone
- api: extension API 1.16.0 sized images and host-side pick
- feed: categories past the top five fold into a More chip whose popup shows them all
- dist: mst dist also zips the whole output folder beside it

### Changed

- extension: move every trust rule into Trust.kt
- extension: one hostAllowed check for HTTP and chat sockets
- download: skip always-archive work when no subscription opts in
- ui: Browse and Explore use core SearchSession and ExploreSession
- library: groups read model carries members and counts; one sourceName resolver
- core: remaining settings as Prefs; device-only is a property of the key
- download: split Manager into queue, ArtifactFetcher and DownloadStore; row actions and keptBytes in Rules
- backup: one mapping per table, explicit exclusions, schema-checked
- core: one extension call module (callSource, forEachOfSource, errorText)
- core: close Library.db behind Subscriptions and read models
- player: split PlayerPlatform into WindowMode and Screenshots, core-owned screenshotName
- channel: ChannelTabs state holder for the channel page tabs
- settings: audio and subtitle languages live under Language, which gets the translate icon

### Fixed

- extensions: hide extensions of a repo whose key changed and say so in settings
- extensions: cap the total size of a zip archive
- extensions: refuse downgrades and stop offering older versions as updates
- extensions: grants no longer outlive uninstall or repo removal
- download: resumed fetch restarts unless the server proves it serves the same file
- extension: a Retry-After longer than the call timeout fails fast with a clear message
- ui: MediaEntry item status name no longer shadows status
- groups: Subscriptions page applies a group's source filter to its picked channels, like the feed
- backup: restore keeps the synced playlist's creator
- ui: imports after the Pref migration
- player: no mpv progress bar behind the video when seeking
- player: one mpv render context for the process; no stale state after load
- player: progress and SponsorBlock wait for the video to really start
- feed: refresh progress bar is wavy like the app's other progress bars
- player: mini-player view gets a render context after the player frees it
- player: video comes back after the mini-player, and the mini-player shows it
- player: SponsorBlock skips wait until the video is playing
- player: keep one video surface across fullscreen toggles

## 0.4.0 - 2026-11-18

### Added

- dist: mst dist also puts each extension in extension-zips/ as a .zip for Install from files
- Windows MSI installer built on Linux with wixl

### Fixed

- desktop: file picker works in the Flatpak: the bundled runtime gets jdk.security.auth (and the other modules suggestRuntimeModules lists)

## 0.3.0 - 2026-11-18

### Added

- scripts/dist.sh puts every platform's package and the extension repo in Downloads (mst dist)
- browse: explore bar follows the scope: source chip with inline sections, Sections popup for 2+
- browse: channel strip above search results and a channels-only view
- browse: search scope in the search field, cached incremental scope changes, search keys
- playlists: channel and Synced/Remote/Local chips, synced badge, no local edits on synced playlists
- settings: Search keys section in Extensions settings, with core tests
- settings: follow Android's settings pattern with Material 3 Expressive groups
- channel: Playlists tab shows Mosaic cards; PlaylistRef.thumbnails (API 1.15.0) with lazy first-page fallback
- core: playlist creator columns (Room 9->10), filled on save and sync; synced playlists refuse rename
- core: search keys and per-(query, source) search cache
- ui: long dropdowns stop at 360dp and scroll to the current pick; Explore's categories open one source at a time
- settings: preferred audio language (automatic, original or a language) beside the subtitles one
- ui: drop the accessibility button from the top bar; Settings > Accessibility keeps the options
- extensions: install several extension files from one pick
- player: music player for audio-only music: cover, full controls, pull-up queue on phones, queue and dock on wide windows
- player: Comments control with side panel and over-the-video modes for time-synced comments and live chat
- subtitles: convert unreadable subtitle formats at load; fix namespace-prefixed TTML
- player: float the mini-player card in every window from rail width, portrait tablets included
- player: option to start music as audio only (Settings > Playback)
- player: parts and episodes: Parts panel, Part N of M, auto-advance, per-part resume
- player: show the cover and an Audio only badge instead of a frozen frame
- player: floating mini-player card in the tablet (rail) layout
- browse: one Browse entry per extension source (Explore, search picker, result chips)
- player: timed comments track, comments mode setting, danmaku lane layout
- downloads: store converted subtitles; harness subtitle command
- player: touch gestures: swipe up for fullscreen, swipe down to leave, drag the right half for volume
- ui: interface setting (automatic, desktop, mobile); portrait tablets get the bottom bar
- api: extension API 1.14.0: sources, parts, timed comments, binary chat and HTTP, subtitle format
- core: interface layout and player gesture settings
- core: subtitle format detection and conversion to WebVTT
- library: per-part watch progress, database v9
- settings: preferred subtitles language under Playback
- player: preferred captions language, turned on for videos spoken in another language
- player: captions, audio language, speed, quality and theater on the control bar; Auto-translate under captions
- player: audio labels, original track and machine-translated captions (API 1.13.0)
- extensions: the host shows extension texts in the app's language; choice and toggle settings on the extension page
- extensions: manifest strings per language and choice/toggle settings (API 1.12.0)
- extensions: request limit and region on the extension page; harness records settings
- extensions: per-host rate limit (auto by default) and manifest settings (API 1.11.0)
- appearance: system colours on Android and Linux wired into the app theme
- appearance: theme palette and mode in Settings > Appearance
- harness: resolvePlaylist call
- playlists: action header with Play all, Shuffle, Copy, Sync; add a synced playlist from a link; labelled layout button in desktop sub-screens
- appearance: light Tyba scheme, yellow high contrast, themeColors and seedScheme
- appearance: Settings > Appearance with every screen's layout
- appearance: read accent and color scheme from the xdg portal via gdbus
- playlists: synced playlists from a source link (API 1.10.0 resolvePlaylist), read-only, cloneable, kept in backups
- appearance: theme settings, materialkolor, ADR note, hint text
- a11y: screen-reader semantics for media cards, rows, shared components, library and player
- a11y: player pieces semantics, strings and screens test
- a11y: settings and dialogs semantics
- a11y: reduce motion across nav, lists, hover, scroll, live dot and player controls
- a11y: shell, channel, subscriptions and groups semantics
- accessibility: grid/list layout for playlists, playlist contents, subscriptions and groups
- accessibility: header button, quick dialog and Settings section
- ui: high-contrast colour scheme, outlines on media cards, contrast test
- ui: Accessibility state, no-motion theme, system reduced-motion, jvmTest TestHost
- layout: per-section layout settings and a section-aware layout dialog
- core: accessibility settings (high contrast, animations)
- ui: layout picker opens as a centred dialog; one term (Auto) for fit-to-window
- ui: layout panel with a column slider capped to what fits, fit-to-window, and column choice for lists
- chat: ChatEndpoint.unavailable, chat declared but switched off
- ui: roomier media list: up to three columns, card rows with bigger artwork, grid/list as a connected button pair
- browse: Explore's All view mixes every source newest first; sections move to a grouped menu
- player: Chat tab in the side panel for live items with a chat extension
- chat: live chat core: API 1.9.0, chat session over ktor WebSockets, harness record-chat
- browse: one Explore bar with a source menu (All merges every source by date) and section chips with icons; pill search field on phone and tablet

### Fixed

- ui: five texts showed a backslash before the apostrophe
- player: the control bar fits its width: pickers beside the title under 560 dp, volume slider from 860 dp
- harness: replay and record take parallel requests safely

## 0.2.0 - 2026-11-18

### Added

- api: Manifest.idSpace; search shows one result per shared id, music over video (API 1.8.0)
- player: queue rows with thumbnails, side panel tokens, richer details
- ui: group cards with member avatars and a two-pane group editor on wide windows
- library: two-pane Queue on wide windows
- channel: community posts in 2-3 columns on wide windows
- ui: remote playlist header with mosaic cover, item count and Play all
- ui: two columns of rows in list mode on wide windows; new Sizes tokens
- ui: category icons and names, one-row app bar, categories in Subscriptions
- library: playlists fill the width as a grid of mosaic cards
- categories: one category mode; each channel's categories, by channel or by its videos
- desktop: portable Windows and macOS packages built on Linux (scripts/portable.sh)
- settings: one app version for every package; a one-section category has no sub-entry
- settings: About page with version, changelog, license and open source projects
- cards: show content type at a glance; music type (API 1.7.0)
- feed: category chips and the video category switch
- categories: channel by its recent items, feed filter per item
- settings: Group by category switch under Data > Subscriptions
- groups: auto-group subscriptions by the source's category
- ui: language picker (system, English, pt-BR, Chinese), settings gear on extensions, manual install section
- extensions: install an unsigned extension from a .zip/.jar, .tar(.gz) or pasted files
- i18n: Brazilian Portuguese and Simplified Chinese strings
- browse: Explore pane with each source's feed sections when no search is typed
- api: feed sections, feeds() and feed(cursor, section) (API 1.5.0)
- player: like count on the Like button; liked/disliked buttons fill and read Liked/Disliked
- player: side panel keeps all three tabs, greys out the ones the item lacks
- api: optional Detail.likes (API 1.4.0)
- player: side panel uses segmented buttons; chapters show thumbnail, length, start and progress
- player: seek bar splits into one rounded track per chapter
- api: optional Chapter.thumbnail (API 1.4.0)
- ui: desktop drops the top-level screen title the selected tab already shows
- ui: desktop toolbar buttons match the chip height
- ui: show the extension's manifest icon on thumbnails, source chips and extension settings
- player: tabbed side panel with Chapters, Up next and Queue
- player: show Return YouTube Dislike count on the Dislike action
- ui: desktop toolbar drops repeated titles, labels actions; Library side list
- ui: dislike in player, item menu and playlists section
- browse: keep the search across channel, playlist and video back
- ui: per-extension settings page; instances move there
- integrations: Return YouTube Dislike client, settings switch and ADR 0008
- api: extension API 1.3.0 with manifest icon and Detail.related
- core: Disliked built-in playlist, exclusive with Liked
- settings: each section is its own sub-page in the wide settings rail
- ui: wordmark goes to Feed; five quick taps explain the name
- player: loop, theater, screenshot and stats move into the gear menu
- player: loop toggle; captions keep the last picked language across items
- ui: third-party integrations settings, DeArrow titles and thumbnails, segment colours and hover label on the seek bar
- core: SponsorBlock segments, DeArrow branding and segment colour settings
- channel-polish: large skeletons, members-only post cards, channel shots
- channel: channel tabs, cached first paint, sized skeletons, remote playlist page
- ui: skeletons sized like cards, rows and chip bar; search shows skeletons
- ui: members-only outline, lock badge and player message
- subscribe: pick or create groups in one subscribe dialog
- shots: seed the signed fake-channel extension, a subscription and members-only items
- core: channel tabs, tab pages, remote playlists, persistent cache, members-only mapping
- api: extension API 1.2.0 with members-only, creator tabs, playlists and posts
- db: v5 with members-only feed items and channel_cache table
- ui: header search keeps its text; Escape clears it
- ui: Browse searches every source, with source and channel chips
- player: like, watch later and save to playlist in the action row
- playlists: like, watch later and save to playlist in the item menu
- playlists: strings and Save to playlist dialog
- ui: open channel from subscription cards and the player
- ui: channel page route
- ui: creator links and source badge on media cards and rows
- library: Playlists tab; tighter tab padding so four segments fit at 360dp
- library: playlists section with detail, play all, create, rename, delete
- library: playlists strings
- core: channel info, uploads, local fallback and unsubscribe
- core: FeedDao.observeByCreator
- core: playlists in the backup
- player: one bottom control bar, gear menu, action row under the title
- core: playlists API with built-in Liked and Watch later
- desktop: undecorated window with WindowControls; fullscreen restores the earlier placement
- desktop: DesktopWindowControls and app-drawn resize edges
- core: playlists and playlist_items tables, database v4
- ui: App takes WindowControls; title bar on rail, bottom bar and expanded player
- ui: WindowControls seam, window buttons in the header, slim title bar
- player: strings for the bottom control bar
- core: searchAll searches every source in parallel and interleaves results
- ui: desktop top-navigation shell
- ui: Material 3 Expressive theme, motion, navigation and indicators
- ui: four destinations, Library hub, two-pane Settings, shared media grid
- core: per-screen layout setting (feed, history, downloads, browse)
- ui: design tokens, shared media components, feed grid with selectable density
- core: feed density model (enum, parse, column maths) with a device-only setting
- ui: app icon, always-dark Tyba theme, Extensions tab lists only installed and available
- ui: Mihon-style layout: Feed, Library, History, Browse, More tabs with top bars
- ui: Browse tab searches installed extensions; play, queue or subscribe from results
- core: search an extension, subscribe to a creator with an immediate uploads fetch
- android: WorkManager foreground worker with download progress notification
- ui: Downloads tab under Library, drop Downloads nav placeholder
- ui: Settings > Downloads section
- ui: player Download button; Always archive in subscription menu
- downloads: download in feed, history and queue menus, badge, archive card
- downloads: download manager, playback watcher, app wiring
- player: play finished downloads offline without extension calls
- download: archive rules (transitions, backoff, 30s trigger, eviction, always-archive)
- backup: keep download metadata and always-archive flags; restored rows without file are MISSING
- downloads: stream choice, subtitle pick and resumable fetch
- downloads: desktop download host with ffmpeg mux and manifests
- android: AndroidDownloadHost with Media3 muxer; Media3Engine plays local files
- downloads: foundation - deps, schema v3, settings, host interface
- player: full player screen, queue panel, notices, shortcuts
- player: mini-player with video, progress and controls
- ui: feed opens in-app player, thumbnails, watched marks, item menu
- player: PlayerUi, stub screens and app wiring
- player: PlayerController and tests
- player: shortcut map, key adapter and stats overlay
- player: pickers and Playback settings
- ui: History tab under Library
- player: seek bar with chapters, skip segments, buffer and live window
- player: skip segments core - fetch, per-category action, skip decision
- player: stream selection, quality setting, audio language pick
- player: Android Media3 engine, service, PiP, fullscreen, screenshot
- player: desktop libmpv engine, platform, screenshot permission
- core: history rules, recording, day grouping, backup of history
- player: queue core (enqueue, playNext, move, remove, clear, takeNext)
- player: foundation - deps, segments API 1.1.0, history/queue schema v2, engine interface
- ui: Subscriptions feed with group and type/source chips
- ui: extension repos, installs and instance grants in Settings
- ui: data settings (import, OPML export, backup/restore, auto-backup folder)
- ui: subscriptions pane with groups, unsubscribe, add RSS by URL
- ui: Groups screen with editor, reorder and delete
- library: feed filtering and refresh
- extension: repos, installs, grants, DB store, persistent runtimes
- ui: wire Library into App, add screen shell and stubs
- library: RSS/Atom parsing, add feed by URL, OPML import/export
- library: groups API (CRUD, ordering, membership, also-in)
- library: Takeout, FreeTube and NewPipe imports
- library: gzipped versioned backup/restore and auto-backup core
- library: Room schema, DAOs, Library facade, mergeImport Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com> Claude-Session: https://claude.ai/code/session_01D87Tccac83Cq7GbBs4kfW5
- extension-host: user-granted domains for federated sources (ADR 0005), harness records grants
- harness: record/replay extension calls against saved HTTP, keygen and signed index.json
- extension-host: manifest and API checks, Ed25519 repo signing with TOFU, allowlisted HTTP, QuickJS runtime with http/html/store
- flatpak: Flatpak manifest, desktop entry, icon, metainfo and build script
- ui: adaptive Material 3 shell with five placeholder destinations, Android app builds
- build: Gradle project with extension-api, core and desktop modules

### Changed

- shots: condition waits on the virtual clock, one class per size, seed once
- shots: run the shot classes in parallel forks, filter with -Pshots, keep the daemon warm

### Fixed

- player: show the loading spinner while mpv opens and seeks, above the controls
- ui: loading bar overlays content; chip skeletons take the chips' touch height
- ui: search holds chip rows and shows skeletons at once; load more appends skeletons in search and channel
- ui: skeleton thumbnails match the real ones; no icon while an image loads
- shots: clear test pointer hover after click; tab label colours
- channel: banner height, single-line name, tab row, dialog spacing
- player: error block clear of controls, one short message
- ui: use the full width on desktop; floating player opens from the whole card
- player: route every load through one cancelling path
- download: path guard, post-download archive cap, targeted pause/pin updates, drop dead code
- extension: https-only repos, grants only with userDomains, 30s call timeout
- ui: thumbnail fallback hidden once loaded, card meta full width, larger type on the single wide card
- desktop: fetch streams in bounded 10 MiB ranges; googlevideo 403s open-ended ones
- desktop: initialize libmpv via LocalMpvPlayer.setup() before rendering or commands
- desktop: add kotlinx-coroutines-swing so the app has a Main dispatcher at startup
- downloads: no getSampleSize below API 28 in the Android mux
- player: Material icons for the player controls
- gate: find the Android SDK in worktrees without local.properties
- ci: stop yes from failing the job with SIGPIPE under pipefail

## 0.1.0 - 2026-11-17

### Added

- cards: show content type at a glance; music type (API 1.7.0)
- feed: category chips and the video category switch
- categories: channel by its recent items, feed filter per item
- settings: Group by category switch under Data > Subscriptions
- groups: auto-group subscriptions by the source's category
- ui: language picker (system, English, pt-BR, Chinese), settings gear on extensions, manual install section
- extensions: install an unsigned extension from a .zip/.jar, .tar(.gz) or pasted files
- i18n: Brazilian Portuguese and Simplified Chinese strings
- browse: Explore pane with each source's feed sections when no search is typed
- api: feed sections, feeds() and feed(cursor, section) (API 1.5.0)
- player: like count on the Like button; liked/disliked buttons fill and read Liked/Disliked
- player: side panel keeps all three tabs, greys out the ones the item lacks
- api: optional Detail.likes (API 1.4.0)
- player: side panel uses segmented buttons; chapters show thumbnail, length, start and progress
- player: seek bar splits into one rounded track per chapter
- api: optional Chapter.thumbnail (API 1.4.0)
- ui: desktop drops the top-level screen title the selected tab already shows
- ui: desktop toolbar buttons match the chip height
- ui: show the extension's manifest icon on thumbnails, source chips and extension settings
- player: tabbed side panel with Chapters, Up next and Queue
- player: show Return YouTube Dislike count on the Dislike action
- ui: desktop toolbar drops repeated titles, labels actions; Library side list
- ui: dislike in player, item menu and playlists section
- browse: keep the search across channel, playlist and video back
- ui: per-extension settings page; instances move there
- integrations: Return YouTube Dislike client, settings switch and ADR 0008
- api: extension API 1.3.0 with manifest icon and Detail.related
- core: Disliked built-in playlist, exclusive with Liked
- settings: each section is its own sub-page in the wide settings rail
- ui: wordmark goes to Feed; five quick taps explain the name
- player: loop, theater, screenshot and stats move into the gear menu
- player: loop toggle; captions keep the last picked language across items
- ui: third-party integrations settings, DeArrow titles and thumbnails, segment colours and hover label on the seek bar
- core: SponsorBlock segments, DeArrow branding and segment colour settings
- channel-polish: large skeletons, members-only post cards, channel shots
- channel: channel tabs, cached first paint, sized skeletons, remote playlist page
- ui: skeletons sized like cards, rows and chip bar; search shows skeletons
- ui: members-only outline, lock badge and player message
- subscribe: pick or create groups in one subscribe dialog
- shots: seed the signed fake-channel extension, a subscription and members-only items
- core: channel tabs, tab pages, remote playlists, persistent cache, members-only mapping
- api: extension API 1.2.0 with members-only, creator tabs, playlists and posts
- db: v5 with members-only feed items and channel_cache table
- ui: header search keeps its text; Escape clears it
- ui: Browse searches every source, with source and channel chips
- player: like, watch later and save to playlist in the action row
- playlists: like, watch later and save to playlist in the item menu
- playlists: strings and Save to playlist dialog
- ui: open channel from subscription cards and the player
- ui: channel page route
- ui: creator links and source badge on media cards and rows
- library: Playlists tab; tighter tab padding so four segments fit at 360dp
- library: playlists section with detail, play all, create, rename, delete
- library: playlists strings
- core: channel info, uploads, local fallback and unsubscribe
- core: FeedDao.observeByCreator
- core: playlists in the backup
- player: one bottom control bar, gear menu, action row under the title
- core: playlists API with built-in Liked and Watch later
- desktop: undecorated window with WindowControls; fullscreen restores the earlier placement
- desktop: DesktopWindowControls and app-drawn resize edges
- core: playlists and playlist_items tables, database v4
- ui: App takes WindowControls; title bar on rail, bottom bar and expanded player
- ui: WindowControls seam, window buttons in the header, slim title bar
- player: strings for the bottom control bar
- core: searchAll searches every source in parallel and interleaves results
- ui: desktop top-navigation shell
- ui: Material 3 Expressive theme, motion, navigation and indicators
- ui: four destinations, Library hub, two-pane Settings, shared media grid
- core: per-screen layout setting (feed, history, downloads, browse)
- ui: design tokens, shared media components, feed grid with selectable density
- core: feed density model (enum, parse, column maths) with a device-only setting
- ui: app icon, always-dark Tyba theme, Extensions tab lists only installed and available
- ui: Mihon-style layout: Feed, Library, History, Browse, More tabs with top bars
- ui: Browse tab searches installed extensions; play, queue or subscribe from results
- core: search an extension, subscribe to a creator with an immediate uploads fetch
- android: WorkManager foreground worker with download progress notification
- ui: Downloads tab under Library, drop Downloads nav placeholder
- ui: Settings > Downloads section
- ui: player Download button; Always archive in subscription menu
- downloads: download in feed, history and queue menus, badge, archive card
- downloads: download manager, playback watcher, app wiring
- player: play finished downloads offline without extension calls
- download: archive rules (transitions, backoff, 30s trigger, eviction, always-archive)
- backup: keep download metadata and always-archive flags; restored rows without file are MISSING
- downloads: stream choice, subtitle pick and resumable fetch
- downloads: desktop download host with ffmpeg mux and manifests
- android: AndroidDownloadHost with Media3 muxer; Media3Engine plays local files
- downloads: foundation - deps, schema v3, settings, host interface
- player: full player screen, queue panel, notices, shortcuts
- player: mini-player with video, progress and controls
- ui: feed opens in-app player, thumbnails, watched marks, item menu
- player: PlayerUi, stub screens and app wiring
- player: PlayerController and tests
- player: shortcut map, key adapter and stats overlay
- player: pickers and Playback settings
- ui: History tab under Library
- player: seek bar with chapters, skip segments, buffer and live window
- player: skip segments core - fetch, per-category action, skip decision
- player: stream selection, quality setting, audio language pick
- player: Android Media3 engine, service, PiP, fullscreen, screenshot
- player: desktop libmpv engine, platform, screenshot permission
- core: history rules, recording, day grouping, backup of history
- player: queue core (enqueue, playNext, move, remove, clear, takeNext)
- player: foundation - deps, segments API 1.1.0, history/queue schema v2, engine interface
- ui: Subscriptions feed with group and type/source chips
- ui: extension repos, installs and instance grants in Settings
- ui: data settings (import, OPML export, backup/restore, auto-backup folder)
- ui: subscriptions pane with groups, unsubscribe, add RSS by URL
- ui: Groups screen with editor, reorder and delete
- library: feed filtering and refresh
- extension: repos, installs, grants, DB store, persistent runtimes
- ui: wire Library into App, add screen shell and stubs
- library: RSS/Atom parsing, add feed by URL, OPML import/export
- library: groups API (CRUD, ordering, membership, also-in)
- library: Takeout, FreeTube and NewPipe imports
- library: gzipped versioned backup/restore and auto-backup core
- library: Room schema, DAOs, Library facade, mergeImport Co-Authored-By: Claude Sonnet 5.5 <noreply@anthropic.com> Claude-Session: https://claude.ai/code/session_01D87Tccac83Cq7GbBs4kfW5
- extension-host: user-granted domains for federated sources (ADR 0005), harness records grants
- harness: record/replay extension calls against saved HTTP, keygen and signed index.json
- extension-host: manifest and API checks, Ed25519 repo signing with TOFU, allowlisted HTTP, QuickJS runtime with http/html/store
- flatpak: Flatpak manifest, desktop entry, icon, metainfo and build script
- ui: adaptive Material 3 shell with five placeholder destinations, Android app builds
- build: Gradle project with extension-api, core and desktop modules

### Changed

- shots: condition waits on the virtual clock, one class per size, seed once
- shots: run the shot classes in parallel forks, filter with -Pshots, keep the daemon warm

### Fixed

- player: show the loading spinner while mpv opens and seeks, above the controls
- ui: loading bar overlays content; chip skeletons take the chips' touch height
- ui: search holds chip rows and shows skeletons at once; load more appends skeletons in search and channel
- ui: skeleton thumbnails match the real ones; no icon while an image loads
- shots: clear test pointer hover after click; tab label colours
- channel: banner height, single-line name, tab row, dialog spacing
- player: error block clear of controls, one short message
- ui: use the full width on desktop; floating player opens from the whole card
- player: route every load through one cancelling path
- download: path guard, post-download archive cap, targeted pause/pin updates, drop dead code
- extension: https-only repos, grants only with userDomains, 30s call timeout
- ui: thumbnail fallback hidden once loaded, card meta full width, larger type on the single wide card
- desktop: fetch streams in bounded 10 MiB ranges; googlevideo 403s open-ended ones
- desktop: initialize libmpv via LocalMpvPlayer.setup() before rendering or commands
- desktop: add kotlinx-coroutines-swing so the app has a Main dispatcher at startup
- downloads: no getSampleSize below API 28 in the Android mux
- player: Material icons for the player controls
- gate: find the Android SDK in worktrees without local.properties
- ci: stop yes from failing the job with SIGPIPE under pipefail
