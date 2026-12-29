# Torrents

How Tyba opens, plays, downloads and shares a torrent the person brings as a magnet link or a `.torrent` file. Why it is built this way: [ADR 0028](adr/0028-torrents-opt-in.md).

## Adding a torrent

- Library › Torrents stands under Media, after the types of works, with how many torrents the person added, and lists them. While torrents are off it says what others can see and turns them on. A content limit that hides torrents hides the list, which names the setting, and their number. A device without an engine has no such section, and there the page, the player and the queue say that this version cannot open torrents. Adding a file says it too where the engine does not load.
- *Add torrent* takes a magnet link of up to 64 KiB or a `.torrent` file of up to 10 MB. Nothing connects until the torrent's page opens.
- A magnet link submitted in the search of the Feed or of Browse opens *Add torrent*. No source sees it, and it is not kept among past searches.
- A link or a file from another app opens *Add torrent* filled in, after the app lock ([ADR 0012](adr/0012-app-lock-gates-ui.md)). Adding it is the person's own tap. Android takes `magnet:` links and `application/x-bittorrent` files; the Flatpak registers both.
- On desktop an app that is already open gets the link over the socket `open.sock` in its data directory, and the second one closes. One started with nothing to open stays, and keeps the data of its torrents in a folder of its own, so neither deletes what the other plays. Once that one is closed, the next start with no other app open deletes its folder, and a download it had not finished is fetched again.
- A torrent's page is the page of a work: seasons are its sections and files are its entries, in the order their names give. Other files are listed below them. It has no Follow, and its seasons cannot be rearranged. *Add to library* saves it like any work.
- A torrent brings no cover, so the first of its videos to play past a tenth of its length, or five minutes, gives a frame (`TorrentCovers`), taken from the screen and kept on the device as its cover. It never replaces a cover the person chose, does not come back once reset, and goes when the torrent is removed.
- The page asks for the file list when it opens. After two minutes without anyone it says so and offers to try again; the torrent stays in the list.

## Playing while it arrives

- `TorrentPlayback` gives the players the address of a file from the app's `FileServer` ([player](player.md)). The place being watched comes first, and a seek moves it. Next and previous go on without waiting for the file.
- While it waits, the player says for what: people who share it, Wi-Fi, a proxy or the tunnel; then how many people send it and how fast.
- Two minutes without a byte while the player is out of data end in "Nobody is sharing this now", not counting the time without a network that torrents may use. Retry starts at the same place.
- Subtitles inside the torrent are tracks. They come before the video, for at most 10 seconds from the first bytes. One whose name gives no language tag is shown by its name, and picking it holds for that item only, also after a retry.
- A paired device does not take up a torrent another one plays ([handoff](sync.md)): each fetches only what is picked on it.
- A file that cannot be stored, or torrents turned off, stops the player with the reason.

## Downloading to keep

- Download takes a file, a season or the picked files into the download queue ([downloads](downloads.md)), with its pause, retries and progress. There is no audio-only choice, and no archive rule picks a torrent.
- `TorrentDownloads` fetches the file into the torrent's data, so what was fetched to watch and is still there is not fetched again. That data stays while the download is paused, failed or waiting, also through a restart of the app. The engine checks it when it opens the torrent again and fetches what is damaged anew.
- With torrents off, or no network they may use for 30 seconds, the download goes back to the queue without a failed attempt and starts by itself later; a queued row says what it waits for: torrents turned on, Wi-Fi, a proxy or the tunnel. Two minutes without a byte are a failed attempt; after the last one it says that nobody is sharing it.
- The finished file goes to the downloads folder with its subtitles, at most 20 of up to 5 MB each. It is a second name of the same data where the system allows that, and else a copy (always on Android), which takes the room twice while it is shared, so it starts only when both fit. Moving or deleting the file leaves the sharing alone, but editing it in place changes what is shared too. What the engine then fetches again goes to a copy of its own, never into the edited file (Windows cannot tell the two apart).
- Deleting a download ends its sharing and deletes the subtitles kept for it and its data, unless that is being watched. The other downloads of the torrent go on.

## History and other devices

- An entry carries the torrent's magnet link as its address, also when it came as a file: the hashes, the name and the trackers that fit in 4 KB. So the link follows the entry into the history, the queue, playlists and the library, syncs and is backed up with it, and goes with the last entry of the torrent in the history, however that leaves it, with what was picked in the player for the torrent (quality, speed, audio, captions), whose key names it. A work in the library keeps its own; finishing an entry adds the work there, unless that is off.
- The list of torrents and their data stay on the device. On a paired one, the page offers to add the torrent from the link the history or the library keeps. Playing an entry adds it too. With torrents off, both say so and nothing is added.
- Removing a torrent leaves what the history and the library say of it.
- People in a [watch together](watch-together.md) session never get the link, though the id of an entry holds the hash of its torrent. A link they send is dropped, and what they suggest is only looked up in the list here. An entry opened there plays by the link this device has, in the list, the history or the library.
- Nobody rates a torrent, so it counts as one from a mixed source ([library](library.md)).

## The layer and the engine

- The app uses its own interfaces: open a link or a file, list its files, read a range that waits for its bytes, download, stop sharing, report people and speed.
- The adapter for jlibtorrent is the only code that imports it. An architecture rule checks this.
- A torrent's id is its v1 info hash, or the start of the v2 one when it has no other, so history survives a change of engine.
- A file is named by its path inside the torrent. Files that only pad it are not listed.
- The place being read says what to fetch first, and the reader that moved last leads.
- The sharing ratio is counted above the engine.
- libtorrent does not tell when the last few KB of a write find the disk full: the piece looks damaged, and it refuses who sent it. The adapter takes damage on a full disk for the full disk, and lets everyone it refused so far send again once a file is asked for anew. libtorrent also counts what was lost as written, so the adapter then keeps only the pieces that were checked and fetches the unfinished ones anew.

The players and the downloads reach a torrent's bytes the same way whatever the engine is.

```mermaid
flowchart LR
    P["Players"] --> S["Loopback server on 127.0.0.1"]
    D["DownloadManager"] --> L["Torrent layer"]
    S --> L
    L --> A["Adapter for jlibtorrent"]
    A --> E["Engine"]
```

## Network

| The app's network | How the engine connects | Off |
|---|---|---|
| Direct | By itself | Port mapping, local discovery, WebSocket trackers |
| SOCKS5 proxy or tunnel | Through its SOCKS5 address, names unresolved | Also the DHT and incoming connections |
| HTTP proxy or DNS-over-HTTPS | Through a loopback SOCKS5 server that dials as `AppNetwork` does | As above, and all UDP |
| Proxy or tunnel down | Not at all | Everything |

- A change of route applies to open torrents: they pause, change and go on.
- *Only with a proxy or the tunnel* blocks torrents on a direct network.
- A private torrent uses only its own trackers.
- The DHT is off behind a proxy because the engine looks up its first addresses outside it.

## Sharing and temporary data

- What was downloaded is shared until the ratio is reached, 1.0 at first, counted over all the files downloaded of the torrent. Library › Torrents shows how far it is and has *Stop sharing*; on Android the downloads notification has it too. Sharing ends when the torrent is removed or the app closes, and does not start again. So it does when Android stops the service behind the notification: Android 15 lets a `dataSync` service run six hours a day in the background.
- A watched file goes, with its upload, ten seconds after playback leaves the torrent, so the next episode finds the people still there, also when another file of the torrent is downloaded or shared. The episodes watched before go sooner when the next one needs their space, by the limit or on the disk. What an app that was closed while playing left behind goes at its next start. The link stays in History.
- *Wi-Fi only* is on at first.
- A file that does not fit in the space for temporary data, or on the disk, does not start, and the player says so.

## Untrusted input

A torrent's names and sizes come from strangers: sizes have limits, at most 10,000 files are kept, and names are cleaned before they reach the disk or the screen. Neither a link nor a name reaches a log or a crash report.
