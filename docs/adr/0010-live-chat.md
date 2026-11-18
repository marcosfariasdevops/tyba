# 0010: Live chat is read-only; the app owns the socket, the extension the protocol

Status: accepted, 2026-11-18. Extends [0002](0002-extension-format.md) and [0005](0005-user-granted-domains.md).

## Context
Read-only live chat for Twitch (anonymous IRC over WebSocket, `wss://irc-ws.chat.twitch.tv`, nick `justinfan<digits>`) and Kick (public Pusher WebSocket). Extensions run one-shot calls in QuickJS with a 30 s timeout and have no sockets. YouTube live chat (HTTP polling) must fit later.

## Decision
- The app owns the socket, the extension owns the protocol: `chat(id)` returns a `ChatEndpoint`, `chatParse(frames)` turns a batch of received text frames into a `ChatBatch`.
- Frames are batched (up to 100 frames or 250 ms); `reply` frames are sent back on the socket.
- The URL must be `wss` and its host must pass the same allowlist as `http` (manifest `domains` plus user grants).
- The app reconnects with backoff 1, 2, 5, 10, 30 s, calling `chat` again each time, gives up after 8 failed connections in a row, and stops when the player leaves the item.
- One runtime per chat session, so an extension may keep state between `chatParse` calls.
- Read-only: no sending, no login, no deletions, subs, raids or third-party emotes. Live items only.

The shape (the extension SDK copies it):
```ts
interface ChatEndpoint { url?: string; send?: string[]; unavailable?: string }
interface ChatBadge { name: string; image?: string | null }
interface ChatEmote { name: string; image: string }
type ChatPart = { text: string } | { emote: ChatEmote };
interface ChatMessage { id: string; author: string; color?: string | null; badges?: ChatBadge[]; parts: ChatPart[]; timeMillis: number }
interface ChatBatch { messages?: ChatMessage[]; reply?: string[] }
// Extension gains:
chat?(id: string): Promise<ChatEndpoint>;
chatParse?(frames: string[]): Promise<ChatBatch>;
// manifest capability: "chat" (needs "minApi": "1.9.0")
```

`chat(id)` may instead return `{ unavailable: "<reason>" }` (chat declared but switched off): the host opens no socket, never calls `chatParse`, does not retry, and the Chat tab shows the reason.

Later, additive: YouTube polling can add an optional `ChatEndpoint.pollMillis` with `url` left empty; the host then calls `chatParse([])` on that interval and the extension fetches through `http`. That is a minor bump, not a break.

## Tests
The harness `record-chat` records `chat`'s output, the received frames per batch and each `chatParse` output; `replay` feeds the frames back. No live socket in tests.

## Consequences
- An extension that declares `chat` needs `minApi` 1.9.0 (older hosts cannot decode the capability).
- Kick needs Pusher's host (e.g. `pusher.com`) in its `domains`, which asks the user to approve the new domain on update.
- Emote and badge images load like thumbnails and are not gated by `domains`.

## Amended by API 1.14.0
- `ChatEndpoint.binary` (default false): the app passes every received frame to `chatParse` base64-encoded (binary frames as their bytes, text frames as their UTF-8 bytes) and sends every `send` and `reply` entry, base64-decoded, as a binary frame. One encoding both ways is unambiguous on sockets that mix text and binary frames; the extension decompresses (Bilibili Live sends zlib or brotli packets).
- How chat is shown: [ADR 0011](0011-timed-comments.md).
