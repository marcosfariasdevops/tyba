# Security

Tyba runs third-party extension code, installs extensions from signed repos, syncs a library between devices with no server, relays traffic for a paired device and keeps secrets (passwords, tokens) in its settings and in encrypted backups. A flaw in any of these can expose a user's data or their network, so please report one privately.

## Reporting a vulnerability

Use GitHub's [private vulnerability reporting](https://github.com/marcosfariasdevops/tyba/security/advisories/new) (the repository's Security tab, "Report a vulnerability"). Do not open a public issue or pull request for it.

Say what an attacker can do, on which version and platform, and how to reproduce it. The fix and the advisory are published together, and you are credited unless you ask not to be. Expect an answer within a week; this is a one-person project, so a fix takes as long as its size asks for, and the advisory says when one is out.

These are in scope:
- extension trust ([ADR 0003](docs/adr/0003-extension-trust.md), [ADR 0120](docs/adr/0120-official-extension-repo.md)): installing or updating an extension whose signature does not match its repo's key, or a repo the user did not trust, including through a restored backup ([ADR 0013](docs/adr/0013-restore-repo-trust.md));
- the extension sandbox ([ADR 0002](docs/adr/0002-extension-format.md)): extension code reaching files, the network beyond its own and user-granted domains ([ADR 0005](docs/adr/0005-user-granted-domains.md)), addresses on the local network, the system URL handler or the player with a URL it should not;
- device sync, pairing and the stream relay ([ADR 0028](docs/adr/0028-device-sync.md), [ADR 0030](docs/adr/0030-pairing-qr-and-network-check.md), [ADR 0037](docs/adr/0037-stream-relay.md)): a device that is not paired reading or changing the library, or using another device as a proxy;
- secrets and backups ([ADR 0086](docs/adr/0086-encrypted-backups-and-secrets.md)): a secret leaving the device outside an encrypted backup, or a backup decrypting without its password;
- the network settings ([ADR 0024](docs/adr/0024-proxy-and-dns-over-https.md)): a request that skips the configured proxy or DNS-over-HTTPS;
- the release: a package that does not match what the release pipeline built, or a weakness in how the Android package is signed.

A flaw in an extension of the official repo goes to [tyba-official-extensions](https://github.com/marcosfariasdevops/tyba-official-extensions/security), one in another repo's extension to that repo's author, and one in a site an extension reads to that site.

## Supported versions

The project is in alpha. Only the latest release gets security fixes.
