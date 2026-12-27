# 0008: Backups are sectioned, merge by default and encrypt their secrets

Status: accepted

## Context
A backup file leaves the device: a cloud folder, a USB stick, a chat. Users want to move only some data, to restore without wiping newer work, and to carry logins to a new device without exposing them. What the file holds and how it restores is in [docs/backup.md](../backup.md).

## Decision
- The file is sectioned, and a section the user unticks or the file lacks is never touched.
- One module per table owns its wire shape, export and restore; adding a table is one entry plus a test that round-trips it.
- Only the current format version is read; anything else is rejected before a write.
- Restore merges by default, with a per-table rule; replace is explicit.
- Extensions are reinstalled from a trusted repo with the signature checked, never copied. A backup is untrusted input.
- The tables pass through one at a time, and long ones a chunk of rows at a time, both ways; a restore reads the file twice, to check all of it and then to write.
- Secrets travel only in a password-encrypted backup. Auto-backups are plain and carry none.

## Alternatives
- **Merge by newest time everywhere:** groups, playlists and bookmarks have no update time.
- **Backup wins on a name match:** a restore would undo local edits.
- **Copy extension code:** trust comes from the repo's signature.
- **PBKDF2:** not memory-hard.
- **Secrets in a plain file behind a warning,** or **only the Secrets encrypted:** the warning does not travel, and the rest of a library is private too.
- **A stored password for auto-backups:** it would sit next to the file it protects.
- **The whole library as one value:** it is shorter, and a large library ran out of memory in every backup.
- **Writing while the file is checked:** it saves the second read, but a transaction would be open on a file not yet known to be good.
- **A generic table copy from the Room schema:** merge rules differ per table and some tables travel inside others.

## Consequences
- A forgotten password loses the file, and a plain backup does not restore extension logins.
- Backups made with an older format must be remade.
- Two same-named groups or playlists in one file both match the same local one.
- A backup made with Secrets sets that device's PIN on the other.
- Restoring the same file twice with merge changes nothing the second time.
