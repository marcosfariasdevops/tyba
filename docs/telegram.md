# Telegram

How Tyba reads the Telegram channels a person picks. Why it is built this way: [ADR 0029](adr/0029-telegram-channels-built-in.md).

## The layer and the library

The app uses its own interfaces, and the adapter is the only code that imports the Telegram library. An architecture rule checks this. The contract tests run on the adapter and on the fake.

What the screens, the players and the downloads ask for reaches Telegram only through the layer.

```mermaid
flowchart LR
    B["Browse, Feed, channel page"] --> L["Telegram layer"]
    P["Players"] --> S["Loopback server on 127.0.0.1"]
    D["DownloadManager"] --> L
    S --> L
    L --> A["Adapter"]
    A --> T["TDLib"]
```

- A channel is a source of its own, and an item's id is its chat and message id, the same on every device.
- The library runs during a sign-in and while something uses it, and stops 30 seconds after the last use. A paused item counts as use.
- `Telegram` (`sharedLogic`, `telegram/`) is the account of this device: its state, the sign-in and its runs. `TelegramClient` is one run of a library, `TdlTelegramClient` the adapter over TDLib, `FakeTelegram` the fake. The platform module binds a `TelegramHost`; without one Telegram is unavailable, as on iOS.
- The packages carry only their own system's TDLib. On Linux it needs OpenSSL 3 and glibc 2.34; where it does not load, the sign-in says so (`TelegramRefusal.NoLibrary`).

## Key and session

| | API key | Session |
|---|---|---|
| What it is | The person's `api_id` and `api_hash` | The sign-in of this device |
| At rest | Sealed by `SecretVault` | Encrypted by TDLib, its key sealed by `SecretVault` |
| Device sync | Never | Never |
| Backup | Encrypted backups only | Never |
| Sign out | Stays | Ended at Telegram and deleted |

```mermaid
stateDiagram-v2
    [*] --> NeedsKey
    NeedsKey --> SignedOut: key stored
    SignedOut --> SigningIn: sign in
    SigningIn --> SigningIn: number, QR code, code, password
    SigningIn --> SignedOut: given up, files deleted
    SigningIn --> SignedIn: account connected
    SignedIn --> SignedOut: signed out here or from another device
    SignedOut --> NeedsKey: key removed
```

- The account and the key of TDLib's files are one setting (`device.telegram.session`), written once Telegram has opened the session. The files are in the app's data folder, on Android in the part no system backup copies.
- Signing out waits 10 seconds for Telegram. With no answer the device forgets the session all the same, and the app says that it is still listed among the person's devices.
- A session ended from another device, or files that no longer open, sign out here and delete what is left.
- Removing the key signs out. Changing it asks for a new sign-in.
- Neither enters a log, a crash report or diagnostics, and nor do phone numbers, codes, channel names or messages.
- On a device with no secret store both keys are plain text, and the app says so before sign-in. Where the store is there but does not answer, neither is kept, and the app says that instead ([ADR 0023](adr/0023-secrets-sealed-at-rest.md)).
- TDLib keeps no list of the account's chats between runs, since it would hold the channels the person did not pick.
- TDLib does not encrypt the media it caches. Each run starts by cutting this cache to 1 GB and to what was used in the last 7 days, and signing out clears it.

## Connecting

Settings › Integrations & trackers › Telegram, in `sharedUI`'s `telegram/`. One page shows the step the account is at:

| Step | What it asks or says |
|---|---|
| Key | The two values, with the steps on my.telegram.org beside them and what to try when the site only says ERROR |
| Connect | What the app reads and keeps, that it is unofficial and that channels show Telegram's ads; then a QR code or a phone number |
| Code, password | What Telegram asks for next. A refusal shows at its field, and too many tries hold the button for the time Telegram gives |
| Account | The name, the channels, sign out and the key |

- A wide page starts with the QR code, since the phone that scans it is another device; a narrow one starts with the phone number.
- What the person types lives as long as the page and never enters a saved state, which the system writes to disk. Closing the page gives the sign-in up; switching to another section of the app keeps it.
- The channel picker lists the account's channels with none chosen. A chosen one has a content type, an audience and whether its episodes are put into [series](#series), and a new choice starts as Automatic, Mixed and with series. The rows' pictures stay in memory, so a channel nobody picked leaves none on the device.
- The choices, with the channels' names, stay on the device through a sign-out or a removed key, for the same account to find them again.

## Browsing

`TelegramSources` is a [built-in source](extensions.md#built-in-sources): `@telegram#<chat id>` is one picked channel, beside the extensions' sources in Browse and search, and its channel page is the same channel as a creator.

- An item is one message with a video, a sound or a file. Its title is the caption's first line, else the file's name; a sound's own tags come before its caption. Text alone is left out, and so are pictures, except in a channel of comics, where the pictures sent together are one chapter.
- The message and the file's extension say what an item opens as; the content type the person chose decides the unclear ones, such as a ZIP of a comic. A file that nothing in the app opens is listed as unavailable, and a CBR, CB7, CBT or PDF says that the app does not open that format.
- Telegram lists one kind of media at a time, so the newest list asks for each kind and merges them by message number. A search asks within that channel only.
- Every item is rated by the channel's audience, and at least as adult where Telegram marks the message as sensitive. A channel's own page goes by its own audience (`ContentGate.creatorRating`), not by the most adult channel's. A stored item counts at least as its channel does now, so a channel set to adult later hides what was saved from it too, on this device and while the choice of the channel is kept, which a sign-out leaves.
- Lists, channel pages and names are not cached on disk (`BuiltInSources.keepsPages`), so none outlives a channel that was taken out or reaches a paired device. The pins of a channel in Browse stay on the device too ([library](library.md)). What the person saves, follows or plays is stored and synced as from any source.
- Telegram opens no channel by its id alone. A new run reads the account's chat list in parts of 100 until it meets the channel, and keeps none of it.
- A picture has a `tyba-telegram:` URL, which the image loader asks `Telegram` for (`TelegramPictures`), so the data saver holds for it. It loads only for a picked channel.
- A channel that was left, made private or taken out of the choice, and a deleted message, say that they are gone.

## The media of a channel

A picked channel is a stream of pictures, videos, sounds and files, so its page has a *Media* section with all of them by date ([UI](ui.md#destinations-and-navigation)). `TelegramChannelMedia` answers it through `MediaSource`, which names nothing of Telegram.

- The page opens on it when the channel's content type is Automatic, and keeps it as a tab when the person chose a type.
- The messages sent together are one post. An album that would be split between two pages comes whole with the second (`Telegram.albums`), and its text is that of any of its messages.
- Library has a *Telegram* page: the chosen channels, and what is kept from them ([UI](ui.md#destinations-and-navigation)).
- Browse has a *Telegram* entry while an account is connected and a channel is chosen: the channels, and what is new in all of them together ([UI](ui.md#destinations-and-navigation)). `JointMedia` merges the channels' pages by date, asks four at a time and leaves out one that the account left. One that fails for another reason is asked again once the others have nothing more, and the list says so if it still does.
- A tile loads the small picture, about 240 pixels on its short side, and the viewer the whole one, both into TDLib's cache with its limit. A picture or video that the channel forbids to save has no button for it there.
- A CBZ is a chapter in a channel of any type ([comic files](reader.md#comic-model)).
- In a channel of comics the pictures of an album are a chapter, as sensitive as any of them: the comic reader opens it and a download saves its pages, both with the whole pictures. A search that finds one of its messages finds the chapter.
- A channel that is private now, or that the account left, says so with the way to Downloads.

## Series

Telegram knows no series, so `TelegramWorks` puts the videos and comic files of a picked channel together by their names, as the generic `WorkSource` ([sources](extensions.md#built-in-sources)). A series found so is a [series](library.md) like any other: its progress, Continue, following, tracking and downloads need nothing of their own.

- `entryNameOf` reads the title, the season or volume and the number from the file's name, then from the caption: `S02E05`, `2x05`, `Episode 5`, `Temporada 2 Episódio 5`, `EP05`, a hashtag, `Vol. 2 Ch. 14`. A name with no number is no entry, and the message stays in the lists by date, which keep every message either way.
- The channel's own title stands for a title the name does not say. Case and punctuation do not tell two titles apart.
- A comic's volumes are the sections of its series, and a file that is a whole volume is an entry apart from the chapters.
- Messages with the same season and number are versions of one entry, told apart by how good they are.
- Only what was read can be grouped. Opening the series reads the newest 1,000 messages with a video or a file, and *Read older messages* as many again; how far the person went is kept with the choice of the channel, so the next run reads that far. The page says until which day it was read, and that something may be missing, until there is nothing older. A reading that was cut short goes on to where it was going. What was read stays in memory only.
- A series is as sensitive as its most sensitive entry.
- It is on for each channel shown as Automatic, Video or Comics, and the *Series* chip beside the channel turns it off.

## Following

A followed channel is a subscription like any other ([Feed refresh](library.md#feed-refresh)): a refresh asks for its newest page, and what is new reaches the Feed and the notifications.

- One run of the library serves a whole refresh. On Android it ends with a background refresh, since the system may freeze the app right after.
- Telegram stays connected only while the app uses it, so nothing arrives by itself: news comes with a refresh.
- A pause Telegram asks for stops the source's round, and its channels are due again once the pause is over.
- On a device with no account, or where the channel was not chosen, the channel's page and the Feed, once for all its channels, say so with a button to the page that sets it up. It counts as no failure, what is stored stays, and nothing of it is written to the subscription, which syncs to devices that may have the account. The channels refresh by themselves once the account and the choice are there.

## Playing

A video or a sound plays while it arrives, without a copy in Downloads. `TelegramPlayback` gives each quality an address of the `FileServer` ([player](player.md)), and `TelegramArrival` reads that file for it.

- Only what plays is asked for: 16 MB from where the player reads, and the next part once half of it is used. A seek stops the old request and starts one at the new place, so a file above 2 GB opens as fast as a small one.
- The qualities are the file as it was sent and the smaller versions Telegram made, H.264 first, one for each height. They are single files to the player, so its quality menu works as for any source.
- What names a file to Telegram expires. A refusal looks the message up again and goes on from the same byte, three times in a row at most. A lost connection is waited for, and the player says so.
- A full disk, a deleted message, a channel that is gone, a session that ended and a pause Telegram asks for longer than a minute stop the item, and the player says which one it was.
- The bytes stay in TDLib's cache, unencrypted, so a video watched to its end may be whole on this device. The cache is cut once nothing plays, too, and at the start of a run. A part that a cut took is fetched again.

## Downloading

A video, a sound, a book or a CBZ downloads as one file through the same queue, rules and folder as any other item (`TelegramFiles.saving`).

- It is copied in parts of 64 MB, and TDLib's copy of each goes once the part is in the downloads folder. A pause or a restart goes on from the last byte copied.
- Whoever plays a file and whoever saves it read it through one `TelegramArrival`, since TDLib downloads one part of a file at a time. The player's needs go first, and a download goes on with what they leave. While a player has the file open, TDLib's copy stays, until the cache is cut.
- A quality picked for downloads takes the version of that height or the one below it. Telegram gives no sound apart from its video, so an audio download keeps the smallest version.
- A channel that forbids saving keeps its videos, books and chapters open to play and read, but nothing of it is downloaded or archived, the comic reader does not save, share or copy its pages, and the row says that its publisher does not allow copies.
- A finished file stays after signing out. A book or a CBZ opened without a download is a copy that goes when it closes.

## Network

| The app's network | How the client connects |
|---|---|
| Direct | By itself |
| SOCKS5 proxy or tunnel | Through its SOCKS5 address |
| HTTP proxy or DNS-over-HTTPS | Through a loopback SOCKS5 server that dials as `AppNetwork` does |
| Proxy or tunnel down, or an invalid resolver | Not at all |

- TDLib takes a proxy only after it has started, and connects at once by itself. So it starts with no network, gets the route, and only then goes online. A change of route goes offline first too, and drops the proxies TDLib had stored. A client that cannot change its route or go offline stops, with the account still connected.
- Once TDLib has been connecting for 5 seconds behind a proxy that answers, it looks for Telegram's addresses at Google and other hosts, past the proxy. No option stops this, so the adapter takes it offline and online again after 4 seconds. A proxy too slow for Telegram to answer in that time does not connect. The adapter's 4 seconds stop while the device sleeps and TDLib's 5 do not, so a device that sleeps in the middle may ask Google once.
- With no proxy it asks the system's DNS, which is why DNS-over-HTTPS needs the loopback server. When it cannot connect it also asks Google for Telegram's addresses.

## Telegram's terms

Read on 2026-12-24, in stored copies from October 2026 of the [API terms](https://core.telegram.org/api/terms) and the page on [sponsored messages](https://core.telegram.org/api/sponsored-messages).

| Term | In Tyba | Issue |
|---|---|---|
| 1.1 Guard privacy | The two sections above | #1630 |
| 1.2 New features only within the terms | This table | - |
| 1.3 Telegram's basic features work as people expect, and nobody needs this app to see a message | The app sends no messages, so others see no difference; Telegram itself hears of the [ads](#sponsored-messages). It offers no chat, and says that it only reads | #1631 |
| 1.4 Nothing on the person's behalf, no tampering with read states | Read-only, but for what an ad is told about | #1630 |
| 1.5 No use for AI | No channel content reaches an AI feature | #1632 |
| 2.1 Own `api_id` | Each person's | #1631 |
| 2.2 Say in the store description and the in-app introduction that the app uses the Telegram API and is part of its ecosystem | The first screen, the README, the AppStream description and the release page | #1631 |
| 2.3, 2.4 No "Telegram" in the app's name, no logo | A generic icon | #1631 |
| 3.1, 3.2 Earning money, and saying how | Tyba earns none | - |
| 3.3 Sponsored messages in channels | Below | #1634 |
| 4.1, 4.2 A breach is told to the key's owner, with ten days to fix it before the API may be cut off | A fix release | - |

An app that lists only a channel's media still gives access to its content, so 3.3 applies. The page on sponsored messages describes ads inside videos without saying that other apps must show them; the owner chose to.

## Sponsored messages

- `BuiltInSources.ads` is the app's side of them (`ChannelAds`, `Ad`), and `TelegramAds` answers it for the picked channels only. No setting turns them off.
- Asked for each time a channel's page opens, used for 5 minutes, and asked for again when its place comes on screen later than that. The library runs for as long as an ad is held, since Telegram knows it only in the run it came in.
- Shown after the last item of a list that is there to its end, and at the end of the viewer. A search, a closed channel and a list of several channels have none, nor have Feed and search.
- An ad that does not come leaves no trace, and holds nothing up. Its picture has 10 seconds, and the words count without it.
- Over a video there are those that Telegram names for it (`VideoAds`), only in fullscreen. The start delay, the delay between them, and the least and most time on screen are Telegram's, and count only while the video plays. One can be closed after the least time and goes after the most, and each shows once per video. They also stand still while the ad's menu or dialog is open, and while it has no room on screen. They are asked for the first time the video plays in fullscreen, and again when the answer is older than 5 minutes by the next one's turn. A video left for 5 minutes lets the library go.
- Labelled as an ad or a recommendation, with who shows it. The information button gives what Telegram says of the advertiser, and that Telegram is told.
- Telegram is told once that it was seen, when its whole text was on screen; that it was opened, only when it was; and of a report, with the reason chosen. Reported, it goes from the page, also when Telegram gives the same one again.
- A link outside Telegram's own addresses asks first, as any other link does.
