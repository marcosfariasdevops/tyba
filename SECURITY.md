# Security

Tyba runs third-party extension code, installs extensions from signed repos, syncs a library between devices with no server, relays traffic for a paired device, lets people follow the same media together and keeps secrets (passwords, tokens) in its settings, sealed with a key from the platform's secret store where there is one ([docs/network.md](docs/network.md#secrets-at-rest)), and in encrypted backups. A flaw in any of these can expose a user's data or their network, so please report one privately.

## Reporting a vulnerability

Use GitHub's [private vulnerability reporting](https://github.com/marcosfariasdevops/tyba/security/advisories/new) (the repository's Security tab, "Report a vulnerability"). Do not open a public issue or pull request for it.

Say what an attacker can do, on which version and platform, and how to reproduce it. The fix and the advisory are published together, and you are credited unless you ask not to be. Expect an answer within a week; this is a one-person project, so a fix takes as long as its size asks for, and the advisory says when one is out.

These are in scope:
- extension trust ([ADR 0004](docs/adr/0004-extension-trust.md)): installing or updating an extension whose signature does not match its repo's key, or a repo the user did not trust, including through a restored backup;
- the extension sandbox ([ADR 0003](docs/adr/0003-extensions-are-sandboxed-scripts.md)): extension code reaching files, the network beyond its own and user-granted domains ([ADR 0004](docs/adr/0004-extension-trust.md)), addresses on the local network, the system URL handler or the player with a URL it should not;
- device sync, pairing and the stream relay ([ADR 0007](docs/adr/0007-device-sync.md), [docs/sync.md](docs/sync.md)): a device that is not paired reading or changing the library, or using another device as a proxy;
- watch together ([ADR 0020](docs/adr/0020-watch-together-sessions.md)): a session guest reading or changing the library, reaching device sync or the stream relay, or making a device fetch or send content; an invite that works twice or after it expired;
- secrets and backups ([ADR 0008](docs/adr/0008-backup.md)): a secret leaving the device outside an encrypted backup, or a backup decrypting without its password;
- secrets at rest ([ADR 0023](docs/adr/0023-secrets-sealed-at-rest.md)): on a platform with a secret store, a secret setting written to `tyba.db` or its WAL in plain text, a sealed value opening under another key, or a sealed value rewritten in plain text.
- the network settings ([ADR 0009](docs/adr/0009-one-app-network.md)): a request that skips the configured proxy or DNS-over-HTTPS;
- the release: a package that does not match what the release pipeline built, or a weakness in how the Android package is signed.

A flaw in an extension of the official repo goes to [tyba-official-extensions](https://github.com/marcosfariasdevops/tyba-official-extensions/security), one in another repo's extension to that repo's author, and one in a site an extension reads to that site.

## Supported versions

The project is in alpha. Only the latest release gets security fixes.
