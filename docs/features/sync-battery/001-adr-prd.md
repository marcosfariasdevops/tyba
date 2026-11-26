---
id: 001.3
title: ADR 0092 Sync on battery, amending 0028 and 0038, and the PRD
wave: 001
depends_on: []
---

## Goal
Refs #226. Record the battery decisions of this batch in a new ADR, link it from the ADRs it amends, and update the PRD's Device sync section.

## Scope
Docs only. Do not touch code.

## Files
- `docs/adr/0092-sync-on-battery.md` (new)
- `docs/adr/0028-device-sync.md`
- `docs/adr/0038-android-reachable.md`
- `docs/PRD.md`

## Steps
Context: read `AGENTS.md`, `docs/features/sync-battery/grill.md`, `docs/adr/0028-device-sync.md`, `docs/adr/0038-android-reachable.md`, `docs/adr/0091-stored-thumbnail-sizes.md` (format), the PRD section "### Device sync". Plain short sentences in the style of the existing ADRs. Commit with `Refs #226`.

1. `0092-sync-on-battery.md`: title `# 0092: Device sync spares the battery`; `Status: accepted, <today>. Amends [0028](0028-device-sync.md) and [0038](0038-android-reachable.md). Issue #226.` Sections Context, Decision, Alternatives, Consequences.
   - Decision bullets:
     - **Dial backoff:** per member, 15 s doubling to 15 min after failed dials. It resets on a network change, a new mDNS find of that member, a member-list change, and Sync now.
     - **Idle:** app off screen and nothing playing. Pings every 4 min instead of 30 s. Each side sends `pace` with its interval, and the other waits twice that plus 30 s before it gives up (protocol 4). Local changes go out every 2 min, or at once on becoming active. The desktop never idles.
     - **Reachable service:** no Wi-Fi lock on Android 10+ (it does nothing in the background); `WIFI_MODE_FULL` before that. The multicast lock is held for 60 s after start and after each network change. Manual and last addresses keep dialing working.
     - **Network policy** (`device.sync.network`, Android only in the UI): Automatic (default: unmetered networks; over a VPN only members with a manual address are dialed), Only these Wi-Fi networks (a list of names, "Also over VPN" on by default; reading the name needs the location permission, asked only when this choice is picked), Always (as before). Outside the policy, sync stops: no socket, no mDNS, no locks. The reachable service stays with a "Paused" notification so it can resume.
     - **Battery saver** pauses sync unless the app is on screen.
     - **Coordinated refresh:** a synced one-row `refresh_lease` (device, started, until, last finished; feed type; database 38). A device starting a round writes it. A background round is skipped while another device's lease is valid. A device on battery skips a background round when the group's last round finished within the background-check interval. A round the user starts always runs.
   - Alternatives: a fixed 10 min read timeout (slow to notice a dead peer while active); WorkManager-only sync (no live sync); a leader election (needs every device online).
   - Consequences: every device must update together (protocol 4, database 38); changes from an idle phone can arrive up to 2 min late; a VPN-only member needs a manual address.
2. `0028-device-sync.md`: append `Amended by [0092](0092-sync-on-battery.md): dial backoff, idle pings and batching, coordinated feed refresh.` to the Status line.
3. `0038-android-reachable.md`: append `Amended by [0092](0092-sync-on-battery.md): lighter locks, network policy and battery saver.` to the Status line.
4. `PRD.md` Device sync: add `[ADR 0092](adr/0092-sync-on-battery.md)` to the ADR line at the top of the section, and a bullet after the reachable bullet summing up: backoff, idle mode, network policy choices with battery saver, and one device refreshing the feed for the group.

## Acceptance
```sh
test -f docs/adr/0092-sync-on-battery.md
grep -q "0092-sync-on-battery" docs/adr/0028-device-sync.md
grep -q "0092-sync-on-battery" docs/adr/0038-android-reachable.md
grep -q "0092-sync-on-battery" docs/PRD.md
```

## Risks
- `0080` and `0088` are already used twice; check `ls docs/adr` again before writing. If 0092 got taken, use the next free number and update every link.
