# 0023: Secret settings are sealed at rest with a key from the platform's secret store

Status: accepted

## Context
Every device secret (tunnel configs and provider account, the proxy login, tracker tokens, extension secrets and WebView cookies, the sync identity key) sat in plain text in the `settings` table of `tyba.db` and its WAL, guarded only by the platform's file isolation. Anyone who copies the data directory, or a backup of it, reads them. Each platform has a secret store that keeps a key out of reach of a file copy: Android Keystore, the Secret Service portal on Linux, Keychain on macOS, DPAPI on Windows.

## Decision
- Secret settings are sealed at rest with AES-256-GCM; the setting's key is the associated data, so a sealed value opens only under its own key. The stored value carries a format version.
- The key lives in the platform's secret store, never in `tyba.db`. One common seam, `SecretVault`, sits below `Pref`, so callers do not change; each app brings its own adapter.
- Which settings are secret is one list (`isSecretKey`), and a test fails a setting named like a credential that is neither on it nor exempted with a reason.
- On the first start with a working store, plain secret rows are sealed and the database is checkpointed and vacuumed, so no old page keeps them; a mark written with the sealing keeps the scrub running at each start until it completes.
- A value that does not open (a reset keyring, data restored on another device) reads as unset; the user signs in or imports again. Never a crash.
- Without a store, secrets stay plain text behind an explicit state the UI can show; a value already sealed is never rewritten in plain text.
- Encrypted backups carry the Secrets section opened, under their own password, and a restore seals it again.
- Details: [docs/network.md](../network.md#secrets-at-rest).

## Alternatives
- **Encrypt the whole database (SQLCipher):** a native dependency on every platform, and the same key question.
- **A key derived from a password the user types at start:** one more secret to forget, and background work could not start before it.
- **Keep the key in a file next to the database:** a copy of the directory takes both.

## Consequences
- A lost store key loses the secrets: the user signs in again; the rest of the library is untouched.
- Until a platform's adapter lands, that platform keeps plain text and says so.
- Hashed lock settings (ADR 0012) are not on the list.
