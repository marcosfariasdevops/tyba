# Downloads and archive

How Tyba downloads streams and comic chapters, and how it archives what the user watched.

## Downloader

- The built-in downloader fetches the streams an extension resolved. Separate audio and video streams are muxed with ffmpeg on desktop, with the FFmpeg libraries of its player on iOS (`app/iosApp/Tyba/Remux.c`; both write Matroska, which takes any codec) and with the Media3 MP4 muxer on Android.
- A stream that is only an HLS or DASH manifest downloads on desktop and iOS; on Android such an item is "Download unavailable".
- A manifest download saves the best video under the asked height (among equals, the one with the best audio in its ffprobe program) and one audio: the best of all when more than one variant names it, else the best that only the video's program has, else the best in that program, else the best of all. So audio muxed into another variant, which would fetch all of that variant, is left.
- An optional desktop setting may use a yt-dlp the user installed. Tyba never bundles it.
- Files live in app storage, movable to an SD card or the desktop Videos folder. There is no re-encoding.
- Each archived item costs a second fetch of the stream.
- A download saves subtitles beside the video, as the synced *Settings › Downloads & storage › Subtitles* says, manual and archive alike (`pickSubtitles`). *My languages and the original* (default) keeps those of *Languages I read* and of the original: the audio marked original, else the work's `originalLanguage`, else the first subtitle a person made. *All* keeps every one listed. *Choose languages* keeps the picked ones (until one is picked, *Languages I read*), and the original's when none of them is listed. Outside *All*, a language keeps its automatic subtitles only when no person made one. A torrent keeps the subtitle files it carries ([torrents](torrents.md#downloading-to-keep)).
- A finished video or audio download can get more: *Download subtitles* in its menu asks the source again and fetches the picked ones alone (`DownloadManager.subtitles` and `addSubtitles`). It needs the network and the extension; torrents, Telegram, comics and books do not offer it.
- A plain retry or resume keeps the row's format, full or audio only, and its partial files, and so does the Download of a work group or of an entry's row. Only the player's menu offers the other format, for a failed or missing row: picking it drops the partial files, wherever they are, and a queued, running or finished row keeps its format.
- A file a stopped row still points at (an SD card put back) goes only once its replacement is there, also when the downloads move to another folder.
- A file of a torrent goes through the same queue ([torrents](torrents.md#downloading-to-keep)): `DownloadManager` hands it to `TorrentDownloads` instead of resolving streams.
- Downloads are not synced (rows are backed up, files are not).
- Progress is written to the row up to twice a second per download, and per page of a chapter, so what is read while the app or its Android worker runs asks for no finished row: `DownloadManager.activeCount()` for the badge on Library, `running()` for Android's notification, `row()` for the actions of one item. `downloads()` returns every row with its stored details, for the screens that list them. Android's progress notification shows on the lock screen, so it names a single running download only where the content gate shows it, and counts no download the gate hides.
- A relayed source downloads through the relay peer: `SourceRelay.proxyFor(source)` hands the fetch its HTTP client, and what fetches a manifest for ffmpeg (the desktop's `DownloadBridge`, `BridgedManifests` on iOS) takes the same route from `RelayContext`.
- On the desktop, ffprobe and ffmpeg fetch a manifest download only through a `DownloadBridge`, a loopback proxy that lives as long as the download ([Network](network.md#one-network-for-the-app)): it opens each address over `AppNetwork.okHttp(relay)` with the item's headers, resolved per address when they are `ExtensionRequestHeaders`, and ffmpeg has no headers in its arguments and no other way out. ffmpeg skips a segment it cannot get and still ends well, so the bridge tries a 408, 429 or 5xx answer or a failed connection up to three times, and a playlist, key or segment that then did not arrive whole while ffmpeg was saving fails the attempt, which the queue retries as any other. It waits for as long as `Retry-After` says, up to 45 s after it first asked, and gives up when that is longer. A server that failed for three addresses in a row is asked once for each further one until it answers. When a server sends the whole file for a byte range, which ffmpeg does not take, the bridge cuts the range out; past 256 MiB thrown away in one download, or 60 s for one range, it counts as a loss. Cancellation, failure or completion closes the bridge and cancels its calls.
- `Arrivals` tells what a manifest download lost, for both platforms, from the requests FFmpeg makes. What did not arrive is no loss when FFmpeg does not need it:
  - A variant whose playlist did not arrive when the streams were read either: it stays missing.
  - A segment of a variant, rendition or DASH track that is not saved. FFmpeg opens all of them and reads on in the ones it saves, so a missing segment counts once FFmpeg asks for more of that playlist after it began to write, or has asked for all of it. A playlist without an end, a segment that two playlists share, a playlist whose segments are parts of one file, and a DASH track whose length the manifest does not tell count at once.
  - A segment past the end of a DASH track whose segments are counted from a `duration` or an `r="-1"`: any that the manifest has no room for (`DashSegments`), and up to two more, since a track may end a little early.
  - More than two at the end of such a track, on the desktop, when the server answers 404 or 410 for them and another track of more than two segments goes on to its end, one that is saved or that went on after this one ended. ffmpeg ends a DASH input with the first track that ends, so on the desktop it gets an input for each track; iOS reads them in one, where this stays a loss.
- FFmpeg 7.1.1 and later refuse an HLS segment that is not named as media (`.ts`, `.m4s`), and some sites name theirs as images. The download takes them, as the player does: iOS always sets `extension_picky=0`; the desktop sets it once ffprobe said it refused a segment for it, since an older ffmpeg and its DASH reader stop at the option. The protocol and format whitelists stay.
- ffmpeg takes a DASH timeline that repeats its last segment to the end (`r="-1"`) for one segment, or for a wrong number of them, so the bridge writes the number into the manifest (`withCountedRepeats`).
- iOS runs no other program, so `BridgedManifests` hands the libraries (`ManifestCopier`, `Remux.c`) a loopback proxy that lives as long as the download, whose requests the player's `TlsBridge` makes with the app's own client, always over TLS. It adds the item's headers per address, tries a 5xx answer or a failed connection up to three times, and has the same losses. What no answer came for (iOS took the socket of the proxy, or the address cannot be read) fails the copy in `Remux.c`. A download or a join that does not finish leaves no file.

### Off the screen on iOS

iOS suspends the app soon after it leaves the screen, unless it plays.

- A file that the app was fetching on a direct route goes on: as the app leaves, `FileFetch` hands the rest of it to a background NSURLSession (`IosSystemDownloads`), which works in a process of the system's, also while the app is gone, and wakes the app at the end. It gets a file only when the server told its size, the address is `https`, the route has no proxy, tunnel, DNS over HTTPS or relay, and the item needs no header beyond the user agent, referrer, origin and what is accepted, since iOS repeats every header to a site it is redirected to. When the route changes, or the source goes through a relay, the app cancels its tasks.
- Anything else (a manifest, pages, a join, a file with a cookie) runs for the half minute iOS allows (`OffScreenDownloads`). A few seconds before the end the queue is held: rows go back to `QUEUED` with their partial files and no failed attempt, and go on when the app returns, or in a processing task (`BGProcessingTask`), which iOS runs when it likes, mostly while charging. A row whose source goes through another device waits from the moment device sync closes (`RelayedWork`, [Sync](sync.md)) until the app is back and that device relays, or on the automatic route one that has the source, for up to 15 s; after that it runs and fails as anywhere. A row that is blocked meanwhile waits too, when device sync is on and the automatic route may send its source through a device; its source's others go on, since one item may be blocked where the rest are not. A background refresh that queues downloads asks for a processing task too.
- iOS puts off what is asked for off the screen, until Wi-Fi and power if it likes. So a file that begins there (the audio, once iOS has the video) stays with the app until its time is nearly over (`HandOver`), and on return the app takes back each task that has no byte yet. Pausing a file that iOS fetches loses what only iOS had. Force-quitting the app cancels its tasks.
- A download the user asked for that finishes off the screen posts a notification, where the user allowed them, without the title when the content gate blurs it; a tap opens the item, once the app is unlocked.

The path of one download, from the choice to the library row, and the relay route for a relayed source.

```mermaid
flowchart TD
    A["DownloadManager.download (MANUAL)<br/>or archive (ARCHIVE)"] --> Q["downloads row, status QUEUED"]
    Q --> C["claim: oldest runnable row<br/>MAX_PARALLEL_DOWNLOADS = 2"]
    C --> R["status RUNNING, process"]
    R --> T{"entry type"}
    T -->|"paged, BOOK, downloadsChapters"| O["processChapter, processBook,<br/>processAudiobook:<br/>pages, content or streams resolved"]
    T -->|"@torrent"| TO["TorrentDownloads.fetch:<br/>arrives in the torrent's data,<br/>then shared until the ratio"]
    T -->|"video, music, podcast"| S["resolve streams, chooseDownload"]
    S --> U{"DownloadChoice"}
    U -->|"Unavailable: error unavailable"| F["FAILED"]
    O -->|"nothing to fetch, or book rejected"| F
    R -->|"any other error: attempts left,<br/>again after a delay"| Q
    R -->|"any other error: attempts used up"| F
    U -->|"Single, Separate, Manifest"| P1["sourceRelay.proxyFor<br/>null: direct http, else relay.http"]
    O --> P2["sourceRelay.proxyFor<br/>null: direct http, else relay.http"]
    P1 --> FE["ArtifactFetcher.fetch<br/>keeps ExtensionRequestHeaders wrapper<br/>RelayContext for the DownloadBridge of ffmpeg"]
    P2 --> D["fetch into the download location"]
    FE --> D
    TO --> DONE
    D --> DONE["status DONE: completeIfRunning (streams, EPUB),<br/>completeChapterIfRunning (paged, HTML book),<br/>completeAudiobookIfRunning (audiobook)"]
```

## Archive as you go

- Off by default: a card on the feed offers it once, and it lives in Settings > Downloads & storage.
- It triggers after 30 s of playback, or for every new item of an "always archive" creator, as a background download at the watched quality. Live streams and items played from a downloaded file are not archived.
- A 10 GB default cap evicts the oldest-watched first. Pinned items and manual downloads are never evicted.
- An item evicted from the archive goes on the removed list (device-only, the newest 500) and is not downloaded ahead again until restored.

The archive request path: the triggers, the removed list, the rules and the cap.

```mermaid
flowchart TD
    W["watchPlayback: ArchiveTrigger<br/>after 30 s of playback"] --> AW{"archiveWatched:<br/>ArchivePref downloads.archive"}
    AW -->|"off"| X["nothing"]
    AW -->|"on"| AR["archive"]
    AA["queueAlwaysArchive:<br/>new feed item of an always archive creator"] --> AR
    AR --> G{"archivable type,<br/>not SERIES, no downloads row,<br/>key not in RemovedDownloadsPref"}
    G -->|"no"| X
    G -->|"yes"| PL["StreamRepository.archivePlan:<br/>ArchiveRulesPref downloads.archiveRules<br/>first match wins"]
    PL -->|"NEVER"| X
    PL -->|"ARCHIVE, AUDIO_ONLY, MAX_QUALITY"| ROW["downloads row<br/>kind ARCHIVE, QUEUED"]
    ROW --> RUN["claim waits for host.unmetered<br/>when ArchiveWifiOnlyPref is on,<br/>then process: evictArchive<br/>(no skip) before the type branch,<br/>status DONE"]
    RUN --> EV{"evictArchive: archiveUsedBytes over<br/>ArchiveCapPref downloads.capBytes"}
    RUN --> AF["video, music, podcast only:<br/>evictArchive again after DONE,<br/>skip = e.key"]
    AF --> EV
    EV -->|"yes"| EP["evictionPlan: oldest watched first,<br/>isEvictable only, never the skipped new file"]
    EP --> DEL["delete: files removed,<br/>key added to RemovedDownloadsPref"]
```

## Archive rules

- Ordered, first match wins, stored as the synced setting `downloads.archiveRules`.
- A rule matches source, content type (video, music, podcast) and length (longer than 15 min, 30 min, 1 h, 2 h; unknown length never matches).
- A rule acts as archive, never, audio only, or at most a height (360p to 1080p, lowering only).
- Manual downloads ignore the rules. A rule change affects only later items. An item the rules skip is not on the removed list.

The rule check inside `StreamRepository.archivePlan`, one rule at a time.

```mermaid
flowchart TD
    I["PlayItem, height, audioOnly"] --> M{"first ArchiveRule where<br/>source, type, longerThanSeconds match"}
    M -->|"none"| A0["ArchivePlan: height, audioOnly unchanged"]
    M -->|"found"| AC{"rule.action"}
    AC -->|"ARCHIVE"| A0
    AC -->|"NEVER"| N["null: not archived,<br/>not on the removed list"]
    AC -->|"AUDIO_ONLY"| A1["ArchivePlan: audioOnly true"]
    AC -->|"MAX_QUALITY"| A2["ArchivePlan: min of height and maxHeight,<br/>maxHeight when height is unknown,<br/>height kept when maxHeight is unset"]
```

## Comic chapters

- A chapter is an ordinary `downloads` row (`type = COMIC`) whose `path` is a directory of page files with `pages.json`. Pages are fetched into `<fileBase>.chapter.part/`, renamed when complete; `pagesDone` and `pageCount` track progress.
- A comic that its source gives as one file (CBZ, [reader](reader.md#comic-model)) is saved like any such file and then unpacked into the same directory, so it reads, moves and is deleted as any chapter. A refused one fails at once.
- A directory is deleted or moved only under a managed location, never at a location root, and only when it holds `pages.json`.
- An extension's pages are fetched four at once, shared by all its chapters in the queue. A page that fails while others were asked beside it (not with 404 or 410, and not a file that cannot be written) is asked once more, alone, after every earlier request has ended; from then on the source gets one page at a time: until the app closes when the server answered (403, 429, 503 or another status), and after a lost connection or a timeout only until four pages in a row arrived alone or none is on its way. For a source that loses pages whenever they go together that row doubles each time (8, 16, up to 64) and takes at least twenty times as long as the page took to fail; it is four again once 64 pages arrived with none lost beside others. A 429 or 503 slows the source with nothing beside it too, and pauses the source for `Retry-After` in seconds (1 s when it names none, at most 30 s; a longer one fails the attempt at once). One page at a time from the start: a built-in or relayed source, one with a fixed rate limit, and every source while the WireGuard tunnel is on. After a page fails for good none starts, those on their way are kept, and the error is that of the first of them in page order.
- The reader reads local pages first, so chapters work offline.
- Signed page URLs can expire: a resumed row may fail, and a changed page list restarts the chapter.
- Chapters are picked by hand on the series page (Unread, Read or All; first 5, 10, 20 or all) or by volume.
- Comic downloads have no free-space cap of their own beyond archive eviction for rows ahead.

## Download ahead and delete after read

- Two synced global settings in Settings > Downloads & storage > Comic chapters: **Download ahead** (off, 1, 2, 3, 5, 10) and **Delete chapters once read** (off).
- Both run when this device's latest history row names another comic chapter, never from a synced row. The walk matches the reader's Next, "skip read chapters" included. It is one walk for all the chapters (`SeriesRepository.entriesAhead`) and costs [at most five new pages](library.md#shelves-and-series), so it can find fewer.
- Chapters ahead are archive rows: they wait for Wi-Fi, count toward archive space and are evicted oldest-watched first. Existing rows and removed-list items are skipped.
- Delete after read removes the work's finished, unpinned chapter downloads of any kind (manual ones too; pinning keeps one), except the open chapter and those ahead. When the walk stopped before it knew them all, or the pages it read do not list the open one, only chapters before the open one go. It does not put them on the removed list.
- A chapter finished on another device is deleted here when a chapter of the work next opens.
- Book entries stay manual.

The life of a comic chapter row, from the walk of the reader's Next to its deletion.

```mermaid
flowchart TD
    O["followReading:<br/>latest history row of this device<br/>names a paged chapter"] --> RA["readAlong"]
    RA --> CFG{"DownloadAheadPref downloads.ahead is 0<br/>and DeleteReadPref downloads.deleteRead is off"}
    CFG -->|"yes"| X["nothing"]
    CFG -->|"no"| WK["ahead over 0: aheadOf<br/>SeriesRepository.entriesAhead"]
    WK --> RT["deleteRead on: readToDelete, DONE, not pinned,<br/>history finished, not open, not ahead<br/>(walk incomplete: only before the open one),<br/>then removeRow, not on RemovedDownloadsPref"]
    RT --> SK{"for each chapter ahead:<br/>row exists or key in RemovedDownloadsPref"}
    SK -->|"yes"| X
    SK -->|"no"| Q["downloads row<br/>type COMIC, kind ARCHIVE, QUEUED"]
    Q --> PC["processChapter:<br/>pages into fileBase.chapter.part,<br/>pagesDone of pageCount"]
    PC --> DN["rename to the chapter directory with pages.json,<br/>status DONE"]
```

## Decisions

- [0010: Built-in downloads, archive-as-you-go and chapter downloads](adr/0010-downloads-and-archive.md)
