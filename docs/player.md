# Player

How playback, autoplay, its controls, the video page, previews, gestures, comments, subtitles, live rewind and the readers' audio behave.

## Pipeline

From a picked item to playback, history and sync. `PlayerController.open` starts a load, `resolveMedia` picks the source of the media, the engine plays it and the controller writes the place back through `HistoryRepository`.

```mermaid
sequenceDiagram
    participant UI as sharedUI
    participant PC as PlayerController
    participant Lib as StreamRepository.resolveMedia
    participant Ext as Extension
    participant HR as HistoryRepository
    participant Eng as PlayerEngine
    participant Sync as SyncService
    UI->>PC: open(PlayItem, startMillis)
    PC->>Lib: resolveMedia(item, partIndex)
    Note over Lib: finished download or archive first, then RSS enclosure, else the extension
    Lib->>Ext: detail(itemId), with streams(itemId) beside it
    alt start fails
        Lib-->>PC: typed failure
        PC-->>UI: NowPlaying.error, transient errorCause, failed start args
        Note over UI,PC: SourceRecovery opens the allowlisted WebView for VERIFY or SIGN_IN, or shows the localized diagnostic and action
        UI->>PC: retry() runs the same start with push = false
    else resolved
        Lib-->>PC: ResolvedMedia
        PC->>HR: resumePosition(item), resumePartPosition for a part, neither with a startMillis
        PC->>Eng: load(MediaSource) then play()
        opt streams came first and the item plays alone
            Lib-->>PC: ResolvedMedia.later: the detail, put on NowPlaying without a load
        end
        opt podcast episode that is not downloaded
            Lib-->>PC: podcastExtras: chapters and transcript, each as it comes
            PC->>Eng: addSubtitles(track, lines) for the transcript
        end
        opt subtitles that AI translates
            PC->>Eng: addSubtitles(track, lines) with the first lines, then updateSubtitles(track, lines)
        end
        Note over Eng: Media3 uses AppNetwork.okHttp with the relay; mpv resolves ExtensionRequestHeaders media through the loopback SessionMediaBridge (its only http-proxy), else sets http-proxy to the relay URL or ProxyBridge while AppNetwork.settings.routed
        Eng-->>PC: EngineState ticks (onState) and EngineEvent.Ended
        PC->>HR: recordProgress(item, positionMillis, durationMillis, live)
        HR->>HR: upsert row in history (part_progress for parts)
        opt an extension's stream fails or stalls, once
            PC->>Lib: resolveMedia(item), Ext told playback.failedUrls
        end
        opt Ended
            PC->>PC: next() for a part of the same work or with AutoplayPref on, else pause()
        end
        Note over HR,Sync: SQLite triggers write sync_log, peers pull by seq
    end
```

`resolveMedia` tries a finished download (an archived item is one), then an RSS enclosure (`RSS_SOURCE`), then the extension. A stream that is not a web address is rejected (`ExtensionRejected`). With a paired device's relay on, `MediaSource.relay` carries it to the engine. `recordProgress` returns without a write when `recordsHistory(item.source)` is false.

- **Streams beside the detail.** A video, live or music item of an extension has `streams(itemId)` asked for together with `detail(itemId)`, each in a runtime of its own (`besideDetail`). The own streams serve an item without parts; when they fail at once they are asked for again behind the detail, in its runtime, as a source may build on what its detail stored. An audiobook, a part, a download, an item played in parts before, a source being paced and one with a WebView keep one call after the other.
  - A video or live item starts 250 ms after its streams when the detail is still out (`playsAlone`), or up to 2 s after them on a busy device (four times what the engine took to open), and `PlayerController.complete` adds chapters, facts, up next and its entry when it comes, only to the playback that asked. If it then tells of parts, the item starts over at its part, as if the detail had come first: a part without streams is the error shown. Next waits for it when nothing is queued, previous never does. The detail comes first where it can change what plays or how: an episode, an album, a source with an item played in parts here or seen with parts since the app started, music set to play as sound only, a source with picks kept for a series, and a watch session.
  - Nothing checks an item's age rating between its detail and its start: an item that was opened plays, and the gate acts where items are listed ([library](library.md)).
- **Desktop session media bridge.** When `MediaSource` carries `ExtensionRequestHeaders` (an extension `webview` session merged into `Streams.playerHeaders`), `MpvEngine` opens `SessionMediaBridge` for that load: source, extra audio, subtitles and HLS/DASH resources use high-entropy opaque loopback routes, mpv connects to 127.0.0.1 with the bridge as its `http-proxy` too, so it opens nothing else, and no header args, and the bridge resolves headers per redirect hop over `AppNetwork.okHttp(relay)`, forwards Range/HEAD, streams bodies and rewrites HLS/DASH manifests (bounded size, safe XML, fail-closed routing). It closes the bridge and cancels calls on stop, release or the next source load; non-session media keeps the existing headers, relay and `ProxyBridge` path.
- **A podcast's chapters and transcript** come after the sound: the controller loads the enclosure at once, then puts each on `NowPlaying` as it comes (`podcastExtras`), without a load or a seek, and gives up on both when the item changes or closes. The transcript becomes one more subtitle track (`PlayerEngine.addSubtitles`), and shows by itself when its language is the one picked last and no captions show yet. mpv adds the file to the one it plays, once that is open. ExoPlayer takes a subtitle only with a new source, so `Media3Engine` lists the track and draws its lines by the player's clock (`AddedCaptions.kt`). A later reload has the track in its `MediaSource`.
- **Files that are still arriving.** `FileServer` gives the players an address for an `ArrivingFile`, whose readers wait for their bytes, and `MediaSource.servedBy` tells the engine. Each reader starts at the first byte wanted; a seek closes it and stops what it waited for. The engine opens nothing else for such a source, whatever the file names, and the wait has no time limit of its own (on Android, Media3 gives up after ten minutes without progress).
  - Desktop: `SocketFileServer` listens on an ephemeral port of 127.0.0.1 while it serves a file, under a random path per file, and answers `GET` and `HEAD` with a single `Range`; a file that fails ends the connection before its length. It is also mpv's `http-proxy`, and refuses every other address.
  - Android: `Media3Files` opens no port. `ServedDataSource` reads the file inside the app, outside the playback cache, so its seek bar shows no frames.
  - `ArrivingMedia` (`NowPlaying.arriving`) is such an item, today a torrent ([torrents](torrents.md#playing-while-it-arrives)) or a Telegram message ([Telegram](telegram.md#playing)): the players show who sends it, where that is known, and how fast while they wait, its subtitles become tracks, and what ends it stops the player with its own message. The controller closes it when the item changes, stops or fails.
- **Start failures and recovery.** A failed start keeps its item, part index, reused detail, start position and whether it was to play, and sets `NowPlaying.error` plus the transient `NowPlaying.errorCause` in memory only; no recovery URL is persisted or logged. `PlayerScreen` shows `SourceRecovery` when `diagnoseSourceError` recognizes the cause: a browser verification or sign-in challenge opens the extension's allowlisted interactive WebView and retries once after a completed, non-cancelled session; allowlist, rate-limit, tunnel-down, proxy-auth and unavailable-browser causes show their localized diagnostic and Try again. `PlayerController.retry()` launches the same failed start with `push = false`, part and reused detail intact, without moving the queue again or saving failed-item progress or watch history; success and opening another item clear the stale error. Cancelled sessions, browser open failures and stale results never retry. Other failures and engine errors keep `PlaybackError`, whose Retry starts the item again at the part it was on, where that stopped (a live item at its edge). Play on a failed item, from any button, key or the media session, is that same retry. Until a load ends the engine holds the previous item, paused, so Play and Pause during it do not touch the engine: the last one asked for holds once the new item is ready (`PlayerController.setPlaying`). The sleep timer, another device that starts playing ([sync](sync.md)) and a window that closes to the tray (`PlayerController.pauseUnseen`) ask for their Pause the same way. Optional metadata failures (detail, podcast extras, segments) keep their existing fallback.
- **A wait that goes nowhere.** A playback that is meant to play and gets no data for too long, with neither its position nor its buffer moving, fails as above (`Stall.kt`): the controller stops the engine, and Retry starts it again where it was. The limit is per source and learned on this device: twice the longest such wait of its last five playbacks that ended well, from 20 s to 60 s, and a Retry after a stall waits 60 s, so a source that is slow but works gets through and is remembered. A torrent or a Telegram message is not timed, since its file can take minutes to send a byte. An mpv built without curl also gives up on a server that sends nothing for 20 s (`network-timeout`, 60 s for a file the app serves); its curl does not read that option.
- **A second ask before the error.** When an extension's stream fails or stalls while it should play, the controller asks the source for the streams again and starts where it was, without showing the error; the source is told the addresses that failed (`playback`, [extensions](extensions.md)). A paused item stays paused. Once: the error shows when what that brought fails too, unless it was watched for a minute in between. After a stall the second wait is 60 s, so two dead servers take about 80 s and the second ask to show an error. Not for downloads and other local files, RSS, torrents, Telegram, built-in sources or a watch session. A start that fails, where `streams` itself throws, is an error at once.

The controller owns the queue and talks to the engine only through `PlayerEngine`; each platform and the tests supply one.

```mermaid
flowchart TB
    PC["PlayerController<br/>(sharedLogic, player)"] --> PE["PlayerEngine<br/>(sharedLogic, Engine.kt)"]
    PE --> M3["Media3Engine<br/>(androidApp)"]
    PE --> Mpv["MpvEngine<br/>(desktopApp, libmpv)"]
    PE --> Routed["RoutedMpvEngine<br/>(sharedLogic, player/mpv)"]
    Routed --> Lib["LibMpv<br/>(iosApp, libmpv)"]
    Lib -->|"http, on this device"| Bridge["TlsBridge<br/>(sharedLogic, AppNetwork's client)"]
    PE --> Fake["FakeEngine<br/>(testing)"]
    Contract["EngineContract<br/>(testing)"] -.-> Mpv
    Contract -.-> Routed
    Contract -.-> Fake
    PP["PlayerPlatform<br/>(sharedUI)"] -->|"engine"| PE
```

- Code: `PlaylistRepository.kt` in `core/sharedLogic/src/commonMain/kotlin/playlists/` and `core/sharedLogic/src/nonWebMain/kotlin/playlists/`, built by Koin in `repositoryModule` over the database, `ContentGatekeeper`, `ChannelRepository`, `FeedWrites`, `SourceCalls` and the clock (playlists: the built-ins and their creation (`ensureBuiltins`), the user's own, smart playlists (`FeedWrites.collectSmart` collects into them from the feed), synced playlists, their folders and the remote playlist thumbnails).
- Code: `QueueRepository.kt` in `core/sharedLogic/src/commonMain/kotlin/queue/` and `core/sharedLogic/src/nonWebMain/kotlin/queue/`, built by Koin from the database and `ContentGatekeeper` (the play queue: enqueue, play next and undo, reorder, remove and restore, the pointer the player advances and retreats, and the player's view of it (`navigationQueue`)).
- Code: `StreamRepository.kt` in `core/sharedLogic/src/commonMain/kotlin/stream/` and `core/sharedLogic/src/nonWebMain/kotlin/stream/` (built by Koin from the source calls, the downloads and feed DAOs, history, channels, extensions, the segment and vote providers of `integrations`, the settings and the HTTP client) resolves what an item plays (`resolveMedia`), a podcast's chapters and transcript (`podcastExtras`) and an audiobook's place at its source, reads finished downloads back from disk (`localMedia`, `localPages`, `localBook`) and applies the archive rules (`archivePlan`), reads captions as a transcript (`captionLines`), offers the comment surfaces, comments and time-synced comments (`commentSurfaces`, `hasComments`, `commentSorts`, `commentThreads`, `hasTimedComments`, `timedComments`), fetches skip segments (`fetchSegments`, `segmentActions`, `segmentColors`) and runs the DeArrow and Return YouTube Dislike lookups with their servers (`deArrowConfig`, `dislikeVotes`, `setIntegrationServer`).

## Controls

- The controls float over the picture on nearly opaque `surfaceContainer` grounds (opaque under high contrast), so they read over any frame without darkening it. Code: `PlayerHud.kt` and `PlayerPanels.kt` in `feature/player`.
- Top left, a pill with the way back and the title, over the work and its section or the creator; in fullscreen the arrow is Collapse. An episode's title has its number before it ("2. Low water"). Top right, a pill with picture-in-picture and the panel button; fullscreen adds the lock, the video's scale and, from 760dp but not on a phone on its side, the item's actions. Escape and the system back collapse the player.
- The bar is at most 1040dp wide, centred, and unclipped, so seek-bar frames and moment cards draw above it. Its first row is the position, the seek bar and the time left or the `Live` chip; a press on the time left shows the length and, from expanded, *Ends at HH:MM* (adjusted for speed). The seek bar has one piece per chapter, the one playing taller, and a dot above the track for each moment the comments name (at most one per 8dp); hovering or dragging near a dot shows its comments, and bookmarks are ticks across the track. The logo that bounces on a long wait passes under the controls and panels.
- Its second row has three zones: volume, chapter, sleep timer and A-B loop; the transport as one group (the 10 s skips from expanded, hidden when live); audio and subtitles, speed, options and fullscreen. From expanded the volume's slider comes out under the pointer or the keyboard, and stays out for touch; while it is in, the button's row is the volume control a screen reader finds and adjusts. The chapter leaves when it has no room for a readable name.
- A phone's upright video (under 600dp) has round buttons over the picture instead: back, the lock (in fullscreen and for touch), audio and subtitles, and options at the top, the transport in the middle, the time ("12:30 / 24:00", a press shows the time left), the panel button and fullscreen at the bottom over the seek bar, which has a dark edge behind it. On its side (touch, in a window under 480dp high) it has the bar without volume and the transport in the middle, or in the bar while the video loads.
- One panel at a time (Escape closes it, and the arrow keys are its sliders' while the focus is in it) opens over the video, above the bar, or over it where the height is short; under 600dp it is a `ModalBottomSheet`. The page, theater and fullscreen use the same panels. The chapters and the queue (`ChipTabs`) are one only in theater and fullscreen; on the page the side panel in a `SupportingPaneScaffold` has them.
- Audio and subtitles: two lists side by side from 560dp, else a choice at the top. Each track has its language's flag and name; the languages the user reads come first under *Your languages*, in their order (`KeptLanguagesPref`), and *Edit languages* opens them in Settings. A language with several subtitles is one expandable group (its tracks by name, else numbered), open for the languages the user reads unless *Open subtitles of my languages* is off (`OpenSubtitleGroupsPref`); a closed one says which track is in use. The button shows the flag of the subtitles in use. Subtitle style is a page of the panel: a preview, text scale 50% to 200%, background opacity 0% to 100% (65% by default), and delay -10 s to +10 s in libmpv and 0 to +10 s on Android (delayed cue emission).
- Options: tiles for Add bookmark, Screenshot, Audio only and Loop, then Picture (quality, scale, comments, Theater, and PiP on a phone), Sound (boost, Normalize volume, Skip silence) and Playback (sleep timer, A-B loop, Stats, Watch together, and the speed on a phone). A row with choices drills in; switches keep the panel open. Theater also has the `t` shortcut.
- An ad that the source's service has shown over the video (`VideoAds`, [Telegram](telegram.md#sponsored-messages)) comes only in fullscreen: a box at the bottom left, 24dp from the edges and above the bar while that is up; on a phone on its side with the controls, under the title and beside the transport. Where these leave it too little room it waits. It counts down to its close button, and its menu has About and Report; with the controls locked only its words show. Code: `VideoAdOverlay.kt`.
- Video scale: Fit, Fill/Crop, Stretch, from Options, the fullscreen tools or a pinch (`Gesture.PINCH_ZOOM`).
- Hold on the video (`Gesture.HOLD_SPEED`) plays at 2x (3x if already at least 2x) with a top-centre pill and restores the speed on release without changing the saved one.
- Lock: a button hides the overlay and ignores taps and drags; a tap shows a tonal Unlock button.
- Speed: a 0.05x slider from 0.25x to 3.0x, 0.05x steppers and preset chips.
- A series keeps its picks: the quality, subtitles (off included), audio language and speed picked in an episode are stored for its series (`player.series.<source>.<series>.<choice>`, synced) and every episode of it starts with them, a download with its audio language; when the audio tracks are inside the file or manifest, the engine is asked for that language. Among several subtitles of a language the series also keeps which one, by its name, else its place (`subtitleTrack`). Captions without a language make the series forget its pick, and a captions key pressed in an episode that has none changes nothing. The series' picks win over *Captions* and the last ones picked anywhere, which a series without its own follows; on a metered network the Data saver quality, when set, wins over the series'. An item whose parts are episodes is its own series. Code: `SeriesChoices.kt`.
- A-B loop: set A, set B, clear, with markers and a highlighted range on the seek bar; reaching B seeks to A.
- Volume boost 100% to 200% (`volume-max=200` in libmpv, `LoudnessEnhancer` in Media3).

## Autoplay

What plays by itself once an item ends. The setting `player.autoplay` (`AutoplayPref`) is on by default, syncs and is backed up; the controller reads it at each end, so it holds in the background and on both engines, which only ever hold the one item.

- In this order: the sleep timer at the end of the item stops there, Repeat plays the item again, the next part of the same work follows, then the queue's next item, then the next episode. Only the last two need autoplay on. Parts that are episodes (`PartsKind.EPISODES`) count as episodes, except in an audiobook, which is one work.
- With it off the item is saved as finished and stays, paused at its end, and the queue does not move. Next (in the app, the notification or a media key) and a pick from a list play as ever. Play starts the item again from its beginning (an item in parts: the part that ended), or goes on from where a seek left it.
- The episodes of a section load beside the item. A Next, a Previous or an end that comes earlier waits for them. When they, or the page with the next one, do not load, a message says so and has Retry; that is never taken for the last episode, and a Previous that failed neither starts the item over nor does so when tried again. A Next or Previous while the item itself still loads goes to the queue's item at once, else waits for the load and goes on from that item; with nowhere to go the item loads on.
- Whatever the setting, an item that fails to start or stops before its end leads nowhere, and what the source relates to an item never starts by itself.
- The switch is in Settings > Playback > Video and audio, and in the player's panel over the queue and the episodes, beside or below the video and on the audio page, and over the queue in full screen. A work's own parts and the related items have none, as it does not rule them.
- A [watch session](#watch-together) follows its host's autoplay and not this one, and the panel's switch is away while it runs.

## Clips in place

The viewer of a channel's pictures and videos ([UI](ui.md#overlays-and-dialogs)) plays a video where its picture stands: `PlayerController.clip` starts it with `NowPlaying.clip` set, through the same steps as anything else.

- A clip has no queue: no previous or next, no repeat, and nothing follows it by itself. Media keys do not leave it, and going on from it does not put it among the items to go back to.
- It always has its picture, whatever the audio-only settings say, and no mini player shows it.
- One of three minutes or less, or whose length is not known yet, leaves no trace: History, the archive of watched items and the handoff to other devices do not hear of it. A longer one keeps its place like any video.
- *Open in player* (`keepClip`) makes it an ordinary item at the position it has reached. Closing the viewer ends a clip, and leaves what was handed to the player; picture-in-picture and the lock screen cover the viewer without closing it, so the clip goes on and the viewer comes back where it was.
- What was playing before goes on until the person presses Play on a video. In a watch session clips do not play, and the video opens for everybody instead.

## Watch together

Each participant opens the session's video, live stream or music through their own library and extensions. The [watch session](watch-together.md) controls the item, play state, seek position and speed. The host chooses what opens next through the shared session queue, Previous, Next or end-of-item autoplay; the queue is separate from everyone's personal queue and can mix videos, live items, music, comics and books, each opening in the player or the reader. Repeat can be off, item or queue, and autoplay follows the session's own switch, which the host sets in its queue, whatever each device's [Autoplay](#autoplay) says. A guest with permission to change the current item can open a live stream, video, track, comic or book directly. Automatic segment skips use the current host's settings and send a shared seek. Manual skips and undo also send shared seeks.

Loop, A–B repeat and the sleep timer are off during the session. Automatic device-sync handoff leaves the session playback alone. Frame step works locally while paused. Volume, mute, quality, tracks and audio-only mode remain local. Leaving the session restores direct playback controls and the local playback speed.

Playback holds while any participant loads, buffers or pauses under the host's "pause makes only me not ready" mode. Starting an item or resuming after a group pause waits for everyone to be ready, then counts down 3, 2, 1 on the shared clock before playback advances; the host can choose Start now to leave unready participants behind. A device can report Ready as soon as its engine can play the item, even while the item is paused. A participant whose item fails to load waits for the next one. A guest opens the item before its first clock sample and applies play state and position once it can estimate the host's clock.

While playing, the player checks drift from the session position every 500 ms. Up to 150 ms of drift uses the session speed. Over 150 ms through 1,500 ms adjusts the speed by subtracting the signed drift in milliseconds divided by 10,000 from the rate multiplier. The multiplier stays between 0.95× and 1.05×. Over 1,500 ms seeks to the session position and restores the session speed. While paused or stalled, a difference over 250 ms triggers one seek to the held position.

Live items sync by distance behind each device's live edge instead of an absolute position. The host announces its distance and seekable window when its engine reports a live edge; each device targets `durationMillis - distance`, clamped to its own window, and Go live or a seek sends the edge distance to everyone. A live item without an engine-reported edge stays on absolute position. A guest whose window cannot reach the host's distance within a 250 ms tolerance reports it and plays at its oldest reachable point; the session chip and participant list show that it cannot reach the shared live position. Live chat stays local.

## Gestures

- In fullscreen the video is split in thirds: left brightness, middle swipe down leaves fullscreen, right volume. Each has its own switch in Settings > Playback > Gestures, and a third whose gesture is off does nothing. Double-tap seek keeps its halves.
- Swipe down outside fullscreen collapses to the mini-player (`SWIPE_DOWN_MINIMIZE`, on by default); swipe up enters fullscreen. A level bar shows while dragging, on the side away from the finger.
- Android, app only or system (`device.player.systemVolume`, `device.player.systemBrightness`, both off by default). Volume: the player's volume, or the `STREAM_MUSIC` volume with the player at 100%. Brightness: the activity window's brightness while the expanded player shows (kept in memory, reset when the player goes), or `Settings.System.SCREEN_BRIGHTNESS`, which needs `WRITE_SETTINGS` (requested with `ACTION_MANAGE_WRITE_SETTINGS` when the user picks System; app only until granted).
- The desktop dims the video with a black overlay (never brighter) for the session; the system toggles are hidden there.
- These sit behind `PlayerPlatform.levels`, so shared UI holds no Android code.

## Video page

- The back arrow sits on the video's top bar before the title, hides with the controls, and is the collapse arrow in fullscreen. Escape and the system Back collapse the player.
- The page sits on the chrome with no rail column; panes take the whole width, inset as the content card is. The video and its details are two rounded cards, one under the other. Under 600dp wide or 480dp tall the frame goes: no pane margins, cards or rounded corners, the video fills the width and the details sit below it inside the system bar and cutout insets.
- Under the video: the title with its [translate icon](ui.md#text-translated-by-ai), a line that says where the item is from, the actions (beside the title from an expanded card, else below), the About, then the comments. The line is a link: an episode's has its work, section and date and opens the work, anything else's has the channel, views and date and opens the channel, or a channel list when the item credits several. A Follow button (`FilledTonalButton`, opening the same `SubscribeDialog` as the channel page) or, once followed, an Unfollow `OutlinedButton` comes after it. With several channels the control opens the list, whose rows act per channel and source. An item without a channel has the views and date as plain text, or no line.
- The About is the shared one ([UI](ui.md#detail-pages)) in a card: the description, then the facts the source gave (the work an entry is part of, each creator, narrators, category, date, length, views, likes, source) and Open in browser. The work and a creator open their pages. A live stream has no length. From a medium width the closed card shows the first two lines of the description and *Show details*; on a phone there is no card until the arrow at the title's end opens it. The card starts closed, and opens by itself only when the item has no comments below (the source offers none, the item is live, or Settings > Content & languages > Hide or the source's switch turned them off). The user's pick holds for the item. An item the content gate blurs or hides has no arrow and no card.
- Actions: connected Like | Dislike toggles with their counts once known, then Save to playlist, Download and More as round icon buttons (`RoundAction`). More is the same item menu as elsewhere, and holds Watch later, the audio-only download and Watch together. After a failed download the Download button tries it again in the format it had, and, where the item may have a picture, the menu has the other one, Download audio only or Download video ([downloads](downloads.md)).
- Beside the panel (two panes) the comments end the page, under a heading whose menu picks their order. On one pane a card with the start of the first comment opens them in the bottom sheet, in place of the panel, and *Up next* follows it: up to 10 of the parts after the one playing, else of the queue, else of the entries after it, else of the related items, with *See all* for the panel, on the tab of that list. The keyboard's focus goes into the sheet and back to the card when it closes. An item with no comments that starts while the sheet is up has the panel in it. A loading indicator shows until the source is known; an empty list says No comments. With Settings > Notifications & refresh > Load more as you scroll > Comments off a Load comments button holds their place and nothing loads, the first page included; later pages keep Load more.

## Audio page

- What only sounds has a page of its own (`AudioPlayer.kt` in `feature/player`): a podcast or an audiobook whose source gives no picture, music whose streams are all audio, and anything playing audio only. `showsAudioPage` decides it. While an item loads, and while a podcast's adaptive stream has not told its pictures, the player stays on the page it has; one that has just opened takes a podcast or an audiobook for sound. *Play video* in the page's menu turns audio only off and brings the video page.
- A square cover lies over a backdrop of its colour, the one the detail pages use ([UI](ui.md#detail-pages)), blurred and without the colour when the content gate blurs the item or cover colours are off (Settings > Appearance). It takes the height the controls leave it; a window under 440dp of page height has it beside them.
- Under it are the title with its [translate icon](ui.md#text-translated-by-ai), the creator (a link to their page), the part of a book or an album, the seek bar with chapters, segments, bookmarks and the A-B loop, and the times. A press on the time left swaps it with the length and *Ends at*, which leaves when it has no room.
- The transport is Shuffle, back 10 s, Play, forward 10 s and the sleep timer. Music has Previous and Next in place of the skips; speech has them in the menu. Shuffle puts what is up next in another, random order once, with Undo, which a second shuffle replaces. A live item has no skips, and a `Live` chip in place of the time left.
- The tools are chips: speed, Repeat (music), Skip silence, Bookmark, Volume from 600dp (with an icon while muted), and the sleep timer and the A-B loop while they are on. The menu has the item's own actions (after a failed download also Download, which tries it again as it was, and the other format where the item has a picture), Watch together and *Playback options*, a menu or a sheet: volume, volume boost, audio language, comments, A-B loop, Normalize volume, Repeat and Stats.
- The panel has the tabs the item has something for: Queue (always), Transcript, Parts or Chapters, About, Up next, Comments, Chat and Bookmarks. It opens on the queue, else on the parts, else on what is related, and stays on the tab last pressed while the page is open. A podcast or an audiobook with captions and no transcript has the captions in Transcript (`captionsToRead`: the captions language, else the one spoken, else the first; a source's own before automatic ones), unless only the engine can read them, as those inside an HLS stream; captions that could not be read are asked for again a few times while the item plays. It is beside the player on a window with two panes, 424, 480 or 640dp wide, at the step it or the video's panel was last dragged to. On any other window it is in a bottom sheet that peeks with what plays next, without what the content gate hides and with the title of what it blurs masked; Back and Escape close the sheet before the player.
- Swipe down on the cover collapses the player once the page is scrolled to its top; any other vertical swipe on it scrolls the page. The keyboard shortcuts are the player's own ([Controls](#controls)). A failure takes the place of the controls, with Retry or the way to recover the source.

## Comments

- Regular comments: an extension implements `comments(id, cursor, order?, source?)` returning `Page<Comment>` (API 1.18.0, no capability). A null cursor is the first page; a `Comment.repliesCursor` passed as cursor returns that comment's replies. `Comment` is `{id, text, author?, publishedAtMillis?, likes?, replies?, repliesCursor?, pinned, byCreator, hearted}`. Read-only. Pages load as the list nears its end, replies when expanded.
- The order is one global synced setting, `player.commentOrder`: Most liked, Most recent, Hearted by creator. The host maps it to a source order (`newest` for Most recent, else `top`), passed only when `Manifest.commentSorts` (API 1.21.0, overridable per `SourceSpec`) lists it, else the first listed; a source with none gets nothing. The host sorts the loaded comments itself (stable, missing values last, pinned first); Hearted by creator filters the pages loaded so far.
- Regular comments sit below the video page's About, or in its sheet on one pane, and load on demand. The host sorts; the source's own order is only a hint.
- Time-synced comments (capability `timed-comments`, API 1.14.0): `timedComments(id, fromSeconds)` returns the comments in `[fromSeconds, untilSeconds)`; the host asks for the next window near `untilSeconds` and after a seek. The app draws them on both platforms, not as subtitles.
- The Comments control has three modes: Off, Side panel (a list that follows playback) and Over the video (scrolling, top and bottom comments). `player.comments`, per device, default Side panel. Timed comments and live chat share these modes. The audio page has no video to draw over: it offers Off and Side panel, and shows Over the video as Side panel without changing the setting.
- Out of scope: posting, liking, translating, keyword filtering, chat login, deletions, subs, raids and third-party emotes. Emote and badge images load like thumbnails and are not gated by `domains`. Tests replay chat output and frames recorded through the harness, with no live socket.

## Live chat

- Read-only chat for live items, in the same two modes as time-synced comments. The app owns the socket; the extension owns the protocol (`chat(id)`, `chatParse(frames)`, capability `chat`).
- The URL must be `wss` and its host must pass the `http` allowlist. Frames are batched (up to 100 or 250 ms); `reply` frames are sent back. `ChatEndpoint.binary` passes frames base64-encoded both ways.
- An extension that needs a socket host other than its own lists it in `domains`, which the user approves on update.
- Reconnect backoff 1, 2, 5, 10, 30 s, calling `chat` again each time; gives up after 8 failures in a row and stops when the player leaves the item. `{ unavailable }` shows its reason and opens no socket.

## Where the pieces come from

Subtitles, comments, live chat and seek bar frames each have their own source; all but the seek bar frames come from the extension.

```mermaid
flowchart LR
    Ext["Extension"] -->|"streams(id).subtitles"| Prep["prepareSubtitles<br/>(WebVTT when the engine lacks the format)"]
    Prep --> MS["MediaSource.subtitles"]
    MS --> Eng["PlayerEngine"]
    Ext -->|"comments(id, cursor, order)"| Sort["host sorts<br/>(player.commentOrder)"]
    Sort --> Page["video page, Comments"]
    Ext -->|"timedComments(id, fromSeconds)"| Track["TimedCommentsTrack"]
    Ext -->|"chat(id)"| Conn["KtorChatConnector (wss)"]
    Conn -->|"frames, batched"| Parse["chatParse(frames)"]
    Parse --> Msg["ChatEvent.Messages"]
    Track --> Mode["player.comments<br/>Off, Side panel, Over the video"]
    Msg --> Mode
    Eng -->|"buffered bytes"| Grab["FrameGrabber<br/>(PlayerPlatform.frames)"]
    Grab --> Seek["SeekPreview, seek bar"]
```

## Subtitles

- A track's format is `Subtitle.format` (API 1.14.0), else the URL suffix, else sniffing. mpv reads vtt, srt and ass (ass untouched); Media3 reads vtt, srt and ttml. Anything else (bcc, ttml on desktop, ass on Android) is downloaded and converted to WebVTT; a failed conversion is passed through. Downloads keep vtt, srt and ass as they are.
- Playback does not wait for subtitles. mpv gets each one after it has opened the video (`async sub-add`), so a server that does not answer costs that track alone, and the list keeps the source's order whatever order they arrive in. A better match that arrives later replaces the one the app picked, never the user's, and a file the engine opens again gets the tracks it had. A conversion (above) holds the start for 5 s at most (twice with a translated track); a track not ready by then passes through. Tracks in the caption language that would show, then those in *Languages I read*, are converted first; the list keeps the source's order.
- Subtitles and audio languages are listed with the [flag](library.md#languages-and-titles) of their language, those in *Languages I read* first, in the user's order (by primary subtag), then the others in the source's order. The order changes neither the track that plays nor its label. Code: `controlState` in `Controls.kt`.

### Subtitles by AI

`TranslatedSubtitles` makes one more track of what plays with [the provider for subtitles](library.md#translation-providers), `controlState` tells the screens how it stands (`ControlState.ai`), and no list has the track itself.

- **When.** The item has a subtitle file and none in the person's language: not of its own, not inside the video, and none that its source translates. Live items, and tracks inside a file alone, have nothing to translate, and what the content gate covers is [not sent](ui.md#text-translated-by-ai). The track it is made from is one the provider can translate now, in a known language, written rather than automatic, and in the language that is spoken, in that order.
- **On demand** it waits for its row in the panel. **Automatic** starts it where captions are on, in the person's language or in one they do not read; captions that are off stay off, a subtitle picked by its name stays, and so does one in a language they read. A pick is remembered as the caption language, as any other.
- **While it is made** the subtitles in use stay until the first line is there, and a line without a translation shows as it is said. The engine gets the lines anew when less than a minute of them is left (`PlayerEngine.updateSubtitles`). mpv reads the file again (`sub-reload`), which also shows it, so for a track that is not in use this waits until it is picked; Media3 draws added lines itself.
- **In the panel** the row has the language, who translates and from what, and *3 min ahead* or *translating* until all is done. A failure says why, and a tap tries again. What this device lacks is [asked first](ui.md#text-translated-by-ai). The source's own rows say *From your source*, and *Translate with* opens the choice of Settings.
- Turning AI or the provider off gives back the source's subtitles that were in use. `c` turns off the ones by AI and brings them back.

```mermaid
stateDiagram-v2
    [*] --> Offered: no subtitles in the person's language
    Offered --> Running: picked, or automatic
    Running --> Done: every line
    Running --> Failed: the provider failed
    Failed --> Running: tried again
    Running --> Offered: others picked, or off
    Done --> Offered: others picked, or off
```

## Seek bar frames

- Over the buffered part of an on-demand video a small frame (the keyframe at or before the pointed time, 256 px wide) stands above the label; live shows none. It adds no network request.
- `SeekPreview` (`core/sharedLogic/src/commonMain/kotlin/player/SeekPreview.kt`): times round down to 1 s, 32 frames are kept, one grab runs at a time with only the latest request waiting, at least 60 ms apart. Each platform supplies a `FrameGrabber` through `PlayerPlatform.frames`; it decodes only what the engine holds and returns null otherwise.
- Desktop: mpv writes its cache from the keyframe into a local clip (`dump-cache`); a hidden libmpv handle (no video, no audio, one decoder thread, `vf=scale=256`), started off the main thread when the first video opens, screenshots the clip's first picture and stops.
- iOS: as on the desktop, with the pixels read from the hidden libmpv (`screenshot-raw`). `CachedFrames` (common) holds the steps, `HiddenMpv` the handle, which can open only local files.
- Android: web video plays through a 200 MB LRU disk cache (`SimpleCache`, `playback` in the app's cache directory, cleared by Android's Clear cache). Progressive streams are read by `MediaMetadataRetriever` from cached bytes only. HLS and DASH (not live) write what playback downloads through `WriteThroughDataSource` (`app/androidApp/src/main/kotlin/player/WriteThroughDataSource.kt`), so playlists and manifests are never served stale. `SegmentLookup` (`app/androidApp/src/main/kotlin/player/SegmentLookup.kt`) finds a cached segment and its initialization for the time, playing rendition first; `KeyframeDecoder` reads them with `MediaExtractorCompat` (`media3-inspector`) and decodes the first keyframe with `MediaCodec`, a software decoder first. Live, encrypted HLS and uncached times show the label only. Each frame's time and decoder go to the diagnostics fact `seek bar frame`.
- The preview steps from keyframe or segment to segment; a part evicted from the cache shows the label only though the bar paints it buffered.

## Live rewind

- On the desktop, a live HLS stream without a separate audio track can be rewound. The engine reads the media playlist (following a master's first variant) and takes the window as the segment count times the mean segment length. The seek range is that window up to the live edge.
- A seek inside mpv's demuxer cache seeks in place; otherwise mpv reopens the stream with `live_start_index=-N` in `demuxer-lavf-o`, N segments back (at least 3, at most the window minus one), and the position is kept on the stream's own timeline. Going to the live edge reopens 3 segments back.
- Media3 (Android) plays a live stream with its default live configuration and has no rewind beyond what the playlist offers.
- A live DASH stream finds its edge by a clock. On Android that is the one the manifest names (`UTCTiming` with the time itself, or an HTTP address asked through the app's network), else the device's: a manifest with none, or with an NTP server, never makes the app ask a time server. mpv always uses the device's.

## iOS

iOS plays with libmpv inside the app: the static LGPL libraries of MPVKit, which `scripts/ios/libmpv.sh` fetches by hash, and two filters it compiles, called from Kotlin through the C bindings of mpv_kmp.

- `RoutedMpvEngine` (common, tested on the JVM) holds the desktop engine's rules over `MpvPort`; `LibMpv` is that port, and starts with the first load. Every request goes through a loopback proxy to the app's own client, which checks TLS ([network.md](network.md#one-network-for-the-app)); what cannot be played that way ends in `EngineState.error`.
- Refused: plain `http`, other schemes, and media of an extension's signed-in session, since there is no `SessionMediaBridge`.
- Skip silence and Normalize volume are the desktop's `af` chain by the desktop's rules (`audioFilters`): silence is skipped only in a file without a picture, by its tracks, so a video whose picture is off in the background keeps its time. The position of a sound lags behind its file by the silence that was cut.
- MPVKit's FFmpeg lacks their filters, `silenceremove` and `dynaudnorm`. `scripts/ios/libmpv.sh` compiles both from the same version's sources, fetched by hash, into `libTybaFilters.a`, with FFmpeg's own `allfilters.c` over a list of the library's filters and these two. Linked first, it takes the place of the library's `allfilters.o`. The build stops when the library is another FFmpeg version or its filter struct has another size.
- Picture-in-picture (`FloatingWindow`) opens from the player's button, and by itself when the app leaves the screen while a video plays. It has play, pause and skip; closing it pauses, going back to the app does not. Coming back closes a window that opened by itself; one from the button stays. It closes by itself, without pausing, when what plays has no picture. Not tried on a real iPhone; the proof is an iPad simulator's (`scripts/ios/floating-proof.sh`), since an iPhone simulator has no such window.
- iOS lets no app use the GPU off the screen, so in the window the processor draws: `FloatingScreen` has mpv's software renderer fill pictures of at most 960 pixels a side for an `AVSampleBufferDisplayLayer`. mpv takes one renderer at a time, so `BackgroundVideo` turns `vid` off, changes the renderer and turns it on again. The colour correction is a shader, so the window's picture is uncorrected; that renderer does not turn a video that says it is rotated either, and one with non-square pixels gets black bars.
- The [colour correction](ui.md#color-correction) for media is an mpv shader (`correctionShader`, one file per matrix in the temporary folder), since a Compose filter would hide the native view. Subtitles are drawn over it, uncorrected.
- Picture: `VideoScreen` draws with OpenGL ES through mpv's render API, on its own queue, into one `PictureView` that moves between the places that show the player. VideoToolbox decodes, 10-bit video as 8-bit; dav1d and FFmpeg decode the rest. Chroma is scaled bilinear (`openGlEsOptions`), since mpv's separable scalers misread the planes OpenGL ES makes of a hardware decoded frame and the picture turns green and magenta.
- A screenshot is mpv's frame as pixels (`screenshot-raw`), since FFmpeg there has no image encoder; the app makes the PNG and adds it to Photos, with leave to add alone (`PhotoScreenshots`). HDR is saved as decoded, with no tone mapping.
- Background: with no window open, the picture stops before the app leaves the screen (`BackgroundVideo` turns `vid` off, as iOS ends an app that draws there) and the sound goes on. A call or unplugged headphones pause; the lock screen shows the title, as AI translated it where it did (`playingTitle`), [unless it is masked](#what-plays-under-the-content-gate), the position and the controls (`PlaybackSession`).
- `scripts/ios/proof.sh` plays a clip on the simulator in `.github/workflows/ios.yml`, from a file and over HTTPS, saves a screenshot, takes frames for the seek bar, compares the colours of a clip with and without the correction, and checks that a sound with 30 s of silence ends sooner than that silence is long, with both filters on, and that a server with an unsigned certificate is refused.

## What plays, under the content gate

- What the [content gate](ui.md) blurs or hides is not named where it plays on outside the open player, nor in the open player's item menu and in its row of a queue and of the episodes. `ContentGate.mayName(NowPlaying)` (`core/sharedLogic/src/commonMain/kotlin/player/PlayingGate.kt`) decides, by the stricter of the item's rating and its detail's. Both styles mask: a sound that plays must stay in reach of pause and close, so Hide takes nothing away here.
- Mini player, floating player and the reader's player bar: the title and creator line are dots under a blur, a screen reader hears "Adult content, blurred", and an opaque cover with a crossed eye stands over the video or in place of the artwork (`PlayingMask.kt` in `ui-core`). The controls work as ever.
- Media session, media notification and lock screen: the app's name as the title, with no creator and no artwork. On Android `Media3Engine.follow` changes the metadata of the loaded item without loading it again, and sets every text to empty, since Media3 would else fill it from the tags inside the file; until the gate is known nothing is named. On iOS `PlaybackSession` does it.
- The notification of Android's Read aloud says only "Read aloud".
- The open player, with its parts, chapters and transcript, the readers and picture-in-picture keep showing what the person opened. Its item menu, its lists and what it has AI translate ask the gate: the row of the item in a queue (the player's, Library's or a watch session's) is blurred or left out as any other there. Under Episodes every row the gate blurs or hides is masked and none is left out, the others by their own rating.

## Readers

- Audio keeps playing under the comic and book readers, with its notification and tray controls; any audio pairs with any reader. A video plays as audio only while a reader covers it and gets its picture back when the reader closes or the full player opens (not remembered).
- While something plays, a Material 3 floating toolbar sits at the bottom end: cover in a progress ring (a tap opens the full player, whose back returns to the same page), play/pause, next. No close button. It sits above the bottom bar, and beside an open panel, while bars show and above the page chip otherwise; taps never turn a page. Dragging it sideways tucks it into half a cover bubble at that edge, a tap restores it. The state is `device.reader.player` (shown, tucked at start, tucked at end), shared by both readers, kept out of backups. On desktop Ctrl+Shift+M tucks and restores it.
- The full player draws above a reader and back closes only the player.
- Comic chapter transition: the end page is a stop; landing on it opens nothing, and one more forward turn (swipe, edge tap, key, wheel, or scrolling past the footer in vertical mode) or Read next opens the next chapter. With chapters missing in between only Read next opens it. A re-pair of screens keeps the reader on the end page. A turn back past the first page, or the previous-chapter button, opens the previous chapter on its last screen; opening from a list or bookmark keeps the saved place. Paged pages and spread slots show a portrait box on `surfaceContainer` with a loading indicator until the image loads; errors keep the per-slot Retry.

Decisions: [Comments and live chat](adr/0011-comments-and-live-chat.md).
