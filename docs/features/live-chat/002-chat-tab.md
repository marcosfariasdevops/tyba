---
id: 002.1
title: Chat tab in the player side panel for live items with a chat-capable extension
wave: 002
depends_on: [001.1]
---

## Goal
Grill decisions 3, 4 and 5, UI side. Add a `CHAT` tab to the player's side panel (`PanelTab` in `SidePanel.kt`), present only when the item is live and its extension declares the `chat` capability. It shows the live chat read-only: author in their colour, simple badges and native emote images inline, auto-scroll unless the user scrolled up, at most 500 messages. The side panel already sits beside the video on wide desktop windows and below it on narrow windows and Android portrait, and is not drawn in fullscreen, so `PlayerScreen.kt` needs no change. The core (`Library.chat`, `Library.hasChat`, `appendChat`, `ChatEvent`, `Library.chatConnector`) and the fake-channel fixture's `chat`/`chatParse` come from 001.1.

## Scope
In: `SidePanel.kt` (tab wiring only), a new `ChatPanel.kt`, a new `strings_chat.xml` in `values`, `values-pt`, `values-zh`, two shots in `UiShots.kt`.
Not in: `PlayerScreen.kt` (other branches rewrite it: feat/ui-player, feat/pip), any overlay on the video, sending messages, chat for VODs, a settings switch, core changes (if core is missing something, stop and report it rather than editing core).

## Files
- `ui/src/commonMain/kotlin/player/SidePanel.kt`
- `ui/src/commonMain/kotlin/player/ChatPanel.kt` (new)
- `ui/src/commonMain/composeResources/values/strings_chat.xml` (new)
- `ui/src/commonMain/composeResources/values-pt/strings_chat.xml` (new)
- `ui/src/commonMain/composeResources/values-zh/strings_chat.xml` (new)
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`

## Steps
Context: read `AGENTS.md`, `docs/features/live-chat/grill.md`, `docs/adr/0010-live-chat.md`, `core/src/commonMain/kotlin/extension/Chat.kt` (the API this plan uses), `extension-api/src/commonMain/kotlin/Api.kt` (`ChatMessage`, `ChatPart`, `ChatBadge`, `ChatEmote`), `ui/src/commonMain/kotlin/player/SidePanel.kt`, `ui/src/commonMain/kotlin/player/PlayerScreen.kt` (where `SidePanel` is placed; read only), `ui/src/commonMain/kotlin/TypeArt.kt` (Coil `AsyncImage` use), `ui/src/commonMain/kotlin/Theme.kt` (`Spacing`, `Sizes`), `ui/src/commonMain/composeResources/values/strings_player.xml` (string style), `desktop/src/jvmTest/kotlin/shots/UiShots.kt` (`env`, `shot`, `fcPlayer`, `expectText`, the fake-channel seed), `harness/fixtures/fake-channel/chat-frames.txt` and `dist/index.js` (`chatParse`). UI text always comes from string resources (no `Text("...")` literals). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. Strings, `strings_chat.xml` in each of the three folders (same keys):
   - `values`: `player_chat` "Chat", `chat_connecting` "Connecting to chat…", `chat_waiting` "Waiting for messages…", `chat_reconnecting` "Chat disconnected. Reconnecting in %1$d s…", `chat_failed` "Chat is unavailable", `chat_latest` "Latest messages".
   - `values-pt`: "Chat", "Conectando ao chat…", "Aguardando mensagens…", "Chat desconectado. Reconectando em %1$d s…", "O chat não está disponível", "Mensagens recentes".
   - `values-zh`: "聊天", "正在连接聊天…", "等待消息…", "聊天已断开，%1$d 秒后重新连接…", "聊天不可用", "最新消息".
2. `ChatPanel.kt` (new, package `io.gitlab.marcosfariasdev.tyba.ui.player`):
   ```kotlin
   /** Live chat state for one item; [messages] holds at most CHAT_BUFFER, oldest first. */
   @Stable internal class ChatState {
       var messages by mutableStateOf<List<ChatMessage>>(emptyList())
       var status by mutableStateOf<ChatEvent>(ChatEvent.Connecting)
   }

   /** Collects [Library.chat] for [item] while [enabled] and in composition; restarts on a new item. */
   @Composable internal fun rememberChatState(library: Library, item: PlayItem, enabled: Boolean): ChatState

   @Composable internal fun ChatPanel(state: ChatState, modifier: Modifier = Modifier)

   /** `#RRGGBB` (or `#AARRGGBB`) to a colour; null when absent or malformed. */
   internal fun parseChatColor(hex: String?): Color?
   ```
   - `rememberChatState`: `remember(item.source, item.itemId) { ChatState() }`, and `LaunchedEffect(item.source, item.itemId, enabled) { if (!enabled) return@LaunchedEffect; library.chat(item.source, item.itemId).collect { ev -> if (ev is ChatEvent.Messages) state.messages = appendChat(state.messages, ev.messages) else state.status = ev } }`. Leaving the item or the panel cancels the effect, which closes the socket (core does that on cancellation).
   - `ChatPanel`: a `Box(modifier)` with a `LazyColumn` (`rememberLazyListState()`, `items(state.messages, key = { it.id })`, content padding `Spacing.sm`). Above the list, a one-line status text in `labelMedium`/`onSurfaceVariant` when: `Connecting` -> `chat_connecting`; `Connected` and no messages -> `chat_waiting`; `Reconnecting` -> `chat_reconnecting` with `(inMillis / 1000).toInt()`; `Failed` -> `chat_failed`. No status when connected with messages.
   - Auto-scroll: `val atBottom by remember { derivedStateOf { val info = list.layoutInfo; info.totalItemsCount == 0 || (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 2 } }`; `LaunchedEffect(state.messages.lastOrNull()?.id) { if (atBottom && state.messages.isNotEmpty()) list.scrollToItem(state.messages.lastIndex) }`. When not at bottom, show a `FilledTonalButton` with `chat_latest` at `Alignment.BottomCenter` that scrolls to the last item (use `rememberCoroutineScope`).
   - Message row: one `Text` with `buildAnnotatedString` and `inlineContent`, `bodyMedium`, padding `vertical = 2.dp`: for each badge, an image badge is `appendInlineContent("b:${badge.image}")` mapped to `InlineTextContent(Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.Center)) { AsyncImage(badge.image, badge.name, Modifier.fillMaxSize()) }`, a badge without image is its `name` in `withStyle(SpanStyle(fontSize = 11.sp, background = surfaceContainerHighest))`, then a space; then the author in `SpanStyle(fontWeight = FontWeight.Bold, color = parseChatColor(m.color) ?: MaterialTheme.colorScheme.primary)`, then `": "`; then each part: `text` appended as is, `emote` as inline content `"e:${emote.image}"` with `Placeholder(1.6.em, 1.6.em, PlaceholderVerticalAlign.Center)` and `AsyncImage(emote.image, emote.name, Modifier.fillMaxSize())`. Build the `inlineContent` map from the distinct ids used in that message.
   - `parseChatColor`: strip `#`; 6 hex digits -> opaque `Color(0xFF000000 or rgb)`; 8 -> `Color(argb)`; anything else null (`toLongOrNull(16)`).
3. `SidePanel.kt`:
   - `internal enum class PanelTab { CHAT, CHAPTERS, UP_NEXT, QUEUE }`.
   - `panelTabs(chapters, related, queue, chat: Boolean = false)`: `PanelTab.CHAT.takeIf { chat }` first, the rest as today (the `QUEUE` fallback stays).
   - `shownTab`: `picked` while visible, else `CHAT` if visible, else `QUEUE`, else `UP_NEXT`, else the first. Update the KDoc.
   - In `SidePanel`: `val live = n.live || n.item.type == ContentType.LIVE`; `val chatOn by produceState(false, n.item.source, live) { value = live && player.library.hasChat(n.item.source) }`; `val chat = rememberChatState(player.library, n.item, chatOn)`; pass `chat = chatOn` to `panelTabs`.
   - The segmented row iterates `val row = PanelTab.entries.filter { it != PanelTab.CHAT || chatOn }` (CHAT is not drawn at all for other items, unlike the greyed-out tabs; keep the `why:` comment accurate), with `itemShape(i, row.size)`. Icon for CHAT: `Icons.AutoMirrored.Filled.Chat`; label `Res.string.player_chat` in `tabLabel`.
   - `when (shown)`: `PanelTab.CHAT -> ChatPanel(chat, content)`. The chat keeps running while another tab is shown, so switching back keeps the history.
4. `UiShots.kt`:
   - A scripted connector for the shots: reads the non-blank lines of `File(System.getProperty("fixtures.dir"), "fake-channel/chat-frames.txt")` into a `Channel<String>(Channel.UNLIMITED)` per `connect`, never closes it (so there is no reconnect), and ignores `send`. Pass it as `chatConnector = ...` to the `Library(...)` built in `env`.
   - Shot `player-chat`: `e.ui.open(PlayItem("fake-channel", "lv0", ContentType.LIVE, "Live now", "https://fake-channel.example.com/watch/lv0", "fc-full", "Fake Channel"))`, then wait until a node with text containing `hello chat` exists (`waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("hello chat", substring = true)).fetchSemanticsNodes().isNotEmpty() }`) and the `Chat` tab label is present.
   - Shot `player-no-chat`: `fcPlayer(e)` (a VOD), `expectText("Up next")`, then assert `onAllNodes(hasText("Chat")).fetchSemanticsNodes().isEmpty()`.
5. Look at `build/shots/*/player-chat.png` at phone, tablet and desktop sizes: on desktop the chat is in the side panel, on phone it is below the video; the author colours, the moderator badge image slot, the `subscriber` label and the emote slots are visible; the list ends at the last message.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew -q :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm :core:jvmTest --tests '*ChatTest*'
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/ChatPanel.kt ui/src/commonMain/kotlin/player/SidePanel.kt
grep -q 'CHAT, CHAPTERS, UP_NEXT, QUEUE' ui/src/commonMain/kotlin/player/SidePanel.kt
grep -q 'hasChat' ui/src/commonMain/kotlin/player/SidePanel.kt
grep -q 'appendChat' ui/src/commonMain/kotlin/player/ChatPanel.kt
grep -q 'name="player_chat"' ui/src/commonMain/composeResources/values/strings_chat.xml
grep -q 'name="chat_reconnecting"' ui/src/commonMain/composeResources/values-pt/strings_chat.xml
grep -q 'name="chat_reconnecting"' ui/src/commonMain/composeResources/values-zh/strings_chat.xml
sh scripts/shots.sh 'player-*chat'
sh scripts/shots.sh 'player-tabs*'
```

## Risks
- Other branches touch the player (feat/ui-player rewrites `PlayerScreen.kt` and adds `PlayerPanel.kt`; feat/pip touches `PlayerScreen.kt` and `UiShots.kt`). This plan edits only `SidePanel.kt` and adds `ChatPanel.kt`; if feat/ui-player lands first and replaces `SidePanel`, the CHAT tab moves to its panel at merge time.
- The chat session lives while the side panel is composed: in fullscreen, theater mode or with the panel closed it stops, and reopening reconnects with an empty history. Acceptable for read-only chat; hoisting it into the player controller is a later change.
- Raw author colours (Twitch lets users pick any) can have poor contrast on one of the themes; no contrast fix in this batch.
- `hasText("Chat")` in `player-no-chat` is an exact match, so it does not match "Chapters"; keep it exact.
- Emote and badge images load through Coil like thumbnails and are not gated by the extension's `domains` (ADR 0010 says so).
