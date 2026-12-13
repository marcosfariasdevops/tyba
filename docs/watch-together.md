# Watch together

A watch session connects people following the same media. The creating device listens for guests and routes session control frames. Each participant loads the media on their own device.

## Using a session

1. Open a video, music track, comic chapter or book. Choose **Watch together** from its overflow menu. The invite sheet shows a QR code, a copyable link and the expiry time. Choose **New invite** for each additional guest.
2. On another device, open **Settings > Devices > Join a watch session**. Paste or type the invite link, or scan the QR code on Android. Android can also open an invite from another app. Confirm the named host before connecting.
3. Compare the six-digit code on both devices. The guest confirms that the codes match and the device that created the session accepts the request. The app then opens the session item. Everyone needs access to it on their own device. For an imported book, each reader needs to import the same file.
4. Open the participants sheet from the session chip in the player or reader. It shows each person's readiness and marks the current host. When playback is held, the chip names a participant who is loading or buffering.
5. The host can open a guest's menu to change their permissions, make them host or remove them. **Only I control playback** clears guest permissions. A guest can choose **Request control**. The host sees the request next to the guest's name and can grant playback control, make them host or decline from that guest's menu.
6. Guests can leave from the sheet. The device that created the session can make new invites and end the session for everyone. The app asks for confirmation before ending the session on that device, including after it has handed over the host role. When the session ends, the current screen stays open.

## Playback

Every device, the host included, drives its player from the session state and sends play, pause, seek and speed as commands. Each device corrects its own drift against the shared position; [the player doc](player.md#watch-together) gives the thresholds and what stays local.

## Session authority

The creating device validates commands against the sender's authenticated session identity and orders local and remote commands together. The session snapshot records the creator, the current host and any per-guest permissions. Opening a video, track, comic chapter or book in the session requires item-change permission, including when turning a page into another chapter. In-place page turns use playback permission.

The host can grant playback and seeking and changing the current item independently. The permission to add to the session queue is part of the session state but takes effect only with the shared queue. On transfer, the outgoing host loses host privileges immediately and falls back to their guest permissions. The creator keeps the connections and session clock, and continues to route commands with the new permissions. If the delegated host leaves, the role returns to the creator.

## Invites and reach

- The creator listens on its own TCP port, 47111 by default, or a free port if it is busy. A `tyba://watch` invite carries the creator's name, the SHA-256 fingerprint of its session public key, a random 128-bit token, an expiry and the creator's LAN and VPN addresses with that port.
- An invite works over a direct LAN route or a reachable VPN address, including a Tailscale MagicDNS name supplied as an invite address. There is no relay, NAT traversal or watch session discovery service. Device sync's network policy has no effect on watch sessions.
- Each invite expires after 10 minutes on the host's clock. A host can issue several invites. The first connection presenting a token uses it up, including if the host declines or the join fails later.

## Admission and transport

- Each side generates a temporary EC P-256 key and self-signed certificate. The guest tries the invite's addresses with a five-second connection limit per address and checks the host's public key against the invite after mutual TLS 1.3.
- The peers exchange watch hellos with their protocol versions. The host can reply directly with a refusal for an unsupported guest version, an invalid token or a full session. The guest commits to a random nonce before the host sends its own. The guest then reveals its nonce, and both devices derive the same six-digit code from the certificates and nonces.
- The creator sees the guest's name and code and decides whether to admit them. The guest confirms that the codes match. Both answers must be positive. The handshake has a two-minute deadline, and the listener limits concurrent unadmitted connections per address and overall.
- A frame is a four-byte length followed by one JSON object. The payload limit is 16 KiB before admission and 256 KiB after. The transport handles `w-` frames and hands `s-` frames to the session after admission. Other types are ignored after admission, except that any device sync message type immediately closes the connection at any stage. The host and each guest can queue up to 64 received session frames. When the queue fills, the connection supplying another frame closes.
- Only session control information travels, such as the media reference, position, play state, readiness and timing. Media, files, history and library data stay on their devices. Session identities and invites stay in memory and never become [device sync](sync.md) members.

## Lifetime

- Both ends send a keep-alive every 15 seconds and drop a connection after 45 seconds without a read. The host can remove a guest without ending the session.
- The listener closes when the creator ends the session, quits the app or goes 30 minutes without an admitted guest. On desktop, quitting on the creating device prompts for confirmation. Ending the session tells connected guests that it has ended.
- On Android, a foreground service of type `connectedDevice` runs while a session is active, including during join. Its notification's **Leave** action opens the confirmation in the app on the creator and leaves directly on a guest device. Sessions expire with the process and do not restart.
