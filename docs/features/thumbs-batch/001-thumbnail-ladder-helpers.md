---
id: 001.4
title: Core helpers for display-time thumbnail picking and sparing the source
wave: 001
depends_on: []
---

## Goal
Issue #213 (grill Q2 and Q3), core helpers the UI uses in 002.1:
1. the ordered list of stored sizes to try, the pick for the current quality first, then each smaller one;
2. a Flow of the thumbnail quality that applies now for a source (setting, Data saver when metered, heavy-load step-down);
3. whether automatic image retries must wait for a source (heavy load or a source limit).

## Scope
In: `extension/Images.kt`, `library/HeavyLoad.kt`, `library/SubscriptionDao.kt` and tests.
Not in: entities and storage (001.2), the UI, `DataSaver.kt` (only read).

## Files
- `core/src/commonMain/kotlin/extension/Images.kt`
- `core/src/commonMain/kotlin/library/HeavyLoad.kt`
- `core/src/commonMain/kotlin/library/SubscriptionDao.kt`
- `core/src/commonTest/kotlin/extension/ImagesLadderTest.kt` (new)
- `core/src/commonTest/kotlin/library/HeavyLoadTest.kt`

## Steps
Context:
- `pickImage(sizes, kind, q)` picks the width closest to `kind.targets[q.ordinal]`, or the widest for ORIGINAL, and returns null for empty sizes.
- `ImageQuality.stepDown()`, `ImagePrefs.underHeavyLoad()` and `Library.isHeavyLoad(source)` are in `HeavyLoad.kt`; `heavyNow` returns false for `RSS_SOURCE`.
- `DataSaver.kt` has `Library.meteredImageQuality()` and `currentImagePrefs()`; `Library.metered` is a `MutableStateFlow<Boolean>`.
- `Subscription.sourceLimitRetryAt()` (`SmartUpdates.kt`) parses `lastError` with the prefix `source-limit@`.
- Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step. After the last gradle run: `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`.

1. In `Images.kt`:
   ```kotlin
   /** The URLs of [sizes] to try in order: the pick for [q], then each narrower width, widest first, then sizes without a width; empty when [sizes] is. A permanent failure moves to the next. */
   public fun imageLadder(sizes: List<SizedImage>, kind: ImageKind, q: ImageQuality): List<String>
   ```
   The result is distinct and never contains wider sizes than the pick (the user's quality is the ceiling). `ImagesLadderTest`:
   - sizes 320, 640 and 1280 at MEDIUM give [640, 320];
   - ORIGINAL gives [1280, 640, 320];
   - LOW gives [320];
   - no widths gives the list order;
   - empty gives empty;
   - duplicated URLs appear once.
2. In `HeavyLoad.kt`:
   ```kotlin
   /** The thumbnail quality that applies now to [source]'s images: the setting, the Data saver one while metered, one step lower under heavy load (as the fetch does). */
   public fun Library.thumbnailQuality(source: String): Flow<ImageQuality> =
       combine(imagePrefs(), meteredImageQuality(), metered, sourceStats(source)) { base, saver, m, stats ->
           val q = (if (m) saver[ImageKind.THUMBNAIL] else null) ?: base[ImageKind.THUMBNAIL]
           if (heavyNow(source, { stats }, { 0 })) q.stepDown() else q
       }
   ```
   It uses only the stored heavy flag, which the last round sets from the subscription count too, so the flow does not count subscriptions.
3. Sparing the source.
   - `SubscriptionDao`: `@Query("SELECT lastError FROM subscriptions WHERE source = :source AND lastError LIKE 'source-limit@%'") public suspend fun sourceLimitErrors(source: String): List<String>`.
   - `HeavyLoad.kt`:
     ```kotlin
     /** Automatic image retries wait while [source] is under heavy load or a source limit has not lifted yet (grill #213 Q2); a tap always retries. */
     public suspend fun Library.sparesImages(source: String): Boolean
     ```
     It is `isHeavyLoad(source)` or any `sourceLimitErrors(source)` parsing (through `Subscription`-free code: `removePrefix("source-limit@").toLongOrNull()`) to a time after `clock()`.
     Reuse the prefix constant: make `SOURCE_LIMIT_PREFIX` in `SmartUpdates.kt` internal if needed. That one-word visibility change in `SmartUpdates.kt` is allowed.
4. Tests in `HeavyLoadTest`:
   - `thumbnailQualityStepsDownUnderHeavyLoad`: set `sourceStatsPref("ext")` to heavy and quality to HIGH, which gives MEDIUM; RSS is never stepped down;
   - `thumbnailQualityUsesSaverWhenMetered`: `metered.value = true` with the saver set to LOW gives LOW;
   - `sparesImagesOnSourceLimit`: a subscription with `lastError = sourceLimitError(clock() + 60_000)` gives true; a past retry time gives false; heavy stats give true.
5. End the commit message with `Closes #213`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*ImagesLadderTest*' --tests '*HeavyLoadTest*' --tests '*SmartUpdatesTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:compileAndroidMain
```

## Risks
- If the `testLibrary()` clock is fixed, use it for the "after now" checks instead of the wall clock.
- `combine` over four flows is typed; keep it at four or fewer.
