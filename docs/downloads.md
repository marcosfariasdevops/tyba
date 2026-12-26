# Downloads and archive

How Tyba downloads streams and comic chapters, and how it archives what the user watched.

## Downloader

- The built-in downloader fetches the streams an extension resolved. Separate audio and video streams are muxed with ffmpeg on desktop, with the FFmpeg libraries of its player on iOS (`iosApp/Tyba/Remux.c`; both write Matroska, which takes any codec) and with the Media3 MP4 muxer on Android.
- A stream that is only an HLS or DASH manifest downloads on desktop and iOS; on Android such an item is "Download unavailable".
- An optional desktop setting may use a yt-dlp the user installed. Tyba never bundles it.
- Files live in app storage, movable to an SD card or the desktop Videos folder. There is no re-encoding.
- Each archived item costs a second fetch of the stream.
- A plain retry or resume keeps the row's format, full or audio only, and its partial files, and so does the Download of a work group or of an entry's row. Only the player's menu offers the other format, for a failed or missing row: picking it drops the partial files, wherever they are, and a queued, running or finished row keeps its format.
- A file a stopped row still points at (an SD card put back) goes only once its replacement is there, also when the downloads move to another folder.
- A file of a torrent goes through the same queue ([torrents](torrents.md#downloading-to-keep)): `DownloadManager` hands it to `TorrentDownloads` instead of resolving streams.
- Downloads are not synced (rows are backed up, files are not).
- A relayed source downloads through the relay peer: `SourceRelay.proxyFor(source)` hands the fetch its HTTP client, and what fetches a manifest for ffmpeg (the desktop's `DownloadBridge`, `BridgedManifests` on iOS) takes the same route from `RelayContext`.
- On the desktop, ffprobe and ffmpeg fetch a manifest download only through a `DownloadBridge`, a loopback proxy that lives as long as the download ([Network](network.md#one-network-for-the-app)): it opens each address over `AppNetwork.okHttp(relay)` with the item's headers, resolved per address when they are `ExtensionRequestHeaders`, and ffmpeg has no headers in its arguments and no other way out. ffmpeg skips a segment it cannot get and still ends well, so the bridge tries a 5xx answer or a failed connection up to three times, and a playlist, key or segment that then did not arrive whole while ffmpeg was saving fails the attempt, which the queue retries as any other. Two things are no loss: a variant whose playlist ffprobe did not get either, and up to two missing segments at the end of a DASH track that counts them from a duration, since ffmpeg asks for more than there are. Cancellation, failure or completion closes the bridge and cancels its calls. `Arrivals` keeps these rules for both platforms.
- iOS runs no other program, so `BridgedManifests` hands the libraries (`ManifestCopier`, `Remux.c`) a loopback proxy that lives as long as the download, whose requests the player's `TlsBridge` makes with the app's own client, always over TLS. It adds the item's headers per address and holds to the same retries and losses. What no answer came for (iOS took the socket of the proxy, or the address cannot be read) fails the copy in `Remux.c`. A download or a join that does not finish leaves no file.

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
