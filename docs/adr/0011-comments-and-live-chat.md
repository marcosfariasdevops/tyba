# 0011: Comments and live chat are drawn by the app, fed by optional extension calls

Status: accepted

## Context
Sources offer regular comments, time-synced comments and live chat over a socket. Extensions run one-shot calls in QuickJS and have no sockets. Drawing timed comments as subtitles would differ per engine and platform.

## Decision
- Each kind is an optional extension function; the app fetches, sorts and draws. Regular comments need no capability, the host checks the function exists.
- Timed comments and live chat each have a capability.
- For live chat the app owns the socket and the extension owns the protocol; reconnects and the host allowlist are enforced by the host.
- The sort order is one global synced setting applied by the host, so every source sorts the same way; the source's own order is only a hint.
- Everything is read-only. Tests replay recorded output, with no live socket.
- Contract, modes, limits and scope: [docs/player.md](../player.md).

## Alternatives
- Comments inside `Detail`: every play pays for a page most people never open.
- A separate replies call: the cursor carrying the thread is smaller.
- The extension owns the socket: the sandbox has none.
- Timed comments as subtitles: engine-specific rendering.
- A per-source sort switch: it cannot apply once the host sorts.

## Consequences
- A socket host beyond the extension's own needs the user's approval on update.
- Creator-hearted filtering only sees the pages loaded so far.
- Posting and other write features are out of scope.
