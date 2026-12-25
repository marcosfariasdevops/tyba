# 0029: Telegram channels are a built-in, read-only source with the person's own API key

Status: accepted

## Context
Telegram channels carry videos, audio, comics and books. A channel is a content source, which [ADR 0003](0003-extensions-are-sandboxed-scripts.md) makes an extension, but an extension reaches only allowed web hosts, and Telegram speaks its own protocol. A Telegram session also opens the whole account, which no extension should hold. It is a third-party service with an account ([ADR 0005](0005-opt-in-integrations.md)), and its library opens its own connections ([ADR 0009](0009-one-app-network.md)).

## Decision
- A built-in client, off by default. With no account connected its library does not start and nothing is sent.
- The app talks to a Telegram layer in its own terms: account, channel, message, file, range, sponsored message. Only the adapter imports the library ([ADR 0027](0027-outside-tools-behind-adapters.md)).
- Each person registers their own `api_id` and `api_hash` with Telegram and enters them once per device. The project ships none.
- The key is a sealed secret ([ADR 0023](0023-secrets-sealed-at-rest.md)): never synced, and in a backup only when it is encrypted. The session never leaves the device.
- Read-only: the app never sends, joins, leaves, deletes or marks as read. Reporting that a sponsored message was seen or clicked is the exception.
- Only the channels the person picks are listed, fetched or stored. One account, and channels only.
- Telegram's sponsored messages are shown, inside videos too, and no setting hides them.
- With a proxy, DNS-over-HTTPS or the tunnel on, the client connects only through SOCKS5.
- Nothing from a channel goes to an AI feature.

The specification is in [docs/telegram.md](../telegram.md).

## Alternatives
- **An extension:** it would need raw connections and the account's session.
- **One key for the project:** easier to start with, but anyone can extract it, and one person's abuse could cut everyone off.
- **Reading public channels from the web preview:** no large files or private channels, and it is scraping.
- **A bot:** it sees only channels that add it.

## Consequences
- Telegram's form for a key can fail without a reason, so the app has a guide.
- Telegram's terms neither forbid nor name one key per person, or a client that only reads.
- A breach notice goes to the person who owns the key, not to the project, so the terms are tested, not only documented.
- Telegram watches accounts in unofficial apps, and the app says so before sign-in.
- Not marking messages as read could be taken for a "ghost mode", which the terms forbid. A channel shows its read state only to its reader, so the risk is accepted.
- The native library adds several megabytes to each package.
