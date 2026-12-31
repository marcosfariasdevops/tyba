# Backup and restore

What a backup file holds, how restore merges it, and how files of other apps are imported and written.

## Format
- A backup lists the sections it holds and carries each table under its name. Only the current format version is read; any other is rejected with "Unsupported backup version". A table the reader does not know is ignored, and a known table that does not decode rejects the whole file before anything is written. A backup made before 0.14 keeps its unread updates in such an unknown table, so they are not restored.
- Export ticks every section by default; restore offers the sections the file holds, all ticked.

| Section | Holds |
|---|---|
| Titles | subscriptions, follow states, groups (members, bans, exclusions, media links), media links, external ids, tracked works with their tags, the sources of each work and its entries placed by hand, what is kept of films (a merge keeps the stricter rating), pending progress and tracker records |
| History and progress | history, part progress, watch sessions, inbox events, downloads (rows only; one without its file is MISSING) |
| Playlists and bookmarks | playlists, folders, smart exclusions, bookmarks, book highlights and their notes, the queue |
| Extensions | repos, installed extensions (id, repo, version, approved domains, whether it uses the hidden browser; never code), domain grants |
| App settings | synced settings |
| Personalization | theme, palette, layout, language, list density, gestures, player panel, Library start section |
| Network | the proxy address, stream relay picks |
| Secrets | the proxy login, the app lock, the extension store, the Telegram API key (encrypted backups only) |

- Never backed up: the sync group, peers and identity, the feed and channel caches, item categories and feed matches, download folders, the auto-backup folder, search history, AI translation history, its cached results and its count of requests, and per-device counters.
- A subscription carries `uploadGapMillis`, `family`, `description` and `tags`. Restore keeps the local value of a field the backup lacks; the last refresh, its error and `ongoing` never travel. It also carries its notification choice, `showInInbox` ("Show in Inbox") and `showInUpcoming` ("Show in Upcoming"); a backup without one of these two counts as on, and a merge keeps the local choice.
- The user's lists a tracked work is in are a column on the work (`tracked.tags`). They travel with it in the Titles section and in sync; a list's pin, and a list with no work in it, are settings and travel with those.
- An import, an export, a backup and a restore started in Settings go on after their page is left, and tell their result or failure in a notice; a Mihon import and one of [another app's file](#importing-other-apps-files) run in their dialog's own ViewModel instead. They run on the app's background scope (`SettingsModel.outliving`), so only the end of the app's process stops one half way.
- A picked file is opened by `FileImports` (`feature-settings`) through `ForeignImports.open`, with its dialogs in `FileImportDialogs` and `ForeignImportScreen`, for Settings and for [the introduction](ui.md#the-introduction).

## In code
- `BackupTable` owns one table's name in the file, section, wire shape, export and restore. `BackupTables.all` lists them in restore order, parents first, and `backupSectionOf` routes every settings key to a section. A `RowsTable` can have any number of rows and passes them on a chunk at a time, an `ItemsTable` (the playlists) the items of each row too, and a `LateItemsTable` (the secrets) the stored values of the extensions, which are written once the extensions are installed again; a `WholeTable` is held whole.
- Adding a table is one entry plus its `Tables.kt` row; the tests require its round trip in merge and replace.
- Code: `BackupRepository.nonWeb.kt` in `sharedLogic/src/commonMain/kotlin/backup/` and `sharedLogic/src/nonWebMain/kotlin/backup/`, built by Koin in `repositoryModule` from its DAOs, `PrefStore`, `SourceCalls`, `ExtensionRepository` and the playlist and subscription repositories (the table registry reaches every domain's rows through `BackupStores`: the database, `PrefStore` and `ExtensionRepository`), writes and reads a backup (`export`, `previewRestore`, `restore`), runs the auto-backup (`autoBackupIfDue`), opens a picked file (`openFile`, `importFile`, which take only the subscriptions of [another app's file](#importing-other-apps-files)), imports subscription files (`importOpml`, `importTakeout`, `importNewPipe`, `importFreeTube`) [exports them for other apps](#exporting-for-other-apps) (`exportOpml`, `exportYouTubeCsv`, `exportNewPipeJson`), writes the [MyAnimeList lists](#exporting-for-myanimelist-and-anilist) (`exportMal`), and maps and merges a Mihon library (`previewMihon`, `matchMihonSources`, `importMihon`) and [writes one](#exporting-to-mihon) (`exportMihon`). The wire shapes sit in `backup/` too: `Backup.kt`, the file they go in and out of in `BackupFile.nonWeb.kt`, the tables in `BackupTables.nonWeb.kt`, the parsers in `Imports.kt`, `Opml.kt` and `MihonBackup.kt`, the exports in `Opml.kt`, `SubscriptionsExport.kt`, `MihonExport.kt` and `MalExport.kt`, and the import pipeline from `ForeignImports.kt` down.

## Memory
A library can be larger than the heap, so no step holds all of it.
- **Export:** each table goes from the database into the gzip stream before the next one is read, and the rows of a `RowsTable` 100 at a time (`BACKUP_CHUNK_ROWS`). The items of a playlist go the same way. All of it is one read transaction, so the tables agree with each other.
- **Restore preview:** `openBackup` reads the file to its last byte, decodes every known table and lets it go. A truncated or damaged file (the gzip checksum is at the end) or a bad row in the last table is refused here, before anything is written.
- **Restore:** the file is decoded a second time, inside the one write transaction, and each chunk of rows is merged and written before the next is decoded. Local rows are looked up by the keys of the chunk. If a write fails, the disk is full or the restore is cancelled, the transaction rolls back and nothing changes. (Room runs a transaction to its end whatever becomes of its caller, so the restore and the export ask at each chunk.) The playlists are read twice, first what each one is and then its items, since the items come before some of the fields that say which local playlist they belong to. A file whose tables are in another order is read once more for each table that comes too early.
- **What stays in memory:** the compressed file (and, for an encrypted one, its sealed and its opened bytes), one chunk, the keys and ids that later rows refer to, and the tables that are held whole: repos and grants, extensions, and the three of settings. An encrypted file is opened whole, since its bytes are not to be trusted before the tag at its end is checked.
- **Limits against a crafted file:** 512 MB of JSON in all (`MAX_BACKUP_BYTES`), in an export and in a restore on any device; and half of the heap (`backupHeldCap`) for what one piece is estimated to take once decoded, a row or a `WholeTable`: four bytes for each byte of its JSON and 128 for each value. An export applies both limits, so a device never writes a file that it would refuse itself; one with less memory may refuse it. A table this version does not know is passed over without being decoded.

## Restore
- A section the user unticks, or the file does not hold, is never touched, except that a replace that removes a subscription also drops its pending inbox events, as unfollowing does.
- Mode is merge (default) or replace. Replace swaps a section's local rows for the backup's. Merge joins them:
  - rows with an update time keep the newer one (history, part progress, tracked works, tracker records, own volumes, the sources of works, placed entries);
  - subscriptions, external ids, pending progress, watch sessions, bookmarks, book highlights (matched by highlight ID) and downloads take the union, with the local row kept on a match;
  - groups, playlists, folders, media links and repos match by name, category or built-in and get the union of their children;
  - the queue gets the backup's missing items at its end and the local current item stays current;
  - inbox events take the union; a local `UNDONE` row stays, otherwise a non-null acknowledgement beats a pending row and the earlier `ackAtMillis` (with its origin) wins; pending events of a generation older than the restored follow's are dropped, while acknowledged events stay as history until retention;
  - settings, personalization, network and secrets: the backup's values win for the keys it holds.
- A restored follow state keeps the higher generation, but its baseline becomes pending (`baselineComplete = false`, `baselineAtMillis = null`) so the next refresh re-baselines instead of treating the restored catalogue as new discoveries; the local baseline stays only when the local row already has a completed baseline at the same generation and this device still holds at least one feed row for that follow.
- A replace of Titles from a backup made before works had sources (ADR 0030) empties `work_sources` and `entry_places`: a join left over would hide a restored title in another work. One from before *To link* empties `pending_works`, whose marks and records it replaces. Any other table that the file lacks keeps its rows. After either mode, a source whose home is one no more is pointed at the work's home, as after a [sync](sync.md#rows-and-conflicts).
- Restoring the same file twice with merge changes nothing the second time.
- Extensions are installed again, never copied. After the restore, each extension in the backup that is not installed is fetched from its repo if the user trusted that repo in the restore preview. The signature is checked as for any install, and the domains and the hidden browser the backup says were approved count as approved (a backup that does not say counts the hidden browser as approved). One that needs more, or fails, is reported. A restore never removes repos or extensions.
- A restore on one synced device replaces the restored data on every device of the group.

How a picked file reaches `BackupRepository.restore`: which step asks the user, and which input is trusted.

```mermaid
flowchart TD
    A["BackupRepository.openFile(name, bytes)"] --> B{"readWorksBackup(name, bytes): of Mihon, Aniyomi or Kotatsu?"}
    B -->|"yes"| M["ImportOutcome.Mihon: see Importing a Mihon backup"]
    B -->|"no"| C{"isEncryptedBackup(bytes)?"}
    C -->|"yes"| L["ImportOutcome.Locked: ask for the password"]
    C -->|"no"| D{"gzip header?"}
    D -->|"no"| S["importFile: subscriptions of another app's file"]
    D -->|"yes"| P["previewRestore(bytes, password)"]
    L --> P
    P --> E["openBackup reads the whole file, keeps no table: version check, bad known table rejects the file, unknown table ignored"]
    E --> F{"file encrypted?"}
    F -->|"no"| G["SECRETS dropped from sections and tables"]
    F -->|"yes"| H["Secrets kept"]
    G --> R["RestorePreview: user ticks sections, trusts repos, picks RestoreMode"]
    H --> R
    R --> T["BackupRepository.restore: decodes again in one transaction, tables in order, MergeRule per chunk of rows, then installs from trusted repos"]
```

## Encryption and Secrets
- A backup may have a password (at least 8 characters, typed twice, never stored). The file is then `TYBA-ENC` with a header and AES-256-GCM over the gzip payload; the header is the associated data. The key comes from Argon2id (3 passes, 64 MiB, 4 lanes), and the cost is stored in the file. Restore refuses a header asking for more than 10 passes, 256 MiB or 16 lanes.
- Android and the desktop derive the key with Bouncy Castle. Apple has no Argon2id and libsodium takes one lane only, so iOS uses `Argon2id.kt` in `sharedLogic/src/commonMain/kotlin/crypto/`, which tests hold to the reference implementation and to Bouncy Castle.
- The Secrets section is unticked by default and enabled only with a password. A file that is not encrypted never restores Secrets.
- Restoring Secrets never turns the lock off or drops a login. The proxy login is written only when this device's proxy is the address it was made for, and the Telegram key only when no Telegram account is connected here. The app lock comes back as fits the device: Android and iOS, where the system checks the owner, neither export nor restore a PIN, its kind or its recovery code, and a desktop that would have no PIN stays unlocked and takes only the timeout. A restored PIN starts with no failed tries.
- Auto-backups never carry Secrets and are never encrypted.
- Secrets sealed at rest on this device ([Secrets at rest](network.md#secrets-at-rest)) are opened before export, so the file holds them under its own password only, and a restore seals them again with this device's store (plain where it has none). A key this device holds sealed but has no store to seal again is left as it was and named in `RestoreResult.skippedSecrets`; the rest restores.
- A forgotten password loses the file.

How `BackupRepository.export` builds a file, from the ticked sections to the optional encryption.

```mermaid
flowchart TD
    A["BackupRepository.export(sections, password)"] --> B{"BackupSection.SECRETS ticked?"}
    B -->|"yes, no password"| X["refused: secrets go only in an encrypted backup"]
    B -->|"no, or password set"| C["one read transaction: each BackupTable in BackupTables.all order, parents first"]
    C --> D["TableWriter: a chunk of rows as JSON"]
    D --> E["gzip"]
    E -->|"next chunk, next table"| C
    E -->|"done"| F{"password?"}
    F -->|"no"| G["plain gzip file"]
    F -->|"yes"| H["Argon2id key (3 passes, 64 MiB, 4 lanes), AES-256-GCM, header TYBA-ENC as associated data"]
    I["auto-backup"] --> J["AutoBackupSectionsPref minus SECRETS, never encrypted"]
    J --> A
```

## Importing other apps' files
`ForeignImports` is the one way in for a file of another app: `open(name, bytes)` says what it is and holds, and writes nothing; `apply(preview, kinds)` merges the kinds the user ticked. A backup of Mihon, [Aniyomi](#importing-an-aniyomi-backup) or [Kotatsu](#importing-a-kotatsu-backup) comes back from `open` for the [mapping step](#importing-a-mihon-backup), a Tyba backup for `BackupRepository.openFile`.

The screen is `ForeignImportScreen` over `ForeignImportViewModel` (`feature-settings`), one dialog with three states. Settings > Backup > *Import from another app* opens it, and so does any other row that picks a file, since the file says what it is:
- the preview has a checkbox a kind, all ticked, and the sites that need an extension;
- the import can be cancelled, and goes on when the dialog is closed, until its page is left;
- the report has what came of each kind and why each entry stayed out. It counts the works that wait for a source, says how many of them an extension has, and leads to [To link](library.md#works-that-wait-for-a-source). While entries wait for an extension or one failed on them, it offers *Find extensions* and *Try again*, and the page keeps a card that opens it again. The app does not store the file: once the page is gone, picking it again brings in the rest.

| Format | Told by its content | Read |
|---|---|---|
| OPML | an `<opml` element | feeds, folders as groups |
| YouTube Takeout | a zip with a YouTube folder, or one of its files: channel addresses or a video id and a date in the columns, since Google translates the names and headers; JSON whose `header` is YouTube | subscriptions, playlists, history |
| NewPipe | `newpipe.db` in the zip, or JSON with `app_version` or `service_id` | subscriptions, groups, playlists, bookmarked playlists, history, progress |
| LibreTube | a JSON object with one of its backup's lists, such as `watchHistory` or `localPlaylists` | subscriptions, groups, playlists, bookmarked playlists, history, progress |
| AntennaPod | an SQLite database with the tables `Feeds`, `FeedItems` and `FeedMedia` | subscriptions, favourites, history, progress, the queue |
| FreeTube | JSON lines, or an array, with `_id`, `channelId`, `videoId`, `playlistName` or a profile's `subscriptions` | subscriptions, profiles as groups, playlists, history, progress |
| MyAnimeList | a `<myanimelist>` element, in the gzip file as it is downloaded or unpacked | series, comics |

- **Takeout:** both playlist layouts are read (a file for each playlist beside a table of all, or one with its own header). A playlist takes its title from the table, else from its file's name, and a video its title from the history, since a playlist file has only ids. Watch later and Liked are told by their id or their English name. The words Google puts around each title ("Watched X") go; ads and posts are left out. A history exported as HTML is not read, and an export with nothing else says so.
- **NewPipe:** the database is read up to version 9 and 250,000 rows; a newer version is refused with its number. PipePipe, a fork that counts from 900, has the same tables; a table or column that a fork adds is passed over. A needed column that is missing leaves out its table and counts its rows as unreadable. A channel of another service goes to the extension that knows its address. `newpipe.settings` is ignored.
- **FreeTube:** a data file is a log, so the last line of each `_id` counts and a deleted record is gone. Favorites goes to Liked and Watch Later to the built-in one.
- **LibreTube:** its history has no times, only an order (the last one opened at the end), so it goes to the top of the history here and never moves a row that was here. A position of a video that is not in it goes under the oldest entry of the history. A channel in a group counts as followed. Its subscriptions-only exports are files of NewPipe or FreeTube and are read as such.
- **AntennaPod:** read by its schema version, 1000000 to 3999999 (the version of the app that brought the schema); any other is refused with its number. An episode gets the id its feed gives it (`rssItemId`: by GUID, else by the address of its file), so its progress is there when the feed loads and nothing waits in `pending_progress`. One marked as played without a time counts from the day it came out. Favourites go to Liked. A folder of the device is left out, and a feed the user does not subscribe to there brings only its episodes.
- **MyAnimeList:** one file for anime and one for manga, with the id, title, status, entries done and in all, score, dates, times repeated and comments, which become the notes. A status is read by its name or its number (1 to 4, 6), and one it does not know is Planned. A score of 10 points is ten times that here, and one above 10 is left out; an entry marked as rewatched or reread, with a number or `YES`, is *Again*; and a day it does not know whole (`0000-00-00`) is none. A list that is cut short is refused. Its tags are left out, since a tag here is a list. The file does not tell a novel from a manga, so both are comics. An entry without its id is counted as unreadable. The lists that other tools write from AniList in this format are read the same. The data that AniList itself lets a person download is not read: it has only AniList's ids, and its fields are not documented.
- **Detection:** the content decides, and a file no format knows goes by its name's ending. One with neither is `Unknown`; one that does not read is `Rejected` with the reason.
- **Preview:** the entries of each kind (subscriptions, playlist items and bookmarked playlists, history, progress, the queue, series, comics), and the sites no installed extension serves (`needs`). A repeated subscription counts once, and an item opened several times once, by its last time.
- **Links:** a feed and a YouTube channel id name their source themselves. Any other link goes to the installed extensions whose domains (or addresses the user granted) hold its host, the exact host first and then the oldest installed, until the `resolveUrl` of one claims it. No other extension sees the link.
- **Merge only**, so the same file twice changes nothing:
  - subscriptions and groups join as for any import, by source id and by name;
  - a playlist joins the user's own of the same name, ignoring case (never a synced or a smart one), or the built-in it stands for, and gets the items it lacks at its end. A new one is made only when some item could be placed. An item in the opposite of Liked and Disliked stays there;
  - a bookmarked playlist of someone else becomes one that follows its source, and the next round of the playlist sync (every 30 minutes, and at launch) loads its items;
  - history keeps one row an item. A later time in the file moves the row's time; a place from a later time wins, and one that is earlier or undated only fills a row without a place, and one at the start of the item never replaces a place. An item watched in parts keeps its row. Imported rows name no device.
  - the queue gets the items it lacks at its end, and what plays now stays;
  - a series or comic of a list of works (`ForeignWork`) joins the tracked work with one of its catalogue ids, which takes a score and dates only where it has none. Any other goes to [To link](library.md#works-that-wait-for-a-source); no extension is asked while the file is imported.
- Playlists, the queue, works, history and progress are one transaction; the subscriptions follow it, since they start a refresh.
- **Report** (`ForeignReport`): imported, merged, skipped and to link for each kind, which add up to the preview, and each skipped entry with its reason: `NO_SOURCE`, `NOT_RECOGNISED`, `FAILED` or `KEPT_HERE`. Applying the same preview again after installing an extension brings in what waited for it.
- **Limits:** a text, or a zip entry read as one, has at most what a Mihon backup may unpack to; a SQLite database at most 256 MB, on the disk (`ImportFile`). A gzip of any format is unpacked first, up to the same limit as a text, and a damaged one is refused.
- **A new format** is an `ImportFormat` in `ImportFormats.nonWeb.kt` (`recognises` and `read`, which gives a `ForeignLibrary`) and its line in `importFormats`; it touches no table and calls no extension.

How a file of another app gets into the library.

```mermaid
flowchart TD
    A["ForeignImports.open(name, bytes)"] --> B{"a Tyba backup, or one of Mihon, Aniyomi or Kotatsu?"}
    B -->|"yes"| X["OwnBackup or Mihon: its own dialog"]
    B -->|"no"| C{"an ImportFormat recognises the content, else the name's ending?"}
    C -->|"no"| U["Unknown"]
    C -->|"yes"| D["read, through ImportFile's limits: ForeignLibrary"]
    D --> P["ForeignPreview: counts, needs"]
    P --> K["user ticks kinds"]
    K --> M["apply: LinkMapper asks the extensions that serve each host"]
    M --> T["one transaction: playlists, queue, works, progress, history"]
    T --> S["subscriptions.importAll: channels and groups"]
    S --> R["ForeignReport"]
    R -->|"Try again, after installing what needs names"| M
```

### Importing the lists of a tracking service
`TrackerLists.read(service)` reads the anime and manga lists of the signed-in account ([ADR 0005](adr/0005-opt-in-integrations.md)) into a `ForeignPreview`, and from there the import is that of a file: the same kinds, `apply` and report. It runs only when the user asks, once each time, and writes nothing on the service.

`TrackerImportScreen` over `TrackerImportViewModel` (`feature-settings`) is the dialog before that preview. Settings > Backup > *Import from a tracking service* and the introduction open it on the choice: each service, from its account, or from a file where a format is known (`hasListFile`). The row under a signed-in service in Settings > Trackers goes straight to its account. Without a sign-in it says what one takes and starts, leads to the [Client ID](extensions.md#opt-in-integrations) or the browser, and goes on once the account is there. A service that could not be asked, or that ended the sign-in, is told with a way to try again.

- **What comes:** id, title, status, score, entries done and in all, times repeated, dates and notes, as from a MyAnimeList file; a day known in part is none. Adult and private entries come too, since the lists are the user's own.
- **AniList:** `MediaListCollection` in parts of 500, by the user's id. An entry on more than one list counts once, and one hidden from the lists of its status is found on the user's own. It brings the MyAnimeList id that AniList has for it, so a work saved with either is found. A saved work found by its MyAnimeList id is not linked to AniList by this: the link would be pushed, and the state here would replace the entry there.
- **MyAnimeList:** `/users/@me/animelist` and `mangalist`, 1,000 at a time, counted here: the address of the next page in a reply is not followed, since the request carries the token.
- **Token:** a refused one is renewed once, unless the push renewed it meanwhile; a service that gives no new one signs the user out, as for the push.
- The works of a MyAnimeList account have the ids that its file gives them, so an account after a file, or the other way round, adds nothing twice.

## Importing a Mihon backup
- The app reads a Mihon `.tachibk` file (gzip protobuf), told by its name or its content, with its own reader; unknown fields are skipped and a file over 64 MiB unpacked (less where memory is small: an eighth of the heap) is refused.
- A mapping step comes before anything is written:
  - each Mihon category goes to one of the user's lists (a tag), a tracking status or nowhere. A work's status is its first mapped category, else its tracker record's status, else In progress when it has read chapters, else Planned;
  - sources map by address. With the user's consent at each import ("Fetch source lists"), each Mihon repo's index maps source ids to base URLs. The index is data only. A source's host goes to the installed extension whose manifest domains hold it, then by name, then the user picks or skips. Works of a skipped source wait in [To link](library.md#works-that-wait-for-a-source);
  - a work's series id comes from the extension's `resolveUrl` on the work's link; a work the extension does not claim waits in *To link* too. The dialog after the import lists both. Neither waits when a saved work has its catalogue id: that one takes in what it lacks;
  - "Follow new chapters" (on by default) subscribes every imported work without loading it, but not one that waits in *To link*, also once it is linked;
  - the backup's extension repos are offered unticked and added through the normal repo check, only if they are Tyba repos.
- Import merges: a work already tracked keeps its row, gains the mapped tags, and takes a score and dates only where it has none.
- No chapter list loads at import. Read chapters, and unread ones with a page, go to `pending_progress` keyed by work and chapter link, and are matched to history whenever the work's chapters load (by link, or by section and number when exactly one entry has them; a mark with no season is of the first). Library shows Mihon's read count from the start, and applying pending rows never moves a work's status.
- Tracker links become `external_ids` rows (`mal`, `anilist`, `mangaupdates`) and the record is kept in `tracker_records`. Nothing is sent to a tracker. Mihon's reading history dates are not imported.
- An extension without `resolveUrl` cannot take imported works, so they wait in *To link* as well. Importing the file again with their source mapped takes them off that list.

How a Mihon file becomes tracked works. Nothing is written until the last step.

```mermaid
flowchart TD
    A["previewMihon(bytes): decodeMihonBackup, capped at MIHON_MAX_BYTES"] --> B["MihonPreview: categories, sources, works, repos"]
    B --> C["user maps each category: defaultCategoryTargets, a tag, a status or nowhere"]
    B --> D{"consent: Fetch source lists?"}
    D -->|"yes"| E["fetchMihonSourceHosts: index maps source id to base URL"]
    D -->|"no"| F["matchMihonSources"]
    E --> F
    F --> G["matchByHost, then matchByName, else the user picks or skips"]
    C --> H["importMihon(preview, mapping)"]
    G --> H
    H --> I{"extension resolveUrl claims the work link?"}
    I -->|"no"| N["pending_works: Library › To link"]
    I -->|"yes"| J["one transaction: merge into tracked works"]
    J --> K["pending_progress, external_ids, tracker_records"]
    K --> O["after it: subscriptions.importAll, if Follow new chapters"]
```

## Importing an Aniyomi backup
Aniyomi's `.tachibk` is a Mihon one with anime in fields of its own, so it is read by the same reader and goes through the same mapping. Manga import as from Mihon.
- The anime are in fields 501 to 503; Anikku, and Aniyomi before it took Mihon's layout, have them in 3, 4 and 103. An anime, an episode and a tracker number their fields as a manga, a chapter and its tracker do ([Aniyomi](https://github.com/aniyomiorg/aniyomi), Apache-2.0).
- An anime becomes a tracked video series. Its seen episodes, and the place in one part seen (milliseconds), wait in `pending_progress` for its episode list. Statuses of MyAnimeList and AniList have codes of their own for anime.
- Aniyomi numbers the categories of anime and manga apart. Two of one name are one in the mapping; the others keep their own.
- A season that Aniyomi keeps as an entry of its own imports only when it is in the library itself.

## Importing a Kotatsu backup
A Kotatsu backup is a zip of JSON arrays named `favourites`, `categories`, `history` and so on, without a file ending. Its favourites go through the mapping step of a Mihon backup.
- A favourite in several categories is one work. The categories map to tags, statuses or nowhere; a source is matched by the web address of its works, so nothing is fetched.
- **Progress is an estimate.** The backup names a chapter only by an id that Kotatsu makes, and has no list of chapters. History has how much of the work was read (`percent`) and how many chapters it had (`chapters`), and the current chapter is number `ceil(percent * chapters)` in the list ([documented](https://github.com/TripShuti/kotatsu-syncserver) for the sync server). The import marks the chapters numbered before it as read and keeps the current one in progress at its page, never read, even at its end; in a work whose numbers skip or have extras (10.5) the marks can be some chapters off. A row without both numbers gives no progress.
- Bookmarks are left out, since nothing says which chapter they are in, and so is the history of works that are not favourites. Rows that Kotatsu marks as deleted (`deleted_at`) are passed over. The mapping step says that the read marks are estimated and the bookmarks left out.
- The field names are those that [mk-bkconv](https://github.com/galpt/mk-bkconv) and [kotatsu2mihon](https://github.com/RodrigoT/kotatsu2mihon) (both MIT) document.
- In code: each reader gives a `WorksBackup` (`WorksBackup.kt`, `Kotatsu.nonWeb.kt`), which `MihonPreview` shows and `BackupRepository.importMihon` writes.

## Exporting for other apps
Settings > Import and export writes the subscriptions, all of them or those of one of the user's groups, as:
- **OPML:** the feeds and the YouTube channels, with the groups as folders. A feed keeps the address it is followed by, with the login when it carries one, since another app could not read it otherwise.
- **YouTube CSV:** the `subscriptions.csv` of YouTube Takeout (`Channel Id,Channel Url,Channel Title`).
- **NewPipe JSON:** NewPipe's own subscription export, all of service 0 (YouTube). Its version fields are empty, since NewPipe did not write it.

The last two hold only what has a YouTube channel id: a followed YouTube channel, or the RSS feed of one, each once. The notice says how many channels are in the file and how many subscriptions were left out.

These files and the one [for Mihon](#exporting-to-mihon) are copies of the library, so the [content gate](library.md#content-ratings-and-languages) leaves nothing out of them: what SFW mode or the age limit hides is in them too. A channel title in the CSV is written as it is, also when it starts with `=`, `+`, `-` or `@`, which a spreadsheet may take for a formula; the apps that read the file need the title unchanged.

## Exporting to Mihon
*Export comics to Mihon*, on the same page, writes the saved comics as a `.tachibk` that Mihon restores. The messages are the ones the [import](#importing-a-mihon-backup) reads.
- **Sources:** Mihon makes the id of a source from what only its own extension knows, so the export knows only the sources that a Mihon or Aniyomi import has mapped to an extension here. An import keeps them in the synced setting `import.mihonSources` (`MihonSourceLink`), with how the source writes its addresses. Of several sources mapped to one extension, the one that serves the address wins, then the one with the most works. A comic with [several sources](adr/0030-a-work-holds-several-sources.md) goes by the first that Mihon has.
- **Left out:** a comic whose extension maps to no Mihon source, or whose address is not known, is listed with the reason after the export. The content gate goes for that list and its count: a comic it hides is in neither, and one it blurs has its title masked. How many comics were exported is what the file holds. Books and video are never in it.
- **Address:** what stood around the work's id in the addresses of the import, with this work's id; else its page without the site's address. No address in the file (page, cover, chapter, tracker) keeps a login (`https://name:password@host`).
- **Categories:** one for the work's status, named as its list is here, and one for each of its lists.
- **Chapters:** those read or begun, with their page. Mihon matches them by link when it loads the chapter list, and hands the read mark of a link it does not know to its new chapter of the same number. So what was read on another source of the work counts too.
- **Trackers:** the confirmed links to MyAnimeList, AniList and MangaUpdates, and the records an import brought. Status, score and dates are those of the work here; the record fills in the rest.

## Exporting for MyAnimeList and AniList
Settings > Feed & library > Tracking writes the saved works as MyAnimeList's XML list, one file for anime and one for manga, which MyAnimeList's own import reads and AniList and Kitsu take too. It needs no account, and the push to a signed-in tracker ([ADR 0005](adr/0005-opt-in-integrations.md)) is as it was.
- **Which works:** anime are the saved videos and lives, manga the saved comics. Books, music, podcasts and audiobooks are in neither.
- **Ids:** an entry is matched by its MyAnimeList id, so a work goes in only with a link the user confirmed. MyAnimeList ids are the only ones the format has and AniList is not documented to read another, so a work linked to AniList alone is left out. Of several works with one id, the last one changed is written.
- **Fields:** status, episodes watched or chapters read, score in 10 points (a rated work is never written as 0, which means not rated), start and finish dates, and times rewatched or reread, built as the push builds an entry: the record that an import from Mihon kept of the same MyAnimeList entry fills a missing score or date, and progress never drops below it. An anime watched again is Watching with `my_rewatching` set; a comic read again is Reading. Volumes read, notes and lists are not written.
- **On import:** what Tyba does not know has no element (a score, a date, a count of zero), so the file holds no placeholder. An entry has `update_on_import` set, which changes an entry that the account already has, unless the work was only saved: planned, or in progress with no score or date, and nothing watched or read.
- **Left out:** a work that is not in the file is listed with the reason after the export. The content gate goes for that list and its count, as for [Mihon](#exporting-to-mihon): a work it hides is in neither, and one it blurs has its title masked. The file holds every linked work. A film, which cannot be linked, is not listed.

## Where each kind of data goes
Synced to paired devices, in a backup, both or neither, by the code that decides it: `backupSectionOf` for a settings key, the `Tables.kt` registry (`BackupRole`, `SyncRole`) for a table.

```mermaid
flowchart TD
    K["a settings key"] --> Q1{"in PROXY_LOGIN_KEYS or LOCK_KEYS, TelegramKeyPref or isExtensionSecretKey?"}
    Q1 -->|"yes"| S["Secrets: encrypted backups only, never synced"]
    Q1 -->|"no"| Q2{"no device. prefix, PrefScope.SYNCED?"}
    Q2 -->|"yes"| T["App settings: synced and backed up"]
    Q2 -->|"no"| Q3{"in PERSONALIZATION_KEYS or ending in .density?"}
    Q3 -->|"yes"| U["Personalization: backed up, never synced"]
    Q3 -->|"no"| Q4{"device.net.proxy or device.relay.*?"}
    Q4 -->|"yes"| V["Network: backed up, never synced"]
    Q4 -->|"no"| W["device-only: neither synced nor backed up"]
```

| Data | Synced | In a backup |
|---|---|---|
| What is kept of saved films (`library.film:*`) | yes, `SyncType.SETTINGS` | Titles |
| Synced settings (no `device.` prefix), saved views included (`view.*`, with each group's current name) | yes, `SyncType.SETTINGS` | App settings |
| Personalization (`device.theme.*`, `device.ui.*`, `device.language`...) | no | Personalization |
| Proxy address `device.net.proxy`, relay picks `device.relay.*` | no | Network |
| Proxy login `device.net.proxy.user` and `.password`, the lock settings and secret (`device.lock.enabled`, `.timeout`, and on the desktop `.secret`, `.kind`, `.recovery`; the failure count and wait stay device-only), extension secrets (`device.ext.<id>.secret.*`), the Telegram API key `device.telegram.key` (its session, `device.telegram.session`, is in no backup) | no | Secrets, encrypted file only |
| Tunnel configs, accounts and keys (`device.net.tunnel.*`), tracker accounts (`device.trackers.*`) | no | no |
| Sync identity key and certificate (`device.sync.identity`), its id (`device.sync.id`), sync switches, `device.autobackup.*` | no | no |
| Sync group and peers (`sync_devices`, `sync_peers`, `sync_state`, `sync_log`) | the group list only; the rest is local | no |
| Subscriptions, follow states, groups, media links, external ids | `SyncType.SUBSCRIPTIONS` | Titles |
| Tracked works, `work_sources`, `entry_places`, tracker records, `pending_progress`, `pending_works`, custom volumes, series grouping | `SyncType.HISTORY` | Titles |
| History, part progress, watch sessions, inbox events | `SyncType.HISTORY` | History and progress |
| Downloads rows | no | History and progress (rows only) |
| Playlists, bookmarks, highlights | `SyncType.PLAYLISTS` | Playlists and bookmarks |
| Queue | `SyncType.QUEUE` | Playlists and bookmarks |
| Repos, extensions, grants | `SyncType.EXTENSIONS` | Extensions (never code) |
| `extension_store` | no | Secrets, encrypted file only |
| What extensions used on this device (`extension_usage`, `device.extensionUsage.since`) | no | no |
| What the sources have for the works in *To link* (`pending_finds`) | no | no |
| Feed and channel caches, `item_categories` | `SyncType.FEED` | no |

## Decisions
- [Other apps' files](adr/0033-other-apps-files.md) explains what is read and written, from which sources a format is implemented, and what is out of scope.
- [Backup](adr/0008-backup.md) explains the file design, merge default and encryption.
- [Secrets at rest](adr/0023-secrets-sealed-at-rest.md) explains why secret settings are sealed with a key from the platform's store.
