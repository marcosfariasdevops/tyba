# 0031: Each device picks what it syncs, and can pause

Status: accepted, 2026-11-21. Amends [0028](0028-device-sync.md). Issue #53. Amended by [0113](0113-sync-log-follows-the-tables.md): a type off longer than the tombstone lifetime is re-pulled without trusting the local copy.

## Context
ADR 0028 syncs everything between every member of the group. In use, some devices should keep part of their data to themselves: a shared tablet that should not get the watch history, a work desktop that should not take up what the phone plays, a phone on a slow link that does not want the feed cache. Sometimes sync should stop for a while without leaving the group. The device list also says little: whether a peer is caught up, what is still to come, or how big the log has grown.

## Decision

### Switches, per device
- **Pause sync** stops every exchange on this device: it sends no change and no now-playing, and applies none. It stays connected, so the status still shows its peers. Unpausing goes on from the stored cursors; nothing is lost.
- **One switch per data type**, each covering whole tables:
  - settings (synced keys);
  - subscriptions and groups, with media links (ADR 0071);
  - playlists and bookmarks, with folders and exclusions;
  - history and progress, with watch sessions;
  - the queue;
  - extensions: repos, extensions and grants;
  - the feed cache: feed items, channel cache, item categories;
  - **Handoff**: the now-playing message and handoff (taking up a peer's item, pausing when a peer plays). It has no tables.
- The switches are `device.` settings: they never travel, so each device decides for itself. All are on by default. The group list (`sync_devices`) always syncs unless paused.
- **Off means neither way.** A type that is off is not sent from this device and not applied here. The receiving side says which tables it takes in its pull, and the sender sends only the tables both sides have on; the receiver also drops any other table it gets. Handoff off sends no now-playing, ignores the peers' and the stored last playback, and does not write it.
- Local changes made while a type is off are still logged by the triggers, as before.

### Switching a type back on
Cursors moved on while the type was off, so a delta would miss what happened meanwhile. Turning a type back on therefore:
- **re-pulls its tables in full** from every member: the next pull to each peer asks for those tables from `seq` 0, and the peer is cleared only once that batch is applied and stored;
- **sends this device's changes again**: its log entries of those tables get new `seq` numbers past the newest, keeping their timestamps, so every peer's cursor reaches them.

Last writer wins still decides every row: the timestamps do not change, only the numbering. A row edited on both sides while the type was off keeps the later edit on both.

Changing a switch ends the current connections, which redial at once with the new choice. **Sync now** does the same on demand.

### Status
Settings › Devices shows, per peer: online or last seen, last successful sync, changes still to send and to receive, and a progress bar while it catches up; this device's switches with the row count of each type; the size of the sync log; and Sync now. Core exposes it as one flow.

### Protocol
The pull carries the tables the receiver takes and those it wants in full; a page of changes says how many follow. The protocol number goes to 2, so a device on protocol 1 is asked to update instead of syncing tables the other side turned off.

## Alternatives
- **Switches per peer.** More control than anyone asked for, and the matrix gets confusing past two devices. Per device covers the cases above.
- **Synced switches.** One choice for the whole group misses the point: the tablet and the desktop want different things.
- **Resetting the whole cursor when a type comes back.** Simple, but it sends the feed cache and everything else again for one switch.
- **Filtering only on the receiver.** The sender would still send what the receiver throws away, and cursors would skip it the same way.

## Consequences
- A change travels through a device only for the types that device syncs: if C reaches A only through B and B has history off, A gets C's history only when A and C meet.
- Turning a large type back on sends it again in full, a few MB for a big feed cache.
- A peer on protocol 1 does not sync with one on protocol 2 until it is updated.
- Pause keeps the device on the network and announcing itself; turn sync off to leave the network.
