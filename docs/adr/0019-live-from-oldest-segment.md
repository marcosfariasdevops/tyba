# 0019: Rewind lives past the playlist through numbered segments

Status: proposed, 2026-11-20. Extends [0002](0002-extension-format.md) and [0003](0003-extension-trust.md). Feature: #26 (follows #25).

## Context
A live HLS playlist lists only its last stretch: YouTube's VISIONOS playlist, the one live source without a PO token, lists the last hour (720 x 5 s). Its segment URLs carry the media sequence number outside the signature, and older numbers still play, back to a fixed oldest point 1-4 h behind on every live measured (#26). Getting further through YouTube's own DVR path needs adaptive-format URLs, which need a PO token that an extension can't make (BotGuard run in a browser).

Rewriting a URL's sequence number is source knowledge, so it belongs to the extension; building playlists and feeding the players is host work that every source with numbered segments can reuse.

## Decision
- `Stream` gets an optional `sequence: SegmentSequence?` (API 1.19.0), for live HLS only: `{pattern, oldest?}`. `pattern` is a regular expression with one group that matches the media sequence number in each segment URL of the playlist; setting it says any number from `oldest` up to the playlist's own gives a valid segment once swapped in. `oldest` null: the host finds it by bisection (about 12 one-byte requests) when the user first seeks before the playlist.
- The extension stays out of the playback loop: it declares the rule once, in `streams`, and runs no code per segment.
- The host extends the live window with a local playlist proxy: it fetches the source's media playlist on every refresh and answers with older entries in front, built from the first entry's URL with the number swapped. The players see a longer live HLS playlist and need nothing else. mpv reads it from `127.0.0.1`; Media3 through a playlist parser that wraps its own. To keep refreshes small, the proxied playlist starts a little before the playhead, not at `oldest`.
- The seek bar's window becomes `oldest`..edge; the desktop's reopen-at-an-index ([#25](https://gitlab.com/marcosFariasDev/tyba/-/work_items/25)) works unchanged on the proxied playlist.

## Alternatives
- **A PO token.** It would reach YouTube's own DVR (12 h or more), but it means running BotGuard in a sandboxed bundle or depending on an outside token server; it breaks every time Google changes the challenge.
- **The extension builds the playlist.** A live playlist refreshes every few seconds, and a 4 h list is about 2 MB; running extension code that often, and moving that much through the bridge, is the wrong side of the sandbox.
- **A `segmentUrl(n)` call.** Same power as the pattern, but one call per segment.

## Consequences
- If YouTube adds `sq` to the signed parameters, only the extension changes: it stops setting `sequence` and lives fall back to the hour.
- The host gains a local HTTP listener (loopback only, one per playback, random port).

## Open
- Whether this path is capped at 12 h (no measured live reached it).
- Whether the oldest point is the same for every variant (itag) of a live.
