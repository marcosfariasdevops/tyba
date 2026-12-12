# 0020: Watch together sessions are ephemeral, outside the sync group, and carry no content

Status: accepted

## Context
Watch together lets different people follow the same video, comic or book in step. Device sync ([ADR 0007](0007-device-sync.md)) trusts only the user's own devices: pairing joins the whole group, which then receives settings, extensions, history and may use the stream relay. Reusing it for another person would hand all of that over.

## Decision
- A session is ephemeral trust. A guest joins with a one-time invite (a QR code or `tyba://watch` link with the host's certificate fingerprint, its addresses, a single-use token and a short expiry), then both people compare the same 6-digit code as in pairing. Each side uses a key made for the session, not its sync identity; nothing is written to `sync_devices`.
- Sessions use their own protocol and listener, open only while a session is, with their own hello and version. Its message set holds only session messages; a guest can never reach a pull, changes, Handoff, pairing or the relay tunnel.
- No content travels. Devices exchange only the media reference, position, play state, readiness and clock pings. Each participant loads the media from their own extensions or files; one who cannot load an item waits out that item. Media, files, history and library data never pass between people.
- The device that creates the session routes and checks every message (star topology: guests connect to it alone). The host picks the item and the next one, applies skips, decides who may control playback and can end the session. The host role can be handed to a participant, who then decides while connections stay on the creating device; when the creating device leaves, the session ends for everyone.
- Any number of participants, up to the host's cap. No chat or reactions.
- Reach is the local network (mDNS) or a typed or VPN address such as a Tailscale MagicDNS name, as in ADR 0007. No relay or NAT traversal.

## Alternatives
- **Reusing sync pairing:** joins the guest to the whole group, with the library, settings, extensions and relay.
- **A relay or server:** ruled out by the product.
- **A mesh between guests:** every guest must trust every other, and no one place checks commands.
- **The host streaming its media:** sends content between people, costs the host's upload and makes tyba distribute what extensions fetch.

## Consequences
- Every participant needs the item's extension, or the same local file; a guest without it cannot follow that item.
- A guest outside the host's network needs a VPN address to reach it.
- The creating device must stay; its leaving ends the session.
