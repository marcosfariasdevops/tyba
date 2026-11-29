# 0121: Server, text and secret settings

Status: accepted, 2026-11-27. Issue #323. Extends [0005](0005-user-granted-domains.md) and [0086](0086-encrypted-backups-and-secrets.md).

## Context
Extensions for self-hosted servers (Jellyfin, Plex, Subsonic, OPDS) need the server's address and a login. Manifest settings only offer `choice`, `toggle` and `region`. A user grant (ADR 0005) holds a bare host: it drops the scheme and the port, which a LAN server such as `http://192.168.1.10:8096` needs, and it refuses IPv6 literals and single-label names such as `nas`.

## Decision
- **Three new setting types** (extension API 1.33.0). A host that does not know a type skips it, as before.
  - `server`: an http(s) URL with an optional port and path. Only a manifest with `userDomains: true` may declare one. A `server` has no manifest `default`: only a value the user saved grants its host, like a user grant, and removing it drops that grant. Here the host may also be an IPv4 or IPv6 literal or a single-label LAN name, matched exactly, never as a parent domain. `settings.get` returns the normalised URL.
  - `text`: one plain line, such as a user name.
  - `secret`: masked input. Its value goes in the Secrets backup section (only in encrypted backups, ADR 0086), never in logs, crash reports or plain backups.
- **`settings.get` reads all three**; an extension never writes them. An extension that trades a password for a token keeps the token in `store`, which is already secret as a whole (ADR 0086).
- **Cleartext warning.** The settings screen warns when a `secret` would be sent to an `http` server whose host is not on a private network (RFC 1918, `fc00::/7`, link-local, loopback, `.local` or a single label).
- The harness takes settings as `--setting=key=value` for `record` and `replay`; `record` replaces every `secret` value in the saved requests with `{{secret:<key>}}` and leaves it out of the saved settings; `replay` is given the value the same way and fails on a placeholder it has no value for. Only the literal value and its URL encodings are replaced, in the requests, the arguments and the output; a derived form (a base64 `Basic` header, a Subsonic token hash) is saved as it is, so a recording made with a real secret is read before it is committed. A value `@env:NAME` reads the environment variable `NAME`, so a secret need not appear in a process list or shell history.

## Alternatives
- **Grants keep scheme and port.** Changes the meaning of every stored grant, and the extension would still need a login field.
- **A sign-in screen per extension** (device code, OAuth). Better for Plex (plex.tv's PIN link) and later for others, but it is a larger host feature; it gets its own ADR. A `secret` setting covers a password or a pasted token now.
- **Let extensions read the password from `store`.** The user can't type into `store`.

## Consequences
- One server per extension for now: a second Jellyfin server needs a second copy of the setting, which manifests can't express. A list of servers is a later change.
- A user who restores a plain backup on a new device types the password again.
