---
id: 001.1
title: Extension call module (callSource, forEachOfSource, errorText)
wave: 001
depends_on: []
---

## Goal
One core module runs a call against a source: it opens the runtime, closes it after (also on failure and cancellation), turns "not installed" into one outcome with one text, and runs the per-source batch that `refresh` hand-rolls today. Every core caller of `openRuntime` goes through it, and one `errorText()` replaces the `message ?: simpleName ?: "error"` copies in core.

## Scope
In scope:
- New `core/src/commonMain/kotlin/extension/Call.kt` with the interface below.
- Migrate every `openRuntime(` call in `library/{Browse,Channel,SyncedPlaylists,Feed,Avatars,AutoCategory}.kt`, `player/{TimedComments,Resolve,Segments}.kt`, `extension/Chat.kt`.
- Replace the error-text copies in `library/{Feed,Browse,Channel,Avatars,ChannelTabs}.kt` and `extension/Chat.kt` with `errorText()`.
- Remove the unused `openRuntime` import from `player/Controller.kt`.

Not in scope:
- `download/Manager.kt` keeps its own `t.message ?: t::class.simpleName` (sibling 001.3 owns that file this wave). Do not edit it.
- UI copies of the error text (`ui/...`): 002.2 removes the Browse/Explore ones by moving them to core.
- Settings reads in `AutoCategory.kt`, `TimedComments.kt`, `Segments.kt` (the `db.settings()` lines): 002.1 owns them. Touch only the `openRuntime` / error-text lines in those files.
- `openRuntime` itself stays public and unchanged (desktop `UiShots.kt` calls it).

Behaviour (grill answer 3): a missing extension is always `ExtensionRejected("extension not installed: <source>")`. Two call sites change text: `Resolve.kt` (was `IllegalStateException("No extension for <source>")`) and `Feed.kt` `refreshSubscription` (was `IllegalStateException` with the same text). Every other failure keeps its text.

## Files
- `core/src/commonMain/kotlin/extension/Call.kt` (new)
- `core/src/commonMain/kotlin/extension/Chat.kt`
- `core/src/commonMain/kotlin/library/Browse.kt`
- `core/src/commonMain/kotlin/library/Channel.kt`
- `core/src/commonMain/kotlin/library/ChannelTabs.kt`
- `core/src/commonMain/kotlin/library/SyncedPlaylists.kt`
- `core/src/commonMain/kotlin/library/Feed.kt`
- `core/src/commonMain/kotlin/library/Avatars.kt`
- `core/src/commonMain/kotlin/library/AutoCategory.kt`
- `core/src/commonMain/kotlin/player/TimedComments.kt`
- `core/src/commonMain/kotlin/player/Resolve.kt`
- `core/src/commonMain/kotlin/player/Segments.kt`
- `core/src/commonMain/kotlin/player/Controller.kt` (import only)
- `core/src/commonTest/kotlin/extension/CallTest.kt` (new)
- `core/src/commonTest/kotlin/library/FeedTest.kt`
- `core/src/commonTest/kotlin/player/ControllerTest.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. Create `core/src/commonMain/kotlin/extension/Call.kt` (package `io.gitlab.marcosfariasdev.tyba.core.extension`):
   ```kotlin
   /** The one text for a failure shown to the user or stored as a lastError. */
   public fun Throwable.errorText(): String = message ?: this::class.simpleName ?: "error"

   /** The one "not installed" outcome. */
   public fun notInstalled(source: String): ExtensionRejected = ExtensionRejected("extension not installed: $source")

   /** Runs [block] on [source]'s runtime, opened for this call and closed after (also on failure or cancellation). Not installed: throws [notInstalled]. */
   public suspend inline fun <T> Library.callSource(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T =
       (openRuntime(source, sourceId) ?: throw notInstalled(source)).use(block)

   /** Like [callSource]; null when [source] is not installed. A failure to open or inside [block] still throws. */
   public suspend inline fun <T> Library.callSourceOrNull(source: String, sourceId: String? = null, block: (ExtensionRuntime) -> T): T? =
       openRuntime(source, sourceId)?.use(block)

   /** How one item of a [forEachOfSource] batch ended. */
   public sealed interface CallOutcome {
       public data object Ok : CallOutcome
       public data class Failed(val error: String) : CallOutcome
       public data object NotInstalled : CallOutcome
   }

   /**
    * Opens [source] once and runs [each] for every item in order; one item's failure does not stop the rest.
    * Not installed: every item is [CallOutcome.NotInstalled]. Opening throws: every item is [CallOutcome.Failed] with that text.
    * [onOutcome] runs after each item. CancellationException always propagates; the runtime is closed at the end.
    */
   public suspend fun <K> Library.forEachOfSource(
       source: String,
       items: List<K>,
       onOutcome: suspend (K, CallOutcome) -> Unit,
       each: suspend (ExtensionRuntime, K) -> Unit,
   )
   ```
   `inline` is on purpose: callers use non-local `return` (SyncedPlaylists), `emit` (Chat) and `continue` (AutoCategory, Kotlin 2.4) inside the block. Keep the bodies to public API only (an inline public function cannot call internal members).
3. Migrate the call sites:
   - `Browse.kt`: delete the private `runtime(...)` helper; `search`, `feeds`, `feed`, `subscribe` use `callSource`. `fetchSearch` and `subscribe` catch blocks use `e.errorText()`.
   - `Channel.kt`: `channelTab`, `remotePlaylist`, `channelUploads` use `callSource`; `channelInfo` uses `callSourceOrNull(source) { it.creator(creatorId) } ?: return local` and `e.errorText()`. Update the `channelTab` KDoc only if it no longer reads right.
   - `SyncedPlaylists.kt`: `resolvePlaylistLink` uses `callSourceOrNull(ext.id) { rt -> rt.resolvePlaylist(link)?.let { return ext.id to it } }` (same try/catch around it); `syncPlaylist` uses `callSource`.
   - `Feed.kt`: `refresh` keeps the RSS branch (`attempt`), and the extension branch becomes one `forEachOfSource(source, group, onOutcome = ...) { rt, sub -> db.feed().upsertAll(rt.uploads(sub.creatorId).items.map { it.toFeedItem(sub, clock()) }) }` per source inside the same `async` + `Semaphore`-free structure as today. `onOutcome`: `Ok` -> `setRefreshed(..., null)`, `refreshed++`; `Failed(msg)` -> `setRefreshed(..., msg)`, `failed[sub.key] = msg`; `NotInstalled` -> `noExtension++`. Call `advance(1)` once per outcome (counts and final `RefreshResult` unchanged; progress now advances per item when a source fails to open, which is fine). Keep the `synchronized(failed)` guards. `refreshSubscription` uses `callSource` (missing -> "extension not installed: <source>" as before, now an `ExtensionRejected`). Delete the private `errorText`; import the new one.
   - `Avatars.kt`: each worker: `try { callSourceOrNull(source) { rt -> ...same loop... } ?: 0 } catch (CancellationException) { throw } catch (Exception) { 0 }`. The per-item catch uses `e.errorText()`. Keep the `// runtimes are per worker` comment.
   - `AutoCategory.kt` (`categorizePending` loop only): replace the `openRuntime` line and `rt.use { ... }` with `try { callSourceOrNull(source) { rt -> ...same body... } } catch (e: CancellationException) { throw e } catch (e: Exception) { }` and keep `continue` semantics for a missing or failing source. Do not touch lines 25-32 and 104-105 (settings).
   - `TimedComments.kt` `timedComments(...)`: `fetch = { from -> callSource(source, sourceId) { it.timedComments(playId, from) } }`.
   - `Resolve.kt`: `return callSource(item.source, item.sourceId) { ... }` (body unchanged).
   - `Segments.kt` `extensionSegments`: `callSourceOrNull(ext.id) { it.segments(item.source, item.itemId, item.url) }` inside the same `withTimeoutOrNull` and try/catch.
   - `Chat.kt` `chat(...)`: `callSourceOrNull(source, sourceId) { emitAll(chatSession(it, itemId, chatConnector)) } ?: emit(ChatEvent.Failed(notInstalled(source).message!!))`. In `chatSession`, `reason = e.errorText()`.
   - `ChannelTabs.kt` line with `e.message ?: e::class.simpleName`: `error = e.errorText()`.
   - `Controller.kt`: remove the unused `openRuntime` import.
   Remove imports that become unused (`openRuntime`, `ExtensionRejected`, `ExtensionRuntime`).
4. Tests:
   - New `core/src/commonTest/kotlin/extension/CallTest.kt`. Install signed local extensions like `ChannelTest.library()` (a `Repo` with `Keys()`, `InstalledExtension(id, REPO, ..., keys.sign(...))`; bundle `globalThis.extension = { async uploads(id) { if (id === "bad") throw new Error("boom"); return { items: [] }; } }`). Cases:
     - `callSourceMissingIsNotInstalled`: `assertFailsWith<ExtensionRejected>` with message `"extension not installed: nope"`.
     - `callSourceOrNullMissingIsNull`.
     - `callSourceReturnsBlockValue`.
     - `batchOutcomesInOrder`: items `["a", "bad", "c"]` -> `Ok`, `Failed` whose text contains `boom`, `Ok`, in that order.
     - `batchMissingSource`: every item `NotInstalled`.
     - `batchOpenFailure`: install an extension whose signature does not verify (sign different bytes): every item `Failed`, same text for all.
     - `batchCancellationPropagates`: `each` throws `CancellationException` -> `forEachOfSource` throws it.
     - `errorTextFallbacks`: `IllegalStateException("x")` -> "x"; `IllegalStateException()` -> "IllegalStateException"; `object : Exception() {}` -> "error".
   - `FeedTest.kt`: add `refreshSubscriptionMissingExtension`: a subscription on an uninstalled source -> returned error and stored `lastError` are `"extension not installed: <source>"`. Keep the existing `noExtension` assertion green.
   - `ControllerTest.kt` line ~209 (`missingFileFallsBackToStreams`): expect `"extension not installed: ext.none"` instead of `"No extension for ext.none"`.
5. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*CallTest*' --tests '*FeedTest*' --tests '*ControllerTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f core/src/commonMain/kotlin/extension/Call.kt
test -z "$(grep -rln 'openRuntime(' core/src/commonMain --include=*.kt | grep -v -e 'extension/Repos.kt' -e 'extension/Call.kt')"
test -z "$(grep -rn 'simpleName ?: "error"' core/src/commonMain --include=*.kt | grep -v 'extension/Call.kt')"
! grep -rn 'No extension for' core/src/commonMain
```

## Risks
- `inline` + `use(block)`: if the compiler rejects passing the inline lambda straight to `use`, write `use { block(it) }`.
- AutoCategory and Avatars now also swallow a rare exception thrown inside the block (a DB error) for that source, where before it escaped; both run in the background and retry on the next run, so this is accepted.
- `ExtensionRejected` is `open`; `ChatUrlRejected` extends it. Nothing here catches `ExtensionRejected` broadly, so the Resolve change only alters the message the player shows.
- Feed refresh progress: the total stays `subs.size`; make sure every item reports exactly once (open failure and not installed included), or the progress bar never reaches the end.
