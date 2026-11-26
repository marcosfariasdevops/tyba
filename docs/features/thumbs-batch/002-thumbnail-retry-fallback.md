---
id: 002.1
title: Thumbnail retries, step-down on 404 and DeArrow fallback in the UI
wave: 002
depends_on: [001.2, 001.3, 001.4]
---

## Goal
Issue #213 (grill Q2 and Q3) and #214 gap 1 (grill Q4). `Thumbnail` tries an ordered list of candidate URLs instead of one:
- DeArrow first when it has one, then the stored sizes for the current quality (largest picked, then smaller), then the item's single `thumbnail`;
- a permanent failure (404, 410, 400, 403, or an empty/undecodable body such as DeArrow's 204) moves to the next candidate;
- a transient failure retries the same candidate automatically up to 3 times, with backoff of 2 s, 8 s and 30 s, at most 2 retries in flight app-wide, and not while the item's source is spared (`Library.sparesImages`);
- a 429 or 503 from the image host stops automatic retries for that image;
- when everything failed, the broken-image icon is a button that retries now, with an accessible label.

## Scope
In:
- the `Thumbnail` composable and its art helpers (`Media.kt`, `TypeArt.kt`);
- a new pure retry state machine and its limiter (`ThumbnailLoad.kt`);
- a candidates helper next to `rememberBranded` (`Branding.kt`) and the retry policy composition local, provided in `App.kt`;
- `MediaCard`/`MediaRow` in `Media.kt` switched to candidates;
- one a11y string in three locales, and tests.
Not in: `BookmarkPages.kt`, `player/SidePanel.kt`, `player/PartsPanel.kt` (003.1), core changes, the Pacer (images go through Coil, not the extension Pacer), and network-comes-back retries (not in the grill; the tap covers it).

## Files
- `ui/src/commonMain/kotlin/ThumbnailLoad.kt` (new)
- `ui/src/commonMain/kotlin/Media.kt`
- `ui/src/commonMain/kotlin/TypeArt.kt`
- `ui/src/commonMain/kotlin/Branding.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/composeResources/values/strings_a11y_media.xml` (and `values-pt/`, `values-zh/`)
- `ui/src/jvmTest/kotlin/ThumbnailLoadTest.kt` (new)
- `ui/src/jvmTest/kotlin/ThumbnailRetryUiTest.kt` (new)

## Steps
Context:
- Today `Thumbnail(url: String?, type, modifier, ...)` in `Media.kt` keeps `var failed by remember(url)` and sets it from `AsyncImage(onError = { failed = true })`, and from `VinylWithCoverLabel`/`CoverBesideWaveform` in `TypeArt.kt` (their `onError: () -> Unit`). When failed it shows `Icons.Outlined.BrokenImage`.
- `rememberBranded(item)` in `Branding.kt` returns the item with the DeArrow title and thumbnail. `LocalBranding` (a `BrandingContext(library, config)`) is provided in `App.kt:335`.
- `MediaCard` (Media.kt ~737) and `MediaRow` (~801) call `Thumbnail(shown.thumbnail, ..., Modifier....clearAndSetSemantics {})`.
- From 001.2: `PlayItem.thumbnails: List<SizedImage>`.
- From 001.4: `imageLadder(sizes, ImageKind.THUMBNAIL, q)`, `Library.thumbnailQuality(source): Flow<ImageQuality>` and `suspend Library.sparesImages(source): Boolean`.
- From 001.3: DeArrow URLs already carry `generateNow=true`.
- Coil 3: an HTTP error is `coil3.network.HttpException` with `response.code`.
- Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. `ThumbnailLoad.kt`, pure and testable without Compose:
   ```kotlin
   internal enum class LoadFailure { TRANSIENT, PERMANENT, REFUSED }
   /** 429/503: the host refuses; 400/403/404/410 and an empty or undecodable body (DeArrow's 204): this URL will not load; anything else (timeouts, offline, 5xx): try again. */
   internal fun classify(httpCode: Int?, decodeFailed: Boolean): LoadFailure
   internal fun classify(t: Throwable?): LoadFailure   // HttpException -> code; coil decode errors / IllegalStateException on empty body -> decodeFailed; else TRANSIENT
   internal val RETRY_DELAYS_MILLIS: List<Long> = listOf(2_000, 8_000, 30_000)

   /** Which candidate loads now and what to do after a failure. Immutable; each call returns the next state. */
   internal data class ThumbnailAttempt(val candidates: List<String>, val index: Int = 0, val retries: Int = 0, val autoStopped: Boolean = false) {
       val url: String? get() = candidates.getOrNull(index)
       val exhausted: Boolean get() = index >= candidates.size
       /** PERMANENT: next candidate, retries reset. REFUSED: stays, autoStopped. TRANSIENT: stays; autoStopped once retries reach RETRY_DELAYS_MILLIS.size. */
       fun failed(f: LoadFailure): ThumbnailAttempt
       /** The wait before the next automatic retry, or null when none is due (autoStopped, exhausted, or the next candidate loads at once). */
       fun retryDelay(): Long?
       /** A tap: retry at once and allow automatic retries again; when exhausted, start over from the first candidate. */
       fun tapped(): ThumbnailAttempt
   }

   /** At most 2 automatic image retries in flight in the whole app (grill #213 Q2). */
   internal object ImageRetryLimit { val permits = Semaphore(2) }

   /** Whether automatic retries for [source]'s images must wait; the app's asks the Library, tests and previews always allow. */
   internal fun interface RetryPolicy { suspend fun spared(source: String?): Boolean }
   internal val LocalRetryPolicy = staticCompositionLocalOf { RetryPolicy { false } }
   ```
2. `Thumbnail`.
   - Add an overload taking `candidates: List<String>` plus `itemSource: String? = null` and `decorative: Boolean = false`. The existing `url: String?` signature delegates with `listOfNotNull(url)`, so every other caller (comic covers, downloads, chapters) keeps working.
   - State: `var attempt by remember(candidates) { mutableStateOf(ThumbnailAttempt(candidates)) }` and `var loadKey by remember { mutableIntStateOf(0) }`.
   - Load `attempt.url` inside `key(attempt.url, loadKey) { AsyncImage(..., onError = { attempt = attempt.failed(classify(it.result.throwable)) }) }`. Do the same for the blurred square-art copy and for `VinylWithCoverLabel`/`CoverBesideWaveform`, whose `onError` becomes `(Throwable?) -> Unit` in `TypeArt.kt`.
   - Automatic retry: `LaunchedEffect(attempt)`, where `val d = attempt.retryDelay() ?: return`, then `delay(d)`, then `if (policy.spared(itemSource)) return`, then `ImageRetryLimit.permits.withPermit { loadKey++ }`. Hold the permit only while issuing the reload, not across the whole load.
   - Shown while broken (`attempt.exhausted || (attempt.autoStopped && the last load failed)`): the `BrokenImage` icon inside `IconButton(onClick = { attempt = attempt.tapped(); loadKey++ })` with `contentDescription = stringResource(Res.string.a11y_media_thumbnail_retry)`. A tap ignores the source checks and the limiter.
   - While a retry waits, keep the skeleton (no broken icon) so the card does not flicker.
   - `decorative = true` wraps everything but the retry button in `Modifier.clearAndSetSemantics {}`, replacing the callers' `clearAndSetSemantics` on the whole thumbnail so the button stays reachable.
3. `Branding.kt`:
   ```kotlin
   /** What [item]'s thumbnail tries, in order: DeArrow's (when on and found), the stored sizes for the quality that applies now, then the item's single URL (grill #213 Q3, #214 Q4). */
   @Composable internal fun rememberThumbnailCandidates(item: PlayItem): List<String>
   ```
   - Factor the produceState of `rememberBranded` into `@Composable internal fun rememberBranding(item): Branding?`, and keep `rememberBranded` built on it.
   - Quality: `val q by remember(library, item.source) { library.thumbnailQuality(item.source) }.collectAsState(ImageKind.THUMBNAIL.default)`, with `library` from `LocalBranding.current?.library`. With no library, use only `item.thumbnail` and the branding.
   - Result: `(listOfNotNull(branding?.thumbnail) + imageLadder(item.thumbnails, THUMBNAIL, q) + listOfNotNull(item.thumbnail)).distinct()`, remembered on its inputs.
4. In `Media.kt` `MediaCard`/`MediaRow`, pass `rememberThumbnailCandidates(item)` (convert with `toPlayItem()` if the call site holds an `ItemRow`) with `itemSource = item.source, decorative = true`. Keep `shown = rememberBranded(item)` for the title. Leave the item menu (~468) and the player's `AudioOnlyCover` on `rememberBranded(...).thumbnail`.
5. In `App.kt`, next to `LocalBranding provides ...`, add `LocalRetryPolicy provides remember(library) { RetryPolicy { s -> s != null && library.sparesImages(s) } }`.
6. Strings: `a11y_media_thumbnail_retry` in en "Retry loading the thumbnail", pt "Tentar carregar a miniatura de novo", zh "重新加载缩略图".
7. Tests.
   - `ThumbnailLoadTest` (plain unit):
     - classify 404, 410, 400 and 403 as PERMANENT; 429 and 503 as REFUSED; 500 and null as TRANSIENT; decodeFailed as PERMANENT;
     - a 404 moves to candidate 1 with retries reset;
     - three transients stop automatic retries, with `retryDelay()` returning 2000, 8000, 30000 and then null;
     - REFUSED makes `retryDelay()` null at once;
     - `tapped()` on an exhausted attempt restarts at 0.
   - `ThumbnailRetryUiTest` (`runComposeUiTest`, `mainClock.autoAdvance = false`):
     - set a Coil singleton `ImageLoader` whose fake `Fetcher`/interceptor fails the first URL with `HttpException(404)` and serves a 1×1 bitmap for the second;
     - assert the second URL was requested, and that a source spared by a `LocalRetryPolicy { true }` makes no automatic retry after advancing 2 s;
     - after all candidates fail, `onNodeWithContentDescription("Retry loading the thumbnail")` is displayed and clicking it requests again.
     If faking Coil in compose tests proves impractical, keep the UI test to the button and its label with a policy that never retries, and rely on `ThumbnailLoadTest` for the logic. Note this in the commit.
8. End the commit message with `Closes #213`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*ThumbnailLoadTest*' --tests '*ThumbnailRetryUiTest*' --tests '*MediaSemanticsTest*' --tests '*StringResourcesTest*' --tests '*ScreensSemanticsTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest :desktopApp:compileKotlin
```

## Risks
- Semantics: cards today clear the whole thumbnail's semantics. Moving that inside (`decorative`) must not make the badges (watched, members only, downloaded) readable. `MediaSemanticsTest` must stay green.
- Coil does not cache failures, but a failed URL under `CacheOnlyWhileBlocked` (Data saver "don't load images") fails as a cache miss. Do not retry automatically while `networkImagesBlocked` is on, or classify that case as permanent for the session.
- `remember(candidates)` resets state when the list changes, for example when the branding arrives or the quality changes. That is intended, but keep the list stable (`remember` keys), or the retries restart on every recomposition.
- A recycled lazy row cancels its retry `LaunchedEffect`; that is fine.
