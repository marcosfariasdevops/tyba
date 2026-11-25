# 0086: Encrypted backups, and secrets only in one

Status: accepted, 2026-11-25. Issue #171. Amends [0085](0085-backup-sections-and-merge.md): the extension store leaves Extensions for Secrets.

## Context
A backup file leaves the device: it is copied to a cloud folder, a USB stick, a chat. Until now it held no password at all, so the proxy login, the app lock and any token an extension keeps were lost on a new device. Writing them into a plain file would hand them to anyone who finds it.

## Decision
- **A backup may have a password.** The file is then `TYBA-ENC`, a container version, the KDF id and its cost, a salt and a nonce, followed by AES-256-GCM over the same gzip payload a plain backup holds. The header is the GCM associated data, so a changed byte anywhere fails like a wrong password.
- **Argon2id derives the key**, at RFC 9106's second recommended cost (3 passes, 64 MiB, 4 lanes), from BouncyCastle, which the app already ships. The cost is stored in each file, so it can rise later without breaking old files. A restore refuses a header asking for more than 10 passes, 256 MiB or 16 lanes, before it derives anything.
- **The password has at least 8 characters**, and the user types it twice. It is never stored.
- **A new section, Secrets**, unticked to start, and its checkbox is off until a password is set:
  - the proxy username and password, with the proxy address they belong to;
  - the app lock: on or off, the timeout, the kind, the hashed PIN or password and the hashed recovery code (not the failed tries or the wait);
  - the extension store, all of it. The extension API has no way to mark a value secret, and extensions keep tokens and cookies there, so it counts as secret as a whole.
- **Restore** asks for the password when the file starts with `TYBA-ENC`. A wrong one is `BackupRejected`, and nothing is written. A file that is not encrypted never restores Secrets, even if it says it holds them.
- **Restoring Secrets**, merge or replace: the backup's values win for the keys it holds; other keys stay, so a restore never turns the lock off or drops a login. The proxy login is written only when this device's proxy, after the restore, is the address it was made for, so it is never sent to another proxy. A restored lock secret starts with no failed tries. Store values wait for their extension to be installed, as before (ADR 0085).
- **Auto-backups never carry Secrets and are never encrypted.** Encrypting them would need the password on the device, next to the file it protects.

## Alternatives
- **PBKDF2-SHA256** (the lock already uses it, at 600 000 rounds). It is in every JDK, but it is not memory-hard, so a GPU tries passwords far faster than against Argon2id. Argon2id costs no new dependency here.
- **Secrets in a plain backup behind a warning.** A warning does not travel with the file.
- **Encrypt only the Secrets inside a plain file.** The rest of a library (history, subscriptions) is private too, and one format is simpler to get right.
- **Store the password for auto-backups.** Anyone who can read the auto-backup folder on this device can usually read the app's data as well, so the encryption would protect little; and the password would be one more secret to back up.
- **Keep the extension store in Extensions.** It holds login tokens; it would leave the device in every plain backup.

## Consequences
- A forgotten password loses the file; there is no recovery.
- A plain backup no longer restores extension logins; the user signs in again, or makes an encrypted backup with Secrets.
- A backup made with Secrets on one device sets that device's PIN on the other.
