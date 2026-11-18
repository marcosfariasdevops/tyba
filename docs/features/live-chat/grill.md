# Grill: live-chat

Goal: read-only live chat for live streams in tyba, first for the Twitch and Kick extensions in ../tyba-extensions. This batch is the tyba side; a second batch in tyba-extensions adds `chat`/`chatParse` to twitch and kick after this one merges.

## Decisions (all confirmed by the user)

1. Read-only. No sending, no login. Twitch: anonymous IRC over WebSocket (`wss://irc-ws.chat.twitch.tv`, nick `justinfan<digits>`). Kick: public Pusher WebSocket, chatroom channel.
2. Twitch and Kick now; the API must also fit YouTube live chat (HTTP polling) later without a breaking change. YouTube is not in this batch.
3. Render username in its colour, native emote images and simple badges (mod, subscriber, ...). No 7TV/BTTV/FFZ.
4. Layout: a `CHAT` tab in `ui/src/commonMain/kotlin/player/SidePanel.kt` (`PanelTab`), shown only for live items whose extension has the chat capability; desktop wide = side panel, narrow/Android portrait = below the video; hidden in fullscreen. No overlay on the video.
5. Live only; no VOD chat replay.
6. Architecture (hybrid): the app owns the socket; the extension owns the protocol through two one-shot calls:
   - `chat(id)` -> `{ url, send: string[] }` (initial frames to send after connecting),
   - `chatParse(frames: string[])` -> `{ messages: ChatMessage[], reply: string[] }` (called in batches; `reply` covers e.g. IRC PING/PONG).
   The socket URL host must pass the same domain allowlist as `http` (manifest `domains` + user grants), scheme `wss` only. The 30 s per-call timeout and the one-shot model stay. The app reconnects on drop (bounded backoff) and stops when the player leaves the item.
7. `ChatMessage { id, author, color?, badges: [{ name, image }], parts: [ { text } | { emote: { name, image } } ], timeMillis }`. No deletions, subs or raids for now.
8. Tests: the harness gets `record-chat` (connect via the extension's `chat`, record received frames for N seconds into the recording); replay feeds the recorded frames to `chatParse` and compares with the recorded output. No fake socket.
9. Extension API 1.9.0, new `Capability.CHAT`, ADR `docs/adr/0010-...` (app-managed chat socket, wss domain gating). Additive: older extensions keep working. Update `../tyba-extensions/sdk/tyba.d.ts` is NOT in this batch (other repo); document the exact TS shape in the ADR so the second batch can copy it.
10. Waves: 001 = ADR + API 1.9.0 + core WebSocket chat session (ktor-client-websockets) + harness record-chat/replay; 002 = chat tab UI. Follow tyba's AGENTS.md.

## Assumptions

- Buffer at most ~500 messages in the UI; auto-scroll unless the user scrolled up.
- Emote and badge images load through the app's existing image loader.
- Other branches touch the player (worktrees feat/ui-player, feat/pip, feat/mihon-ui exist): keep UI edits small and localized to the side panel.
