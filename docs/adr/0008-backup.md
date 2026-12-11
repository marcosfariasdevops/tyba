# 0008: Backups are sectioned, merge by default and encrypt their secrets

Status: accepted

## Context
A backup file leaves the device: a cloud folder, a USB stick, a chat. Users want to move only some data (just playlists), to restore without wiping newer work, and to carry logins to a new device without exposing them. What the file holds and how it restores is in [Backup and restore](../backup.md).

## Decision
- **Sections.** The file lists the sections it holds (Titles, History and progress, Playlists and bookmarks, Extensions, App settings, Personalization, Network, Secrets). A section the user unticks or the file lacks is never touched.
- **One module per table.** `BackupTable` owns its name in the file, section, wire shape, export and restore; `BackupTables.all` lists them in restore order, parents first. `backupSectionOf` routes every settings key to a section. Adding a table is one entry plus its `Tables.kt` row, and `BackupTablesTest.everyTableHasACase` asks for its round trip in merge and replace.
- **Format.** Only the current version is read, an older or newer file is rejected before anything is written. An unknown table is ignored; a known table that does not decode rejects the file.
- **Restore merges by default**, replace is explicit. Rows with an update time keep the newer; rows matched by name, category or built-in take the union of their children; the queue appends; settings take the backup's keys. Own volumes merge by newer update.
- **Subscriptions carry** the upload gap, description and tags, and a missing field keeps the local value.
- **Extensions are reinstalled, never copied**, from a repo the user trusted in the restore preview, with the signature checked as for any install. A backup is untrusted input.
- **Passwords and secrets.** A backup may be encrypted: `TYBA-ENC`, AES-256-GCM over the payload with the header as associated data, key from Argon2id (3 passes, 64 MiB, 4 lanes, cost stored in the file, caps on restore). The password has at least 8 characters and is never stored. Secrets (proxy login, app lock, whole extension store) travel only in an encrypted backup. Auto-backups are plain and carry no Secrets.

## Alternatives
- **Merge by newest time everywhere:** groups, playlists and bookmarks have no update time.
- **Backup wins on a name match:** a restore would undo local edits.
- **Copy extension code:** trust comes from the repo's signature.
- **PBKDF2:** not memory-hard.
- **Secrets in a plain file behind a warning,** or **only the Secrets encrypted:** the warning does not travel, and the rest of a library is private too.
- **A stored password for auto-backups:** it would sit next to the file it protects.
- **A generic table copy from the Room schema:** merge rules differ per table and some tables travel inside others.

## Consequences
- A forgotten password loses the file, and a plain backup does not restore extension logins.
- Backups made with an older format must be remade.
- Two same-named groups or playlists in one file both match the same local one.
- A backup made with Secrets sets that device's PIN on the other.
- Restoring the same file twice with merge changes nothing the second time.
