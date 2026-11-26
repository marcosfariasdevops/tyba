# Grill: sync-battery (#226)

The user delegated the design ("do it however you want"); no grill round was run. Answers below are the user's, the rest are assumptions the planner applies.

## Answers
- Q: Is "Keep this device reachable" on, on the user's phone? A: Yes. The reachable path (SyncKeepAliveService) is the main target.
- Q: Proceed with all four parts and organise issues freely? A: Yes. One umbrella issue #226; plans close parts of it.

## Assumptions
- Network policy has three choices, a `device.` setting (not synced), Android only in the UI (desktop keeps running always):
  - Automatic (default): sync on unmetered networks (NET_CAPABILITY_NOT_METERED), and members that have a manual address are also dialed while a VPN transport is up (Tailscale). On a metered network with no VPN, sync stops.
  - Only these Wi-Fi networks: a list of SSIDs the user adds (an "Add current network" button); reading the SSID needs ACCESS_FINE_LOCATION, asked only when this choice is picked. A VPN still counts as allowed when the user ticks "Also over VPN" (default on).
  - Always: today's behaviour.
  - Off-policy: the sync service is stopped (no socket, no mDNS, no locks), not just idle; it starts again on a network change that fits.
- System battery saver (PowerManager.isPowerSaveMode) pauses sync on Android unless the app is on screen.
- Dial backoff: per member, doubling from 15 s to 15 min after failed dials; reset for all on a network change, a new mDNS find of that member, a member list change, or Sync now/catchUp kick. Pure logic in core, unit-tested with a fake clock.
- Idle: "idle" = app off screen and nothing playing. Ping interval idle 4 min (active 30 s); the read timeout must exceed the idle ping (e.g. 2x + margin) and both ends must agree, so the ping interval is negotiated or the read timeout is set to the largest idle ping; the protocol version (SYNC_PROTOCOL) bumps if the wire changes. Changes are batched while idle (flush every 2 min or on becoming active). Handoff live messages already only flow while playing.
- Reachable service: Wi-Fi lock WIFI_MODE_FULL (or none on API 29+ where it is a no-op for background), multicast lock held for 60 s after start and after each network change, then released; the last address and manual address keep dialing working without mDNS.
- Coordinated refresh: a new synced table (one row per group, last-writer-wins via the existing triggers) or a synced key: (deviceId, startedAt, until). A device starting a round writes the lease; if a valid lease from another device exists, a background round is skipped and a manual pull-to-refresh still runs. Priority: a desktop or a charging device runs background rounds; an Android device on battery skips its background round when the group's last finished round is younger than its interval. Room migration needed. Database version change means peers must update together (ADR 0028 "Versions").
- A new ADR (next free number after 0090) records all of this, amending 0028 and 0038; PRD Device sync section updated.
