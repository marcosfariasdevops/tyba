---
id: 002.3
title: Time-synced comments core - windowed loader, comments display mode setting, danmaku lane layout, chat-to-overlay mapping
wave: 002
depends_on: [001.1]
---

## Goal
Grill 4, logic half: everything the player UI (003.1) needs to show time-synced comments and live chat in the Side panel or Over the video, written as plain, tested core code. The UI then only draws.

## Background (001.1, merged)
- `ExtensionRuntime.timedComments(id, fromSeconds): TimedComments` (`comments`, `untilSeconds`; null = to the end). `TimedComment(id, text, atSeconds, color?, author?, position: SCROLL|TOP|BOTTOM)`. Capability `TIMED_COMMENTS`; `Manifest.capabilitiesOf(sourceId)`.
- `Library.openRuntime(extensionId, sourceId)`. ADR 0011 describes the modes; setting key `player.comments`, default Side panel.
- `fake-channel`: `timedComments` in 60 s windows up to 600 s.

## Scope
In: two new core files and their tests.
Not in: any UI, the controller, `Api.kt`, `Chat.kt`.

## Files
- `core/src/commonMain/kotlin/player/TimedComments.kt` (new)
- `core/src/commonMain/kotlin/player/Danmaku.kt` (new)
- `core/src/commonTest/kotlin/player/TimedCommentsTest.kt` (new)
- `core/src/commonTest/kotlin/player/DanmakuTest.kt` (new)

## Steps
1. `TimedComments.kt`:
   ```kotlin
   public enum class CommentsMode { OFF, PANEL, OVERLAY }
   public const val COMMENTS_SETTING: String = "player.comments"
   /** Stored as the lowercase name; unset or unknown reads PANEL. Applies to time-synced comments and live chat alike. */
   public fun Library.commentsMode(): Flow<CommentsMode>
   public suspend fun Library.setCommentsMode(mode: CommentsMode)
   public suspend fun Library.hasTimedComments(source: String, sourceId: String?): Boolean   // installed and TIMED_COMMENTS in capabilitiesOf(sourceId)

   /**
    * The comments of one video (an item or a part), loaded in the windows the extension returns.
    * Thread-confined: call from one coroutine (the UI's). [fetch] errors never escape: a failed window is retried after [retryMillis].
    */
   public class TimedCommentsTrack(
       private val fetch: suspend (fromSeconds: Double) -> TimedComments,
       private val clock: () -> Long,
       private val prefetchSeconds: Double = 30.0,
       private val maxComments: Int = 20_000,
       private val retryMillis: Long = 10_000,
   ) {
       /** Loads the window that covers [positionSeconds] when missing (a seek outside the loaded range asks from that position), and the next one when within [prefetchSeconds] of the loaded end. */
       public suspend fun ensure(positionSeconds: Double)
       /** Comments with atSeconds in [fromSeconds, toSeconds), by time then id. */
       public fun between(fromSeconds: Double, toSeconds: Double): List<TimedComment>
       /** The last [max] comments at or before [positionSeconds] (the side panel's list). */
       public fun upTo(positionSeconds: Double, max: Int = 200): List<TimedComment>
       public val failed: Boolean   // the last fetch failed (the UI may say so)
   }
   /** A track for [playId] (item id, or part id in parts mode) that opens the runtime once per window. */
   public fun Library.timedComments(source: String, playId: String, sourceId: String?): TimedCommentsTrack
   ```
   Keep loaded windows as sorted, non-overlapping `[from, until)` ranges; dedupe comments by id; past `maxComments`, drop the windows farthest from the last `ensure` position.
2. `Danmaku.kt`: pure lane layout, measured in pixels, no Compose types:
   ```kotlin
   public data class DanmakuItem(val id: String, val text: String, val startMillis: Long, val color: String?, val position: CommentPosition, val widthPx: Float)
   public data class PlacedDanmaku(val item: DanmakuItem, val lane: Int)
   /**
    * Assigns lanes as items arrive (in start order). SCROLL items cross [viewportWidthPx] right to left in [scrollMillis];
    * a scroll lane is free when its last item has fully entered (tail at least [gapPx] inside the right edge) and will not be caught up before it leaves.
    * TOP fills lanes from the top, BOTTOM from the bottom, each shown for [fixedMillis]. An item with no free lane is dropped (density cap).
    */
   public class DanmakuLayout(
       public val lanes: Int, public val viewportWidthPx: Float,
       public val scrollMillis: Long = 8_000, public val fixedMillis: Long = 4_000, public val gapPx: Float = 24f,
   ) {
       public fun place(item: DanmakuItem): PlacedDanmaku?
       /** Items on screen at [nowMillis] (call with a non-decreasing clock; older ones are forgotten). */
       public fun visible(nowMillis: Long): List<PlacedDanmaku>
       /** x of a SCROLL item's left edge at [nowMillis]; fixed items are centred by the caller. */
       public fun xOf(p: PlacedDanmaku, nowMillis: Long): Float
       /** After a seek: forget everything. */
       public fun reset()
   }
   /** Live chat on the overlay: text parts joined, emotes as their name, shown from [arrivedMillis] as SCROLL in the author's colour. */
   public fun ChatMessage.toDanmaku(arrivedMillis: Long, widthPx: Float): DanmakuItem
   ```
3. Tests:
   - `TimedCommentsTest` (fake `fetch` lambdas, a fake clock): first `ensure(0)` asks from 0; near the end of the window it asks from `untilSeconds`; a seek to 400 asks from 400 and keeps the old window; `untilSeconds = null` stops further fetches; a throwing fetch sets `failed` and is retried only after `retryMillis`; `between`/`upTo` order and bounds; duplicate ids are kept once; `commentsMode` default PANEL and round trip (use the test library helper in `core/src/commonTest/kotlin/library/TestLibrary.kt`).
   - `DanmakuTest`: two items at the same time take lanes 0 and 1; a later item reuses lane 0 once the first has entered; a slow item is never caught by a faster (wider) one behind it; TOP and BOTTOM fill from their edges and expire after `fixedMillis`; everything dropped when all lanes are busy; `reset()` empties `visible`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*TimedCommentsTest*' --tests '*DanmakuTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
grep -q 'class TimedCommentsTrack' core/src/commonMain/kotlin/player/TimedComments.kt
grep -q 'COMMENTS_SETTING: String = "player.comments"' core/src/commonMain/kotlin/player/TimedComments.kt
grep -q 'class DanmakuLayout' core/src/commonMain/kotlin/player/Danmaku.kt
grep -q 'fun ChatMessage.toDanmaku' core/src/commonMain/kotlin/player/Danmaku.kt
```

## Risks
- Bilibili videos can carry thousands of comments per 6-minute window; `maxComments` and the density cap keep memory and drawing bounded. Do not sort the whole list on every frame: keep windows sorted on insert.
- Opening a runtime per window costs a QuickJS start each time (seconds apart, acceptable); do not keep a runtime open across windows (runtimes are per call elsewhere, chat being the one exception).
