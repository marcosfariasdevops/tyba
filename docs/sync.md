# Device sync

Peer-to-peer sync between a user's own devices: pairing, what each device shares, battery behaviour, the device list and how history is attributed. No server, relay or account is involved.

For sessions with other people, see [Watch together](watch-together.md).

## Trust
- Each device has an EC P-256 key and a self-signed certificate; its id is the SHA-256 fingerprint of the public key.
- On iOS common code writes the identity's certificate (`selfSignedCertificate`) and CryptoKit signs it. The system gets the identity in memory, so its key is in no Keychain item. iOS finds and announces devices through the system's Bonjour daemon (`BonjourDiscovery`), since a multicast socket of its own needs an entitlement Apple grants. `Info.plist` names the service, and iOS asks the person at the first search; after a no, the connection check says so, and opening it or coming back to the app searches again.
- While the secret store fails ([network.md](network.md#secrets-at-rest)), `OwnIdentity` keeps an identity in memory for the run: its key is never stored in the open, and a sealed identity the store withholds is not replaced. Sync does not start and pairing fails as `PairingFailure.SECRET_STORE`, since a peer would keep a key that is gone after the run; the device card says why. Each use asks the store again, and sync starts once the identity is stored. History, handoff and the refresh lease go on under `device.sync.id`, the public id, which stays in plain text. An identity whose key is lost is replaced.
- Pairing runs a commit-then-reveal nonce exchange bound to both certificates, and both users confirm the same 6-digit code, so a man in the middle cannot match a code it learns after committing.
- Pairing with one member joins the whole group: the member list is the `sync_devices` table, and removals are recorded in `sync_removed`.
- After pairing, every connection is mutual TLS 1.3 with a self-signed certificate on each side, which the handshake accepts as valid (`AnyCertificate`); the device id is then read from it, and the diagram below shows what a connection from an unpaired device gets.
- Repos (with their pinned key), extensions and grants sync without the restore dialog, since a paired device is trusted. An extension row applies only if its signature verifies against its repo's pinned key and it passes the install rules: id and version are the signed manifest's, no move to another repo, not older than installed. Manual installs stay local.

What a later connection accepts:

```mermaid
flowchart TD
    A["TLS 1.3 handshake<br/>mutual, self-signed certificates"] --> B{"valid self-signed<br/>certificate?"}
    B -- no --> X["handshake fails"]
    B -- yes --> C["peer id = SHA-256 fingerprint<br/>of its public key"]
    C --> D{"this device,<br/>or not the expected id?"}
    D -- yes --> X
    D -- no --> E["Hello exchange"]
    E --> F{"versions match?"}
    F -- no --> M["Admission.Mismatch<br/>update this or the peer"]
    F -- yes --> G{"pairing asked?"}
    G -- yes --> O{"open for pairing<br/>on both sides?"}
    O -- yes --> P["Admission.Pair<br/>pairing exchange"]
    O -- no --> Y["Bye BYE_PAIRING_CLOSED<br/>or PairingFailure.CLOSED for the dialer"]
    G -- no --> H{"id in sync_devices?"}
    H -- no --> R["Bye BYE_NOT_PAIRED"]
    H -- yes --> I["Admission.Admit<br/>sync session"]
```

A removed device stays out: its `sync_removed` row is synced, so every member drops its `sync_devices` row until it is paired again.

## Rows and conflicts
- SQLite triggers write each changed row's key to `sync_log` with a hybrid timestamp and the writing device. Deletes are tombstones, dropped after 90 days. A peer's row wins on a greater (timestamp, device). Peers pull by a per-device `seq` cursor.
- A session (`SyncSession.kt`) walks the log by `seq` in pages of 200, so a page costs its own rows and not the log's length. After each round it remembers how far it read, past the peer's own rows and those of types that are off, so the next local change starts there. That place lasts for the session and is never told to the peer: its stored cursor moves only to rows sent, so nothing held back by a pause or a dropped connection is passed over. A `seq` is only ever followed by a greater one, and a row that changes gets a new one, as do the rows of a type turned back on that are still sent (see [What each device syncs](#what-each-device-syncs)). From that switch on, a session that began without the type holds its changes, since a later number would take the peer past those rows; the app starts the sessions over at once, and turning the type off again lets them go on.
- A row can come before its parent in the log: a refreshed subscription is logged behind its feed rows. The sender puts such a parent ahead of the page with its first row, and sends it again in its own turn. A row that still comes first, as from an older version, waits in memory and is written with the page that brings its parent, or with the last page; the cursor stays before it until then. Groups, playlists and folders are not sent ahead, since the merge by name (below) must not see one with only some of its children. A row whose parent is of a type this device does not take is not kept in memory; the cursor stays before it until the last page all the same, so turning the type on in between gets the row again.
- What follows from a peer's changes, such as the [match groups](library.md#media-links), runs once per batch of pages, before the cursor passes the last page. When the session ends in the middle it runs for the pages that arrived, and after an app that died there, with the first batch of the next run, an empty one included.
- Last writer wins has two exceptions, `follow_states` and `inbox_events`, and a source of a work merges its home apart (below). In `follow_states`, with a trusted local log entry, higher `generation` wins; at the same generation a completed baseline beats a pending one; when both are complete the later `baselineAtMillis` wins. A distrusted local entry (timestamp 0) loses to the peer as for other tables. `follow_states` rows seed at `COALESCE(baselineAtMillis, 0)`; `inbox_events` rows seed at `COALESCE(ackAtMillis, firstSeenAtMillis)`.
- The `inbox_events` merge rule differs from normal later-write: an acknowledgement (`ackAtMillis` set) beats a local pending row (not a local `UNDONE` row), and between two acknowledgements the earlier `ackAtMillis` wins with its origin; equal acknowledgement times and two pending rows follow normal later-write. A cleared row (`ackAtMillis` null) without origin `UNDONE` loses to a local acknowledgement or local `UNDONE` row. Undo is the exception that follows normal later-write: an incoming cleared row with origin `UNDONE` against a local acknowledgement uses the normal `(timestamp, device)` rule, and an incoming acknowledgement against a local `UNDONE` row also uses the normal rule. The merge goes row by row, so after two devices act on two copies of one entry both states can stand; the Inbox then keeps the entry pending, in its reads and when it settles copies ([library](library.md#subscriptions)).
- A subscription's `notify`, `showInInbox` ("Show in Inbox") and `showInUpcoming` ("Show in Upcoming") are ordinary columns of its row and follow last writer wins. When a peer row lacks one of the last two, a new row is stored as on and an existing row keeps its local value.
- Rows with numeric ids use random 63-bit ids. Devices sync only when their database versions match; protocol 4 is current.
- Triggers are installed when the database opens and reconciled with the rows when stale. A tombstone is logged before the row goes, and a winning parent re-logs its children. History-like tables seed at their own time. Retention deletes are local and leave no tombstone.
- `feed_items.firstSeenAtMillis` is stable on one device across refreshes, and a peer's later feed row replaces it like any other column. The title, channel and series title of a feed row are stored in Unicode normal form C whatever form the peer sent; composing them is not a change and keeps the row's timestamp.
- Rows that only the author rule cannot settle wait at timestamp -1, unsent, until reviewed (see [What each device syncs](#what-each-device-syncs)).
- User groups, user playlists and playlist folders with the same trimmed, case-insensitive name merge into the row with the smaller id, with children moved and unioned. Bookmarks and media links are not merged by name. A peer's deletion of such a row waits for the last page; when a same-named row with a smaller id is here by then, the row merges into it instead, so children the peer never had, because its sync was interrupted, are kept. The deletion of any other row, a source or built-in playlist or a category group included, is applied with its page.
- A merge gives the row that stays the timestamp of the one merged into it, when that is later, and does the same for a child both had. So a deletion made before the merged row was last changed loses on every device, by the ordinary rule: the person who deleted never saw what the list now holds. What it held before the deletion may come back with it. A deletion made later still wins, and one made on a device that has seen the merge is always later. Clocks that disagree decide only between devices that had not heard of each other, as for any edit. The timestamp is not the time of the merge, since each device merges at its own moment. An edit of either row (a rename, a rule) that the merging device had not heard of can lose to the merge.
- When a peer's deletion of a group, playlist or folder is applied, the tombstones of its children older than the deletion carry the deletion's time, not the time it was applied, so they do not beat a child that a merge elsewhere kept.
- A row whose parent was deleted here is set aside in the log (`Orphans.kt`): not in its table and not sent. A peer that edits the parent before it hears of the deletion brings the parent back, and the rows set aside come back with it; its log does not send them again. They are dropped with the tombstones after 90 days. A row whose parent was never here is not kept.
- The sources of a work and the entries placed by hand (ADR 0030), `work_sources` and `entry_places`, travel with history and seed at `updatedAtMillis`. A source's home merges on its own: the row that wins takes the home with the later `homeAtMillis` of the two, so a new order on one device does not undo a removal on another, which would leave what is saved under a source that is no longer the home. A backup that replaces Titles stamps the homes it brings with the time of the restore, so they win over the ones it replaced on every device. After the last page of a pull `flattenWorks` gives every source a home that points at itself: joins made on two devices that form a chain take its last home, those that form a cycle its smallest key, and the sources of a home removed elsewhere take the first of them that is saved, else the first. What was saved under a former home (row, groups, tracker ids and records) fills what the new one lacks. It writes only what the rows say, so all devices end alike. The tracker ids of a work, in `external_ids`, travel with subscriptions, so where that type is off they stay with the source that was the home. A custom cover stays on its device, so when another device removes a work's home, the cover set here does not move to the next source. Two races stay open. When one device removes a home while another moves the source that takes its place to a different work, or when a joined source is edited in the lists on a device that has not seen the join, what was moved or edited stays in that source's own row and does not reach the work; taking the source out of the work shows it again.
- A switch off past the tombstone lifetime cannot trust the local copy, so the type is re-pulled in full.

How one row change travels from a write on this device to a peer's table.

```mermaid
flowchart TD
  W["Write to a synced table"] --> T["SQLite trigger"]
  T --> L["sync_log row<br/>hybrid ts + device + seq"]
  L --> E{"ts above 0?"}
  E -- "no, distrusted (ts 0)" --> U["Never sent"]
  E -- "yes" --> P["Peer sends Message.Pull<br/>with its per-device seq cursor"]
  P --> C["Message.Changes<br/>rows with seq above the cursor"]
  C --> O{"SyncType of the table on?"}
  O -- "no" --> X["Not applied"]
  O -- "yes" --> R{"Greater (ts, device)<br/>than the local row?<br/>follow_states: trusted local log,<br/>then generation, completed<br/>baseline, later baseline<br/>work_sources: the later home either way"}
  R -- "no" --> K["Local row kept"]
  R -- "yes" --> A["Apply: write the row, or a tombstone<br/>kept 90 days (TOMBSTONE_MAX_AGE_MILLIS)"]
  A --> N{"Last page of the pull?"}
  N -- "yes" --> M["mergeSameNamed for groups, playlists, folders:<br/>smaller id wins, children moved and unioned,<br/>the later timestamp of the two kept"]
  M --> F["flattenWorks: one home per work"]
  N -- "no" --> D["Next page"]
```

## Pairing and reach
- Devices discover each other with mDNS (`_tyba._tcp`) on the local network. For a VPN that does not forward mDNS, a paired device can carry a manual address (host or host:port; a MagicDNS name works). The default port is 47110; a busy port falls back to a free one.
- Pairing is done once: pick a discovered device or type an address, then both devices show the same 6-digit code and the user confirms that they match. Both devices must be open for pairing (`PairingState.Open`); a listener that is not answers `Bye(BYE_PAIRING_CLOSED)` and the dialer fails with `PairingFailure.CLOSED`.

How two devices pair:

```mermaid
sequenceDiagram
    participant A as Dialer
    participant B as Listener
    Note over A,B: Discovery: mDNS _tyba._tcp, a typed address, or a scanned tyba://pair link (pins the fingerprint)
    A->>B: TLS 1.3 handshake on SYNC_PORT 47110
    A->>B: Hello with pairing set
    B->>A: Hello with pairing set
    A->>B: Commit, SHA-256 of the dialer nonce
    B->>A: Nonce, the listener nonce
    A->>B: Reveal, the dialer nonce
    Note over B: commitment of the reveal must match, else PairingFailure.MISMATCH
    Note over A,B: pairingCode over both certificates and both nonces, PairingState.Compare
    A->>B: Confirm
    B->>A: Confirm
    Note over A,B: both yes, store rows in sync_devices, delete sync_removed row
    Note over A,B: sync_devices is synced, so the whole group learns of the new device
```
- The pairing dialog shows a QR code of a `tyba://pair` link with every address of this device. Another device pairs by scanning it or by pasting the link into the address field. A scanned link pins the device: pairing succeeds only with the device whose certificate fingerprint is the link's id. The codes are still compared.
- Android has a Scan QR button in the pairing dialog (CameraX to read frames, ZXing core to decode them; no ML Kit, no Play Services). The camera permission is asked only when the button is tapped, and the camera runs only while the scan screen is open. iOS has the same button and rules, with the system's own code reader (AVFoundation). The button is hidden on a device without a camera and on the desktop. Android and iOS register the `tyba://pair` link, so a system camera can open it.
- A `tyba://pair` link opened from outside the app shows "Pair with <name> at <address>?" and dials only after the user agrees. A link from the in-app scanner or the address field pairs at once.

How the app treats a link:

```mermaid
flowchart TD
    L["tyba://pair link"] --> S{"from where?"}
    S -- "opened from outside the app<br/>PairRequest scanned = false" --> P{"PairLink.parse ok?"}
    S -- "in-app scanner<br/>PairRequest scanned = true" --> P
    S -- "typed or pasted in the address field" --> T["SyncService.pairTo"]
    P -- no --> E["error dialog, nothing starts"]
    P -- yes --> Q{"opened from outside?"}
    Q -- yes --> C["ask: Pair with name at address?"]
    C -- cancel --> Z["nothing happens"]
    C -- agree --> O["SyncService.openPairing"]
    Q -- no --> O
    O --> T
    T --> U{"text is a PairLink?"}
    U -- yes --> D["dial its addresses, pair only with its id"]
    U -- no --> V["dial the address, no pin"]
```
- Removing a device removes it for every member; pairing with it again clears the removal.

## Check the connection
Settings > Devices, sync & backup > Check the connection lists, each marked working, warning or failing:
- whether this device listens, and on which port;
- its LAN and VPN addresses (a VPN gets a warning that discovery rarely crosses it);
- whether mDNS runs, how many devices it found, and on iOS whether the person refused the local network;
- for each paired device, every address it is dialed at (manual, found, last) with a TLS test: reachable (with ms), refused, timed out, no route, leads back here, another device, or not tyba.

Any typed address can be tested too.

## What each device syncs
- Each device chooses its own data types (these switches never travel; all are on by default): settings, subscriptions and groups, playlists and bookmarks (including book highlights and their notes), history and progress, the queue, extensions, the feed cache, and Handoff (now-playing and taking up a peer's item).
- [Saved views](library.md#saved-views) travel with the settings, one row per view, so the last edit of each view wins and a peer from before them keeps and passes on the rows.
- What extensions used ([Extensions](extensions.md#sandbox-and-api)) stays on the device that counted it; the removal of an extension that arrives from a peer removes its rows.
- Pause sync stops every exchange on this device while it stays connected; unpausing continues from the stored cursors.
- A type that is off is neither sent nor applied. Turning it back on re-pulls its tables in full from every member and re-sends this device's changes for those tables. A type off longer than the tombstone lifetime is re-pulled without trusting the local copy.
- Changing a switch, or Sync now, restarts the connections, and they redial at once. A device whose sync stops says goodbye to the connected ones first, for at most two seconds, so they show it as gone at once. A connection still dialing, greeting or pairing is closed at once: it counts as no failed dial, and a pairing under way fails as `PairingFailure.PROTOCOL`, while a device open for pairing is open again at the next start. A stop always runs to its end, whoever asked for it.
- Settings > Devices, sync & backup shows, per peer: online or last seen, last successful sync, changes still to send and to receive, and progress while it catches up. It also shows this device's switches with the row count of each type, the size of the sync log, and Sync now.
- Rows a long-off type cannot settle wait for review: one notice per type on the Devices page, with Restore all, Delete all (confirmed) and a per-row Review list. Restore sends the row as a local edit; delete removes it through the triggers, so the delete travels. A peer's later full pull still settles rows it wrote last and no longer has.

What happens when a data type's switch is turned back on.

```mermaid
flowchart TD
  S["Switch on again<br/>SyncSelection setSyncs"] --> W["Sessions without the type hold<br/>their changes until they start over,<br/>or the type is off again"]
  W --> Q{"Off for longer than<br/>TOMBSTONE_MAX_AGE_MILLIS,<br/>or no recorded off time?"}
  Q -- "no" --> R["renumber: this device's sync_log entries<br/>get new seq, so they are sent again"]
  Q -- "yes" --> Z["distrust: live entries get ts 0,<br/>lose to any peer and are not sent,<br/>tombstones are renumbered so they still go out"]
  R --> F["Full re-pull of the type's tables<br/>from every member"]
  Z --> F2["Full re-pull of the type's tables<br/>from every member"]
  F2 --> G["settleDistrusted: a distrusted row<br/>last written by the pulled peer and not sent again is deleted"]
  G --> H["The rest move to ts -1 (REVIEW_TS)<br/>and wait unsent for review: Restore all or Delete all"]
```

## Battery
- Failed dials back off per member from 15 s, doubling to 15 min. The backoff resets on a network change, a new mDNS find of that member, a member-list change and Sync now. A dialed session that ends within 30 s in a `Bye` or an error counts as a failed dial; a restart (`Bye("restart")`) does not.
- While idle (app off screen and nothing playing) pings go every 4 min instead of 30 s and local changes go out every 2 min, or at once when the app becomes active. The desktop never idles.
- The Android keep-reachable service (see Android below) holds no Wi-Fi lock; the multicast lock is held for 60 s after start and after each network change.
- Network policy (`device.sync.network`, chosen on Android; iOS follows Automatic): Automatic (default: unmetered networks; over a VPN only members with a manual address are dialed), Only these Wi-Fi networks (a list of names, "Also over VPN" on by default; reading the name needs the location permission, asked only when this choice is picked), or Always. Outside the policy, sync stops: no socket, no mDNS, no locks.
- Battery saver pauses sync unless the app is on screen.
- Feed refresh is coordinated by a synced one-row `refresh_lease`: one device refreshes the feed for the group and the others skip their background round. The rule and its diagram are in [Library > Feed refresh](library.md#feed-refresh).

The life of the connection to one paired member.

```mermaid
stateDiagram-v2
  [*] --> Idle
  Idle --> Connected: inbound connection, not dialed
  Idle --> Dialing: member due in DialBackoff
  Dialing --> Connected: TLS and Hello accepted
  Dialing --> Backoff: dial failed
  Connected --> Connected: Ping every 30 s, 4 min while idle
  Connected --> Backoff: dialed session ends in Bye or error within 30 s
  Connected --> Idle: Bye restart or a longer session
  Backoff --> Dialing: wait over, 15 s doubling to 15 min
  Backoff --> Idle: reset by a network change, an mDNS find, a member list change or Sync now
  Connected --> Paused: device.sync.paused
  Paused --> Idle: unpaused, continues from the cursors
  Idle --> Outside: outside device.sync.network policy
  Connected --> Outside: outside device.sync.network policy
  Outside --> Idle: network allowed again
```

## Android
- Sync runs while the app is on screen (and a minute after) and before each background new-upload check.
- The service type is `connectedDevice`, not `dataSync`, which Android 15 limits to 6 hours a day.
- "Keep this device reachable" (`device.sync.reachable`, off by default) runs a foreground service (`SyncKeepAliveService`, type `connectedDevice`) with a low-priority notification and a Stop action. Turning it on asks the system for the battery-optimisation exemption; settings shows whether it is granted and links to dontkillmyapp.com. The service restarts after a reboot while the switch is on. Outside the network policy, and while its settings cannot be read, it stays with a "Paused" notification.

## iOS
- Sync and watch together run while the app is on screen or plays, and 20 s after (`OffScreenSync`). Then downloads that go through another device stop, and both close with a goodbye, before iOS suspends the app: it is not reachable until it is opened again, when it listens and dials at once and a stream through another device opens again by itself (see [Stream relay](#stream-relay)). Only a background refresh has sync up in between, for as long as the round takes. A peer's dials fail meanwhile and back off.
- There is no "Keep this device reachable" and no choice of networks: iOS lets no app stay up for it, and gives the Wi-Fi's name only with the location. Settings and their search leave out what only Android can honour (`Setting.androidOnly`).
- Mobile data and a personal hotspot count as metered, and Low Power Mode as battery saver.

## Stream relay
- A paired device can relay one source's traffic when a source blocks this device's address. The relaying device opts in with "Let my devices stream through this one" (`device.sync.relay`, off by default).
- The relay is a TLS-pinned tunnel on the sync port. Per source (`device.relay.<extension id>`) the route is off, automatic or always through a chosen device. Automatic retries once through a connected peer that relays and has the extension, after a block-like failure (HTTP 403 or 429, or a blocked, region-locked or not-a-bot extension error). A route set to always through a device that is not connected fails the request; it never falls back to a direct one. A tunnel asked for just as sync starts waits for its device: up to 8 s after the start (`RELAY_RECONNECT_MILLIS`), and at once after that, it fails as not connected. A second failure through the peer puts the source back on direct.
- The route covers the source's extension requests, the player and the downloads. Other sources and the app's own requests stay direct. The player shows "Through <device>".
- A device with a proxy set neither relays nor lets the automatic route move a source; an explicit always-through route still works.
- The relay refuses non-public addresses and ports other than 80 and 443, accepts at most 16 tunnels, needs the INTERNET and multicast permissions, its upload caps relayed streams, and on Android and iOS relays only on an unmetered network while sync runs. On iOS a relayed request to a local name or address fails before it leaves the asking phone, since NSURLSession connects to this device's own addresses past its proxy (`isRelayableHost`).

One request of one source, from its route to the retry through a peer.

```mermaid
flowchart TD
  R["Request of one source"] --> P{"relayRoutePref<br/>device.relay.extensionId"}
  P -- "Off" --> D["Direct"]
  P -- "Through a chosen device" --> T{"that device connected<br/>and relaying now?"}
  T -- "no" --> F1["RelayUnavailable: the request fails,<br/>never direct, a proxy set here does not matter"]
  T -- "yes" --> V["Through that device"]
  P -- "Auto" --> A{"already moved to a peer this run,<br/>still relaying, no proxy set here?"}
  A -- "yes" --> V
  A -- "no" --> D
  D --> B{"block-like failure?<br/>HTTP 403 or 429, or looksBlocked:<br/>blocked, region-locked, not a bot"}
  B -- "no" --> OK["Done"]
  B -- "yes" --> X{"route Auto, no ProxyPref or TunnelOnPref,<br/>and a connected peer with device.sync.relay<br/>that has the extension?"}
  X -- "no" --> F2["The failure stands"]
  X -- "yes" --> RR["SourceRelay.reroute:<br/>retry once through that peer"]
  RR --> V2["Through that peer"]
  V2 -- "the retry succeeds" --> OK
  V2 -- "the retry fails too" --> D2["Direct again: the source is forgotten"]
```

How a tunnel is opened on the sync port, and where the relaying device can refuse it.

```mermaid
sequenceDiagram
  participant Q as Requesting device<br/>SyncService.openTunnel
  participant L as Relaying device<br/>AdmittedPeers.serveTunnel
  participant S as Source host
  Note over Q: up to 8 s after sync started, waits until the peer is connected and has made its offer,<br/>and without one that relays, the tunnel fails here
  Q->>L: new mutual TLS connection to the peer's sync port, its certificate id must be the paired device id
  Q->>L: Message.Tunnel with host and port
  L-->>Q: Message.Hello
  Note over L: relayDecision, in order: group member, device.sync.relay on and allowed by the platform,<br/>no proxy or WireGuard tunnel, fewer than MAX_TUNNELS (16) open
  alt a rule fails
    L-->>Q: Message.Bye with the reason: not paired, relay off, proxy set or busy
  else relayTarget refuses the target
    L-->>Q: Message.Bye with the reason: refused or unreachable
    Note over L: only ports in RELAY_PORTS (80 and 443), every resolved address public<br/>and outside this device's own networks
  else the target is dialed
    L->>S: dial by dialPublic
    Note over L: an IOException while dialing also ends in Message.Bye with unreachable
    L-->>Q: Message.TunnelOpen
    Q->>S: bytes of the request, spliced through the tunnel
    S-->>Q: bytes of the response, spliced back
  end
```

## Handoff and live state
- A change is sent within a second while two devices are connected. Now-playing travels as a live message.
- A device that opens with nothing playing takes up the item and queue a peer played in the last 6 hours, paused at the peer's position. Pressing play there pauses the other device, which shows "Playing on <device>".

How now-playing reaches a peer, what a device that opens takes up, and how play on one device pauses the other.

```mermaid
sequenceDiagram
  participant B as Device B<br/>plays an item
  participant A as Device A<br/>opens with nothing playing
  B->>A: Message.Now with a RemotePlayback, live while connected
  B->>B: HandoffPref handoff.last, the last playback, synced and stored
  Note over A: Handoff.takeUp: the newest peer playback within HANDOFF_WINDOW_MILLIS (6 hours),<br/>live or stored, only while the Handoff type is on and sync is not paused
  A->>A: PlayerController.prepare, paused at the peer's position
  A-->>A: HandoffEvent.Prepared
  A->>B: Message.Now with playing true, after the user presses play
  Note over B: SyncService pauseRequests counts the peer that started playing.<br/>While B loads an item, a peer already playing, or gone on to its next item, does not count,<br/>unless it looks like a start: an item of unknown length, the next part of a work,<br/>a rebuffer or a seek on Android
  B->>B: PlayerController.setPlaying(false), while B plays or loads an item to play
  B-->>B: HandoffEvent.PlayingElsewhere, shown as Playing on the device name
```

## History by device
- Every watch session and history row records `deviceId` and `deviceName`, from `ThisDevice` (`sync/ThisDevice.kt`, in Koin). History and Stats show a chip row: All, This device, each paired device, removed devices that still have entries, and "Earlier (unknown device)" when some rows have none. The row shows only when more than one device is involved.
- An item appears under every device that watched it; a history row keeps the device that wrote it last. Stats count each session under its own device. A removed device keeps its entries and chip, labelled with the name on its newest row.

## Decisions
- [Device sync](adr/0007-device-sync.md) explains the peer-to-peer design, trust and the sync log.
- [Backup](adr/0008-backup.md) covers the backup file, which sync does not use.
