# Watch together

A watch session connects people following the same media. The creating device listens for guests and routes session control frames. Each participant loads the media on their own device.

## Using a session

1. Open a video or live stream, music track, comic chapter or book. Choose **Watch together** from its overflow menu. The invite sheet shows a QR code, a copyable link and the expiry time. Choose **New invite** for each additional guest.
2. On another device, open **Settings > Devices, sync & backup > Join a watch session**. Paste or type the invite link, or scan the QR code on Android and iOS, which can also open an invite from another app. Confirm the named host before connecting.
3. Compare the six-digit code on both devices. The guest confirms that the codes match and the device that created the session accepts the request. The app then opens the session item. Everyone needs access to it on their own device. For an imported book, each reader needs to import the same file.
4. Open the participants sheet from the session chip in the player or reader. It shows each person's readiness (`Loading`, `Ready`, `Buffering`, `Paused` or `Failed` with a reason) and marks the current host. When playback is held, the chip names a participant who is loading, buffering or paused.
5. The host can open a guest's menu to change their permissions, make them host or remove them. **Only I control playback** clears guest permissions. A guest can choose **Request control**. The host sees the request next to the guest's name and can grant playback control, make them host or decline from that guest's menu.
6. Guests can leave from the sheet. The device that created the session can make new invites and end the session for everyone. The app asks for confirmation before ending the session on that device, including after it has handed over the host role. When the session ends, the current screen stays open.

## Playback

Every device, the host included, drives its player from the session state and sends play, pause, seek and speed as commands. Each device corrects its own drift against the shared position; [the player doc](player.md#watch-together) gives the thresholds and what stays local.

Each participant reports its readiness (`Loading`, `Ready`, `Buffering`, `Failed` with a reason, or `Paused` under the guest-pause mode). A new item or a play after a pause waits until every participant that can still become ready is ready; the chip shows **Waiting for <name>**, and the participants sheet lists each readiness. A failed participant waits for the next item and does not hold playback.

Once everyone is ready, playback starts or resumes after a 3, 2, 1 countdown. The host stores the countdown end as a timestamp on the shared session clock, so every device ends the countdown and starts together without a frame per second. Seeking during the countdown changes the starting position; pausing cancels it.

The host can choose **Start now** to leave participants who are not ready behind and arm the countdown at once. The host's state records those bypassed participants; they stay in the session and catch up through the normal position correction when they load or resume. Each bypass clears when that participant becomes ready or fails; all bypasses clear when the item changes or the host pauses.

When the host turns on **pause makes only me not ready**, a guest's Pause command marks that guest `Paused` instead of pausing everyone. The host decides whether to wait for them or choose **Start now**. The guest stays locally paused, even after the host goes on, until the guest presses play again; resuming reports them ready and catches them up. With the option off, a permitted guest's Pause pauses the whole session as before.

A guest's command goes to the creator, which decides and publishes the state every device follows. The host's own commands skip the frame: `SessionHost.command` applies them locally, and a refusal returns to the caller instead of arriving as `s-reject`.

```mermaid
sequenceDiagram
    participant S as Guest (SessionGuest)
    participant C as Creator (SessionHost)
    participant A as Every device
    S->>C: Command Play, Pause, Seek, SeekLive, Speed, Open, Page, AddToQueue, SuggestToQueue or PlayEntry in an s-command frame (SessionMessage.Propose)
    Note over C: The host applies its own live SetLive locally; a guest cannot send it
    C->>C: SessionState.apply checks the sender GuestPermissions and orders the command
    alt rejected
        C-->>S: s-reject with RejectReason and revision
    else applied
        C->>A: s-state with the new SessionState revision
        A->>A: WatchPlayback corrects drift every 500 ms
    end
```

## Live streams

A live item (`ContentType.LIVE`, or a video or music stream the source marks live) syncs by distance behind the live edge, not by an absolute media timestamp. The host announces live mode once its engine reports a live edge and can play the item, with its distance behind the local live edge and its seekable window (`Command.SetLive`). While playback advances, that distance stays constant because position and live edge move together. While paused, stalled or counting down, the edge keeps moving and the distance grows with real time. The session snapshot carries the distance at its anchor; guests project it with the shared clock.

Seeking a live item sends `Command.SeekLive(distanceMillis)` instead of an absolute position; `distanceMillis = 0` goes to the live edge on every device. The host clamps the distance to its seekable window and rejects negative distances, absolute seeks and speed changes for live items. A guest with playback permission can seek or go live; the host applies the same command and broadcasts the new distance. A live item whose engine reports no live edge stays on the absolute position path without announcing live mode.

Each device computes its target from its own live edge: `target = durationMillis - distance`, clamped to its own `seekableStartMillis`. Drift correction uses the same thresholds as on-demand playback. A host or guest whose live window cannot reach the host's distance within a 250 ms tolerance reports `SessionMessage.LiveStatus(reachable = false)`; the host stores `liveLimited` on that participant, and the chip and participant list say that its live position cannot be reached. Best effort still plays at the oldest reachable point in its window. Live chat and reactions stay local and never travel in session frames.

## Shared session queue

Every session has its own queue, separate from each participant's personal queue; opening a session item keeps that personal queue untouched. Entries travel as media references only (`WireItem` metadata: source, item id, type and title); each device resolves and opens them with its own extensions, files and history. A mixed queue can hold videos, music, live items, comic chapters and book entries; a new current entry opens in the player or the reader through the normal item routing.

- Opening an item (`Command.Open`, including an item not yet in the queue) selects its existing entry or inserts one right after the current entry, recording who added it. Authorized guests can open items directly with the item-change permission.
- The host or a guest with the add-to-queue permission adds directly (`Command.AddToQueue`). Other guests suggest (`Command.SuggestToQueue`); the host accepts or rejects (`Command.ResolveSuggestion`). An accepted suggestion becomes a queue entry with its proposer as added-by.
- The host can reorder or shuffle (`Command.SetQueueOrder` with the full permutation), remove a queued entry other than the current item, play an entry (`Command.PlayEntry`, or by a guest with item-change permission), and set repeat and autoplay. Repeat is off, item or queue; autoplay chooses whether the host advances to the next queued entry when one ends. On item end the host either replays the current entry for repeat-item, advances when autoplay is on (wrapping for repeat-queue), or stops. Previous and Next on the host walk the shared queue, not the personal queue.
- Each device probes every queue entry and suggestion with its own libraries and extensions without playing it: `StreamRepository.resolveMedia` for video, music and live items (a torrent is only looked up in this device's list, so nothing is asked of its people), `SeriesRepository.chapterPages` for comics, `LocalBookRepository.open` or `StreamRepository.bookContent` for books. It reports only a load failure or loadable through `SessionMessage.ProbeResult`; no content, stream URL or personal data is sent. Probes update the entry's per-participant availability and the UI shows who added an entry and whether everyone can load it, naming who cannot.
- The queue sheet opens from the participants sheet on the session chip. The item menu offers Add to watch queue for participants with the permission, or Suggest to watch queue otherwise. Changes to the queue never write `QueueRepository` or the device's personal queue.

## Session authority

The creating device validates commands against the sender's authenticated session identity and orders local and remote commands together. The session snapshot records the creator, the current host and any per-guest permissions. Opening a video, track, comic chapter or book in the session requires item-change permission, including when turning a page into another chapter. In-place page turns use playback permission.

The host can grant playback and seeking, adding to the session queue, and changing the current item independently. On transfer, the outgoing host loses host privileges immediately and falls back to their guest permissions. The creator keeps the connections and session clock, and continues to route commands with the new permissions. If the delegated host leaves, the role returns to the creator.

The role moves between the creator and a delegate as follows.

```mermaid
stateDiagram-v2
    state "Creator is host, hostId equals creatorId" as CreatorHost
    state "Delegate is host" as DelegateHost
    [*] --> CreatorHost
    CreatorHost --> DelegateHost: TransferHost or ResolveControlRequest with TRANSFER_HOST
    DelegateHost --> DelegateHost: TransferHost to another guest
    DelegateHost --> CreatorHost: TransferHost to the creator
    DelegateHost --> CreatorHost: delegate leaves, SessionState.left
```

## Invites and reach

- The creator listens on its own TCP port, 47111 by default, or a free port if it is busy. A `tyba://watch` invite carries the creator's name, the SHA-256 fingerprint of its session public key, a random 128-bit token, an expiry and the creator's LAN and VPN addresses with that port.
- An invite works over a direct LAN route or a reachable VPN address, including a Tailscale MagicDNS name supplied as an invite address. There is no relay, NAT traversal or watch session discovery service. Device sync's network policy has no effect on watch sessions.
- Each invite expires after 10 minutes on the host's clock. A host can issue several invites. The first connection presenting a token uses it up, including if the host declines or the join fails later.

## Admission and transport

The first diagram covers the invite and the connection up to the hellos.

```mermaid
sequenceDiagram
    participant H as Creator (WatchHost)
    participant G as Guest (WatchGuest)
    H->>H: invite() makes a WatchInvite with fingerprint, 128-bit token, expiry after 10 minutes, addresses and port 47111
    H-->>G: tyba://watch link or QR code
    loop each address in WatchInvite.addresses
        G->>H: TCP connect with a 5 s limit
        G->>H: mutual TLS 1.3 handshake
        Note over G: watchFingerprint of the host key must equal the invite fingerprint, otherwise this address is closed and the next one is tried
    end
    Note over G: the loop stops at the first address that passes, and WRONG_HOST ends the join only if none passed and one had a wrong key
    G->>H: w-hello with protocol, name and token
    alt guest protocol below MIN_WATCH_PROTOCOL
        H-->>G: w-bye version
    else token unknown, used or expired
        H-->>G: w-bye invite
    else maxGuests reached
        H-->>G: w-bye full
    else accepted so far
        H->>G: w-hello with protocol and name
    end
    Note over G: a host hello below MIN_WATCH_PROTOCOL makes the guest send w-bye version
```

The second diagram covers the code comparison and admission. The whole exchange, from the first dial to `w-admitted`, has the two-minute deadline (`WatchTimeouts.handshakeMillis`): when it expires the connection closes with the `TIMEOUT` end.

```mermaid
sequenceDiagram
    participant G as Guest (WatchGuest)
    participant H as Creator (WatchHost)
    participant X as Creator (SessionHost)
    G->>H: w-commit with the hash of the guest nonce
    H->>G: w-nonce with the host nonce
    G->>H: w-reveal with the guest nonce
    Note over H: a reveal that does not match the commit ends with w-bye mismatch
    Note over G,H: both derive the same 6-digit code from both certificates and both nonces
    H->>H: JoinRequest with id, name and code appears in WatchHost.requests
    G->>G: JoinState.Compare shows the code
    par each side answers when its own answer is known
        G->>H: w-confirm with accepted
    and
        H->>G: w-confirm with accepted after WatchHost.accept
    end
    Note over G,H: a refusal is a w-confirm with accepted false, and both ends then finish with DECLINED or MISMATCH
    H->>G: w-admitted with hostId and hostName
    H->>X: HostEvent.Joined
    X->>X: adds the guest to SessionState.participants
```

- Each side generates a temporary EC P-256 key and self-signed certificate. The guest tries the invite's addresses with a five-second connection limit per address and checks the host's public key against the invite after mutual TLS 1.3.
- The peers exchange watch hellos with their protocol versions. The host can reply directly with a refusal for an unsupported guest version, an invalid token or a full session. The guest commits to a random nonce before the host sends its own. The guest then reveals its nonce, and both devices derive the same six-digit code from the certificates and nonces.
- The creator sees the guest's name and code and decides whether to admit them. The guest confirms that the codes match. Both answers must be positive. The handshake has a two-minute deadline, and the listener limits concurrent unadmitted connections per address and overall.
- A frame is a four-byte length followed by one JSON object. The payload limit is 16 KiB before admission and 256 KiB after. The transport handles `w-` frames and hands `s-` frames to the session after admission. Other types are ignored after admission, except that any device sync message type immediately closes the connection at any stage. The host and each guest can queue up to 64 received session frames. When the queue fills, the connection supplying another frame closes.
- Only session control information travels, such as the media reference, position, play state, readiness and timing. Media, files, history and library data stay on their devices. Session identities and invites stay in memory and never become [device sync](sync.md) members.

The next diagram shows what stays off the connection.

```mermaid
flowchart LR
    Local["Stays on each device<br/>media, files, history, library data"]
    Session["SessionState<br/>item as WireItem, play state,<br/>positionMillis, speed, readiness"]
    Wire["Watch connection<br/>w- and s- frames"]
    Invite["Session identity and invite"]
    Sync["Device sync members"]
    Session -->|"s-state"| Wire
    Local -. "never sent" .-> Wire
    Invite -. "never becomes" .-> Sync
```

## Lifetime

- Both ends send a keep-alive every 15 seconds and drop a connection after 45 seconds without a read. The host can remove a guest without ending the session.
- The listener closes when the creator ends the session, quits the app or goes 30 minutes without an admitted guest. On desktop, quitting on the creating device prompts for confirmation. Ending the session tells connected guests that it has ended.
- On Android, a foreground service of type `connectedDevice` runs while a session is active, including during join. Its notification's **Leave** action opens the confirmation in the app on the creator and leaves directly on a guest device. Sessions expire with the process and do not restart.

The session lifetime, on the creating device, follows these states.

```mermaid
stateDiagram-v2
    state "Listening with no guest" as Listening
    state "Active with admitted guests" as Active
    [*] --> Listening: WatchHost.open
    Listening --> Active: guest admitted
    Active --> Active: ping every 15 s
    Active --> Listening: last guest leaves, is removed or sends nothing for 45 s
    Listening --> Ended: 30 minutes without a guest, IDLE_TIMEOUT_MILLIS
    Active --> Ended: creator ends the session or quits
    Listening --> Ended: creator ends the session or quits
    Ended --> [*]
```

## Decisions

- [0020: Watch together sessions are ephemeral, outside the sync group, and carry no content](adr/0020-watch-together-sessions.md)
