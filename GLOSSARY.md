# Tyba

A media app that plays and organizes content from extension sources.

## Language

**Tracked work**:
A series, comic or film in the user's tracking lists, with its status, score, progress, rewatch count and start and finish dates. Separate from following it.
_Avoid_: shelf item, list entry

**Work**:
A series, comic or book in the library with every source that has it (ADR 0030). One medium: a series and its comic are two works.
_Avoid_: title, merged series, media link (which joins what is not one work)

**Waiting work**:
A work an import brought that no source here has. It stands in Library › To link and is no tracked work until it is linked to a series (docs/library.md).
_Avoid_: pending work (outside the table's name), unmatched entry

**Home source**:
The source whose key names a work: what is saved of the work is kept under it. Removing it hands that to the next source. Not the preferred source, which plays the entries.
_Avoid_: main source, primary source

**Film**:
A video of no series, marked as a whole work by its source or saved to the library by the user; its only entry is itself, and its page plays it.
_Avoid_: movie, standalone video

**Tracking tag**:
A name the user puts on tracked works, such as "Best adaptations"; a work can have many, and each opens as a view in Library. Exists while a work has it (docs/backup.md).

**Tracking status**:
Which list a tracked work is in: In progress, Planned, Completed, On hold, Dropped or Again; named Watching, Reading or Listening by the work's type.
_Avoid_: state, category

**Color correction**:
The accessibility setting that shifts the colors a color-vision deficiency confuses into colors it can tell apart.
_Avoid_: color-blind theme, color filter, daltonism mode

**Correction scope**:
What color correction applies to: the app's own colors only, or the whole app including images and video.
_Avoid_: reach, coverage

**Color plate**:
A dot pattern with a number, shown for each color correction type so users pick the one where they can read the number.
_Avoid_: Ishihara plate, test card

**Watch tier**:
How much the user watches a subscription's channel: Frequent, Occasional or Rare. It sets refresh order only; the Upload cadence decides when a channel is checked.
_Avoid_: priority, channel rank

**Stats report**:
The ready-to-draw result of a Watch stats period: bar buckets (days or months), the average, the top-5-plus-Other breakdown and percentages that sum to 100.
_Avoid_: stats model

**Media link**:
Two or more channels or series, on any sources and of any types, followed or not, that the user joined into one row and one page: a creator's channels, a series and its comic adaptation, one work on two sources. Each member stays what it was; a member can be in several media links.
_Avoid_: linked creator, merged subscription, franchise, bundle, collection

**Media graph**:
The optional service of ADR 0006: an open catalogue of works, entries, people, organisations and creators with their relations and coverage, plus a tracker account. It suggests media links. It never receives source or extension ids.
_Avoid_: the server, the cloud, the database

**External id**:
A reference to one thing in another catalogue or platform (`scheme:id`, such as `youtube:UC…` or `mal:123`), used to tell that two records are the same thing. Never a source of data.
_Avoid_: canonical source, foreign key, tracker id

**Coverage**:
Which entries of one work an entry of another covers, as ranges: an episode covers chapters 1 to 3, or part of chapter 5.
_Avoid_: mapping, episode guide

**Copy**:
One of a Media link's uploads of the same thing on different sources: a video with a similar title, duration within 2 s and published within 3 days, or an entry with the same number in two series of the same type. The Feed shows one copy, from the Preferred source. An adaptation is not a copy.
_Avoid_: duplicate, mirror

**Preferred source**:
The source a Media link's copies play from: the media link's own pick, else the first in the Source order.
_Avoid_: main source, default source

**Suggested link**:
Two subscriptions offered for the user to join into a Media link or dismiss: channels on different sources with similar names and 3 or more matching videos, or series with similar titles. Never linked by itself.
_Avoid_: auto-link, match

**Upload cadence**:
A channel's typical gap between uploads; the only thing that decides when a smart refresh checks the channel again, skipping it until a new upload is likely.
_Avoid_: posting frequency, schedule

**Weekly slot**:
The weekday and time a channel usually posts, learned when 4 of its last 6 uploads fall on one weekday within 2 h of each other. A channel with a slot is checked 30 min after it and then hourly for 6 h, until the upload lands, plus one safety check mid-week; without a slot the Upload cadence applies.
_Avoid_: schedule, posting day

**Upcoming**:
The release calendar of what the user follows: what came out on past days and what is expected on the next ones.
_Avoid_: schedule, agenda, calendar feed

**Release date**:
The day a follow published something, kept after its feed item is gone; one after today is an announced date, which the source gave.
_Avoid_: air date, upload history

**Forecast**:
The next releases expected of a follow, worked out on the device from its Release dates. Each one is Scheduled (an announced date), Usual day (its Weekly slot, or the weekdays of a daily follow) or Estimate (its usual gap, as a range of days).
_Avoid_: prediction, schedule

**Late**:
An expected release whose time has passed with nothing out; it stays on today with the day it was due.
_Avoid_: overdue, missed, delayed

**Heavy load**:
The per-source state in which the app paces itself because refreshing that source risks overloading it.
_Avoid_: throttling mode, slow mode

**Smart updates**:
The setting that turns on watch tiers, upload cadence and heavy load for refreshes.
_Avoid_: adaptive refresh, lazy load

**Category**:
A group the app makes from each channel's category on its source when categorizing By channel. It belongs to the app: the user can hide it, copy it into a user group or take channels out, but not rename, reorder or delete it.
_Avoid_: auto group, auto category group

**Library scope**:
The group, categories, types, upload frequencies and sources picked to narrow the Feed or the Subscriptions list; a pick the app no longer offers drops out.
_Avoid_: filter state, selection

**User group**:
A group the user made and edits; never filled by categorizing. It holds all channels, or its rule's matches plus the channels added by hand, minus the banned ones.
_Avoid_: custom group, manual group

**Group rule**:
What a user group matches channels by: terms or one regex over the checked fields (name, description, tags, categories). A matched channel joins on its own.
_Avoid_: smart group, filter, name match

**Ban**:
A channel the user took out of a user group; it stays out even when the rule matches it or it was added.
_Avoid_: exclusion, block

**Playlist folder**:
A tag over playlists; a playlist can be in several folders, and deleting a folder keeps its playlists.
_Avoid_: playlist group, collection

**Smart playlist**:
A playlist whose rules collect matching items from the subscriptions' feed; collected items stay after the feed drops them.
_Avoid_: auto playlist, generated playlist, filter

**Device sync**:
Keeping the user's own devices in step over the local network or a VPN, with no server: each device holds all the data and exchanges changed rows with the others.
_Avoid_: cloud sync, account sync; "synced" alone, which already means a synced playlist or a setting that travels in backups

**Peer record**:
Everything this device knows about one paired device: what its connections told (app, platform, what it takes), when it was last seen, and what is live while connected. One place keeps it and forgets it.
_Avoid_: peer state, peer info

**Sync group**:
The devices the user paired. Pairing a device with any member adds it to all of them.
_Avoid_: cluster, mesh, account

**Handoff**:
Picking up on one device what another was playing: the same item and queue, paused at the same position.
_Avoid_: cast, remote play

**Refresh round**:
One pass that fetches new uploads for the subscriptions due, applying Smart updates; retries a source asked to wait at its time, and first catches up from the Sync group.
_Avoid_: update job, poll

**Sync selection**:
Which kinds of data travel between the devices, whether sync is paused, and which kinds a device must pull in full again after being turned back on.
_Avoid_: sync filter, sync settings

**Stream relay**:
A paired device carrying a source's traffic for another device the source blocks: the requests, the playback and the downloads go through it as byte tunnels.
_Avoid_: exit node, VPN, proxy (the app's own proxy setting is another thing)

**Relay route**:
How one source's traffic travels on this device: Automatic (direct until a block, then through a relaying device), Never, or Always through one device.
_Avoid_: relay mode, source proxy

**Reachable device**:
An Android device with "Keep this device reachable" on: a foreground service keeps sync and relaying running with the app off screen (ADR 0007).
_Avoid_: always-on mode, background sync

**Settings catalogue**:
The one list of every setting row with its section, title and hint; the Settings page, its search and the jump to a row all read it. An entry that edits exactly one Pref carries it, so a switch or choice row renders from the entry alone.
_Avoid_: settings index, search index

**Opening**:
How an item opens when the user (or the queue, or a Handoff) picks it: Play in the player, Read in the reader, or the Series page for a card that stands for a whole series. Decided in one place from the item's kind and type; "Open in browser" is a menu action, not an Opening.
_Avoid_: tap action, route, launch

**Progress**:
How far the user got in one item, read from its history row: finished, the fraction for a bar, and where to resume. Time for video, music and podcasts; the page and page count for a comic; the text offset and text length for a book. Nothing outside it reads the stored position as time or pages.
_Avoid_: watch progress, position

**Book**:
A work of reflowable text: a series whose entries are EPUB files or HTML chapters, read in the book reader (docs/reader.md).
_Avoid_: ebook, novel

**On this device**:
The built-in source of books opened from the device's files: a copy in app storage named by its hash; its library row and progress sync, the file does not (docs/reader.md).
_Avoid_: local library, imports

**Item traits**:
What a content type can do: resume, download, seek by time, be archived, open in the player or the reader. One table answers it for every type, so a new type is one row.
_Avoid_: capabilities, type flags

**Section walk**:
Moving through a series' entries across pages and sections: the loaded entries, the next page, the next and previous entry, and whether an entry is the last. The player, the series page and the reader share one.
_Avoid_: episode pager, season cursor

**Chapter download**:
A comic chapter saved for offline reading: a folder of page files with a `pages.json`, tracked by one manual download row with pages done and page count. The reader reads it before the network (ADR 0010).
_Avoid_: chapter archive, page cache

**Audiobook download**:
An audiobook saved for offline listening: a folder of one audio file per chapter with a `parts.json`, tracked by one manual download row with chapters done and chapter count. The player plays each chapter from its file (docs/library.md).
_Avoid_: book archive, chapter downloads (each chapter is not a row)

**Backup table**:
One table a backup carries, with its section, its shape in the file, its export and how a restore merges or replaces it: the newer row wins, the union, a match by name, appended, or the backup's values win. A table the file lacks is not touched (ADR 0008), except the sources of works, which a replace empties.
_Avoid_: backup field, backup section (a section holds several tables)

**Series shelf**:
A comic's volumes or a video series' seasons as the series page shows them: the source's sections, or the user's own volumes, the entries' volume or season numbers, or blocks of entries (docs/library.md); which one is open, each volume's entries, title and how far it is read or watched, and what Download volume or Download season queues. Decided in `sharedLogic` (`SeriesShelf`); the page only draws it.
_Avoid_: comic shelf, volume list, volume grid, season tabs

**WireGuard tunnel**:
The app's own traffic sent through a userspace WireGuard client (`wireproxy`) that serves a SOCKS5 port on 127.0.0.1, with the configs the user imported or a provider's servers, the one in use, and a switch to the next after 3 refusals from one host (ADR 0009). Not a relay "tunnel" (the bytes a paired device carries for a source, ADR 0007), and not a system VPN.
_Avoid_: VPN, relay

**WireGuard provider**:
A VPN service whose account gives the tunnel every server: Mullvad (by account number, the app registers this device) or Windscribe (one imported generator config). One at a time, next to the imported files; the user picks the source (ADR 0009).
_Avoid_: VPN account, subscription

**Relay list**:
A provider's server list (hostname, country, city, key, IP), fetched outside the tunnel when the provider is added and through it at most once a day after that; kept on the device (ADR 0009). Not a sync relay (ADR 0007).
_Avoid_: server cache

**Server rotation**:
Moving the tunnel to another server inside the location filter on purpose: for each new video, every N minutes once no video is open, or at app start (ADR 0009). Not block switching, which moves after 3 refusals.
_Avoid_: hop, shuffle

**Hidden browser**:
The device's web engine loading a page for an extension with no window (`webview.load`), within the extension's allowed hosts. Not the browser window, where the person passes a browser check or signs in (docs/extensions.md).
_Avoid_: headless WebView, background browser

**Extension usage**:
What an extension asked of the hidden browser and which browser checks the person finished for it, counted by host and day on this device for 30 days. Not its health, which is how its requests went.
_Avoid_: permissions, activity log
