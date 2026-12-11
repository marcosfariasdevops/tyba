# 0011: Comments and live chat are drawn by the app, fed by optional extension calls

Status: accepted

## Context
Sources offer three kinds of conversation: regular comments (a ranked, paged thread list with replies), time-synced comments (Bilibili danmaku, tied to a moment of the video) and live chat over a socket (Twitch, Kick, Bilibili Live). Extensions run one-shot calls in QuickJS with a 30 s timeout and have no sockets. Drawing timed comments as subtitles would differ per engine (mpv, Media3) and platform.

## Decision
- Each kind is an optional extension function; the app fetches, sorts and draws. Regular comments are `comments(id, cursor, order?, source?)` (API 1.18.0) with no capability, like `resolveUrl`: the host checks that the function exists. Timed comments have capability `timed-comments` and a windowed `timedComments(id, fromSeconds)`. Live chat has capability `chat`: the app owns the socket and the extension owns the protocol (`chat(id)` returns an endpoint, `chatParse(frames)` turns batches of frames into messages), with reconnects and the `wss` allowlist enforced by the host.
- The sort order is one global synced setting (`player.commentOrder`), applied on the host to the loaded comments; the source's own order is requested only as a hint. This beats a per-source switch because the host's sort (likes, recency, creator heart) works the same for every source.
- Timed comments and live chat share the display modes Off, Side panel and Over the video, remembered per device (`player.comments`). Regular comments sit below the video page's actions, loaded on demand.
- All of it is read-only. Frames reach the extension as text or, with `ChatEndpoint.binary`, base64, and the extension decompresses.
- Tests record chat output and frames through the harness and replay them; no live socket.

## Alternatives
- Comments inside `Detail`: every play pays for a page most people never open.
- A separate `replies(id, cursor)` call: the cursor carrying the thread is smaller.
- The extension builds or owns the socket: the sandbox has no sockets and runs one-shot calls.
- Timed comments as subtitles: engine-specific rendering.
- A per-source sort switch: it cannot apply once the host sorts.

## Consequences
- An extension that declares `chat` needs `minApi` 1.9.0; one that needs another socket host must list it in `domains`, which asks the user to approve it on update. Emote and badge images load like thumbnails and are not gated by `domains`.
- Hearted by creator filters only the pages loaded so far.
- Posting, liking, translating, keyword filtering, chat login, deletions, subs, raids and third-party emotes are out of scope.
