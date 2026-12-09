# 0102: Device sync spares the battery

Status: accepted, 2026-11-26. Amends [0028](0028-device-sync.md) and [0038](0038-android-reachable.md). Issue #226.

## Context
Sync keeps sockets open, pings every 30 s, redials absent members and holds Wi-Fi and multicast locks. On a phone this drains the battery, most of all when a member is off, the network is metered or the app sits in a pocket. Several devices also refresh the same feed at the same time.

## Decision
- **Dial backoff:** per member, 15 s doubling to 15 min after failed dials. It resets on a network change, a new mDNS find of that member, a member-list change, and Sync now.
- **Idle:** the app is off screen and nothing is playing. Pings go every 4 min instead of 30 s. Each side sends `pace` with its interval, and the other waits twice that plus 30 s before it gives up (protocol 4). Local changes go out every 2 min, or at once on becoming active. The desktop never idles.
- **Reachable service:** no Wi-Fi lock (it does nothing in the background on Android 10+, the minimum). The multicast lock is held for 60 s after start and after each network change. Manual and last addresses keep dialing working.
- **Network policy** (`device.sync.network`, Android only in the UI): Automatic (the default: unmetered networks; over a VPN only members with a manual address are dialed), Only these Wi-Fi networks (a list of names, "Also over VPN" on by default; reading the name needs the location permission, asked only when this choice is picked), Always (as before). Outside the policy, sync stops: no socket, no mDNS, no locks. The reachable service stays with a "Paused" notification so it can resume.
- **Battery saver** pauses sync unless the app is on screen.
- **Coordinated refresh:** a synced one-row `refresh_lease` (device, started, until, last finished; feed type; database 38). A device starting a round writes it. A background round is skipped while another device's lease is valid. A device on battery skips a background round when the group's last round finished within the background-check interval. A round the user starts always runs.

## Alternatives
- A fixed 10 min read timeout. It is slow to notice a dead peer while the app is active.
- WorkManager-only sync. It has no live sync.
- A leader election. It needs every device online.

## Consequences
- Every device must update together (protocol 4, database 38).
- Changes from an idle phone can arrive up to 2 min late.
- A VPN-only member needs a manual address.

## Amendment (2026-11-28): a short failed session is a failed dial

- A dialed session that ends in a `Bye` or an error within 30 s counts as a failed dial for the backoff; a member whose status shows a version mismatch or "not paired there" is not waited for by a catch-up.

## Amendment (2026-12-09): a restart is no failed dial

- Sync now, and so every switch change, ends each session with `Bye("restart")`. A session that ends in that `Bye`, or that this device restarted, is no failed dial, and the device dials again at once (#541). A device from before it reads the `Bye` as any other and backs off as before.
