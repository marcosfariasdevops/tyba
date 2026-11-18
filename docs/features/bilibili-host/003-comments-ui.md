---
id: 003.1
title: Player Comments control - Off / Side panel / Over the video for time-synced comments and live chat, drawn by the app
wave: 003
depends_on: [002.2, 002.3]
---

## Goal
Grill 4 (UI half) and the live-chat part of it. Items with time-synced comments (VOD, capability `timed-comments`) or live chat get a "Comments" control on the player's control bar with three modes: Off, Side panel (a list that follows playback; for live, today's chat list) and Over the video (Bilibili-style scrolling comments drawn by the app over the picture, on desktop and Android alike). The mode is remembered per device and applies to both. Also adds the UI shots for parts (002.2) and comments.

## Background (merged)
- 002.3, `core/.../player/TimedComments.kt`: `CommentsMode { OFF, PANEL, OVERLAY }`, `Library.commentsMode()` (default PANEL), `setCommentsMode`, `hasTimedComments(source, sourceId)`, `Library.timedComments(source, playId, sourceId): TimedCommentsTrack` (`ensure(positionSeconds)`, `between`, `upTo`, `failed`). `core/.../player/Danmaku.kt`: `DanmakuLayout(lanes, viewportWidthPx, ...)` (`place`, `visible`, `xOf`, `reset`), `DanmakuItem`, `ChatMessage.toDanmaku(arrivedMillis, widthPx)`.
- 002.2: `NowPlaying.playId` (part id in parts mode, else item id), `PanelTab { CHAT, PARTS, CHAPTERS, UP_NEXT, QUEUE }` in `SidePanel.kt`, `PartsPanel.kt`.
- 001.1: `Library.hasChat(source, sourceId)`, `Library.chat(source, itemId, sourceId)`; fixture `fake-channel` serves `timedComments` (60 s windows to 600 s) and live chat on `lv0`; `detail("pt1")` has 3 parts.
- Existing: `ui/.../player/ChatPanel.kt` (`ChatState`, `rememberChatState`, `ChatPanel`, `ChatRow`), `StatsOverlay` drawn over `platform.VideoSurface` inside the `video` composable of `PlayerScreen.kt` (overlays over the video already work on both platforms).

## Scope
In: the player UI files below, strings, shots.
Not in: core logic (002.3 owns it; fix bugs there only if a test proves them), the controller, engines, posting comments, keyword filters, regular comments below the video (out of scope per grill 7).

## Files
- `ui/src/commonMain/kotlin/player/CommentsOverlay.kt` (new)
- `ui/src/commonMain/kotlin/player/CommentsPanel.kt` (new: the VOD list, the mode menu and `rememberTimedComments`)
- `ui/src/commonMain/kotlin/player/ChatPanel.kt`
- `ui/src/commonMain/kotlin/player/SidePanel.kt`
- `ui/src/commonMain/kotlin/player/PlayerScreen.kt`
- `ui/src/commonMain/composeResources/values/strings_comments.xml`, `values-pt/strings_comments.xml`, `values-zh/strings_comments.xml` (new)
- `ui/src/jvmTest/kotlin/CommentsTest.kt` (new)
- `desktop/src/jvmTest/kotlin/shots/UiShots.kt`
- `docs/player-checklist.md`

## Steps
1. State hoisting (`PlayerScreen.kt`): compute once per item `chatOn` (live and `hasChat(source, sourceId)`), `timedOn` (not live and `hasTimedComments(source, sourceId)`), `mode` (collect `commentsMode()`), and `val chat = rememberChatState(library, n.item, chatOn && mode != OFF)` (moved out of `SidePanel`; collecting stops when Off). Pass `chat` and the comments state into `SidePanel` and the overlay. Keep the edits to `PlayerScreen.kt` to these hook-ins plus the two below.
2. `CommentsPanel.kt`:
   - `@Composable rememberTimedComments(library, n: NowPlaying, enabled: Boolean, positionMillis: Long): TimedCommentsTrack?` keyed on `(n.item.source, n.playId)`; calls `track.ensure(position)` when the position moves by 5 s or more, or jumps (seek).
   - `CommentsList(track, positionMillis, onSeek, modifier)`: `track.upTo(position)` newest at the bottom, auto-scrolls while at the bottom (copy `ChatPanel`'s "Latest messages" button logic), each row "mm:ss  text" in the comment's colour when readable on the surface (else default), tap = seek to `atSeconds`; empty -> `comments_none`, `track.failed` -> `comments_failed`.
   - `CommentsMenu(expanded, onDismiss, mode, onPick)`: a `DropdownMenu` with three radio items `comments_off`, `comments_panel`, `comments_overlay`.
3. Control bar (`PlayerScreen.kt` `Controls`, next to the captions button; if dev has `Controls.kt` from `feat/ui-player`, put it there): an `IconButton` with `Icons.AutoMirrored.Filled.Comment` (`Icons.Default.SpeakerNotesOff` when Off), content description `player_comments`, shown only when `chatOn || timedOn`; opens `CommentsMenu`; picking calls `setCommentsMode`. Add `Comments` to the private `Menu` enum.
4. `SidePanel.kt`: the CHAT tab becomes the comments tab: listed when `(chatOn || timedOn) && mode == PANEL`; label `player_chat` for live, `player_comments` for VOD; content `ChatPanel(chat, ...)` for live, `CommentsList(...)` for VOD. It receives the hoisted states instead of calling `rememberChatState` itself. `panelTabs`/`shownTab` keep their order (`CHAT` stays the enum name to keep the diff small).
5. `CommentsOverlay.kt`: `@Composable CommentsOverlay(track: TimedCommentsTrack?, chat: ChatState?, es: EngineState, modifier: Modifier)` (exactly one of `track`/`chat` set) drawn inside the `video` box after `VideoSurface` and before the controls, when `mode == OVERLAY` and not in picture-in-picture:
   - lanes: `floor(height * 0.75 / lineHeight)` (text `titleMedium` scaled to the video height, min 14 sp), `DanmakuLayout(lanes, widthPx)`, rebuilt on size change.
   - VOD: on each frame (`withFrameMillis`), estimate the playback position from the last engine position plus elapsed time times speed while playing; feed `track.between(lastFed, now)` into `place` (measured with `rememberTextMeasurer`); a backwards or >2 s jump calls `reset()`. Live: each new chat message goes in at arrival with `toDanmaku`.
   - draw `visible(now)` with `drawText`: comment colour (default white), a 1 px dark outline or shadow for legibility, alpha 0.9; TOP/BOTTOM centred.
   - pointer-transparent (no `pointerInput`), `clearAndSetSemantics {}` (screen readers use the side panel list), paused playback freezes the layout.
   - reduce motion (`reduceMotion()`): no scrolling; show the latest 3 comments as static lines at the top that fade after 4 s.
6. Strings (`strings_comments.xml` x3): `player_comments` Comments / Comentários / 弹幕; `comments_off` Off / Desligado / 关闭; `comments_panel` Side panel / Painel lateral / 侧边栏; `comments_overlay` Over the video / Sobre o vídeo / 显示在视频上; `comments_none` No comments yet / Ainda não há comentários / 暂无弹幕; `comments_failed` Comments could not be loaded / Não foi possível carregar os comentários / 弹幕加载失败.
7. Shots (`UiShots.kt`): `player-parts` (open fake-channel `pt1`), `player-episodes` (`ep1`), `player-comments-panel` (`up1`, mode PANEL, fake engine position 120 s), `player-comments-overlay` (mode OVERLAY), `player-chat-overlay` (`lv0`, OVERLAY, frames from `chat-frames.txt` as the existing chat shot does). Set the mode through `library.setCommentsMode` in the shot's setup. Make the fake engine report a position if the shots need one.
8. `docs/player-checklist.md`: add manual checks: comments over the video on desktop (mpv) and Android (Media3) in normal and fullscreen; Off stops chat traffic; mode survives a restart; reduce motion.
9. `CommentsTest` (`ui/src/jvmTest`): the tab is listed only in PANEL mode; the control is hidden without chat or timed comments; label switches between Chat and Comments.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm :android:assembleDebug :core:jvmTest
grep -q 'fun CommentsOverlay' ui/src/commonMain/kotlin/player/CommentsOverlay.kt
grep -q 'DanmakuLayout' ui/src/commonMain/kotlin/player/CommentsOverlay.kt
grep -q 'fun CommentsMenu' ui/src/commonMain/kotlin/player/CommentsPanel.kt
grep -q 'setCommentsMode' ui/src/commonMain/kotlin/player/CommentsPanel.kt
grep -q 'name="comments_overlay"' ui/src/commonMain/composeResources/values-pt/strings_comments.xml
grep -q 'name="comments_overlay"' ui/src/commonMain/composeResources/values-zh/strings_comments.xml
! grep -q 'rememberChatState' ui/src/commonMain/kotlin/player/SidePanel.kt
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/CommentsOverlay.kt ui/src/commonMain/kotlin/player/CommentsPanel.kt ui/src/commonMain/kotlin/player/SidePanel.kt
sh scripts/shots.sh 'player-tabs'
sh scripts/shots.sh 'player-chat*'
sh scripts/shots.sh 'player-comments-*'
sh scripts/shots.sh 'player-parts'
sh scripts/shots.sh 'player-episodes'
```

## Risks
- `feat/ui-player` (control bar in `Controls.kt`, panel in `PlayerPanel.kt`), `feat/pip` (`PipOverlay.kt`, `PlayerScreen.kt`) and `feat/captions-language` touch these files. `git merge dev` when you start and again before `mst finish`; follow whatever structure dev has, keeping the new UI in `CommentsOverlay.kt` and `CommentsPanel.kt`.
- Frame-by-frame drawing over the video costs CPU; draw only visible items, measure each text once (cache by id), and stop the frame loop when paused, Off, or not in composition.
- Desktop: if `MpvComposeView` turns out to be a heavyweight surface that hides Compose content, the stats overlay would already be hidden; check the stats overlay first, and report it as a blocker rather than drawing comments with mpv OSD.
