# 0039: History and stats remember the device

Status: accepted, 2026-11-22. Amends [0028](0028-device-sync.md). Issue #85.

## Context
Sync (ADR 0028) merges every device's history and watch sessions into one list, so History and Stats can no longer tell what was watched on the phone from what was watched on the desktop. Users want to see each device on its own, and the whole group together.

## Decision
- **Every watch session and history row records its device**: `deviceId` (this device's sync id, the fingerprint of its key) and `deviceName` (its name at the time). The id exists with sync off too: the key is made on first use. Marking an item watched by hand also records this device.
- **The columns travel with the rows**, under the existing "History and progress" type (ADR 0031). No new table, no new type.
- **Database 24** adds both columns as nullable (an auto-migration); existing rows get none. **Backups** carry them as optional fields, so an older backup restores with no device and a newer one restores on an older-format reader without them.
- **Filters.** History and Stats get one chip row: All, This device, then each paired device by name, then removed devices that still have entries, then "Earlier (unknown device)" when some rows have no device. The row shows only when there is more than one device to show; the unknown chip is not a device.
- **An item is under every device that watched it.** A history row is one per item and keeps the device that wrote it last, so an item also counts for each device that has a watch session of it. Stats count each session under its own device.
- **Rows without a device** count in All and under "Earlier (unknown device)", never under a device.
- **A removed device keeps its entries and its chip** while it has any, labelled with the name on its newest row. A paired device's chip uses its current name.

## Alternatives
- **A history row per device.** History, the watched marks and resume points all read one row per item; splitting it would touch every reader for a filter.
- **A synced table of device names.** It needs upkeep on every pairing, rename and removal; the name on each row already survives removal.
- **Guessing the device of old rows.** Nothing in them says where they were watched.

## Consequences
- A short play (under the 10 s a session needs) on a second device moves the history row to that device; the first device keeps the item only through its sessions, if it has any.
- Rows written before this version, and every row of a backup made before it, stay under "Earlier (unknown device)".
- A renamed device that was removed keeps the name its rows were written with.
