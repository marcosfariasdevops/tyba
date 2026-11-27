---
id: 001.2
title: "Player: comment heat on the seek bar is one continuous curve"
wave: 001
depends_on: []
---

## Goal
Issue #251. With a handful of timestamped comments the heat over the player seek bar shows as separate narrow spikes that read as dots. Smooth the heat relative to the bar (a Gaussian of about 1.5-2 % of the bar's width, at least a few bins), draw it with quadratic curves instead of one `lineTo` per bin, and draw no curve at all when too few comments name a time to make a heat; the moment card on hover/drag keeps working with or without the curve.

## Scope
In: `commentHeat`/`smoothHeat` in sharedLogic, the heat drawing and the moment lookup in `SeekBar.kt`, tests.
Not in: `commentMoments` grouping, bookmark ticks (`marks`), chapters, segments, the compact bar.

## Files
- `sharedLogic/src/commonMain/kotlin/player/CommentTimeline.kt`
- `sharedLogic/src/commonTest/kotlin/player/CommentTimelineTest.kt`
- `sharedUI/src/commonMain/kotlin/player/SeekBar.kt`
- `sharedUI/src/jvmTest/kotlin/SeekHeatTest.kt`

## Steps
Rules for every step:
- Work only in the worktree and branch the batch gave you; never switch branches or merge.
- Commit after each step. End every commit message with `Refs #251`, except the last commit of this plan, which ends with `Closes #251`.
- Before each commit run `flock /tmp/tyba-gradle.lock ./gradlew spotlessApply` (the gate holds every touched Kotlin file to ktlint).
- Comments: KDoc on new declarations; an inline comment only as `// why: <reason>` when the reason is not obvious. No commented-out code, no TODOs.
- Strings: a new UI string goes into the named area file in all three of `sharedUI/src/commonMain/composeResources/values/`, `values-pt/` (Brazilian Portuguese) and `values-zh/` (Simplified Chinese). Never write `\'` (StringResourcesTest fails on it).
- Settings are read and written with `pref`, `set` or `rememberPref` on a `Pref`; never add a function that only forwards to a public Pref (`PrefTest.noFunctionOnlyForwardsToAPublicPref`).
- Do not edit STATE.md, CHANGELOG.md, ARCHITECTURE.md or anything in `docs/features/`.
- Run Gradle only as `flock /tmp/tyba-gradle.lock ./gradlew ...`, with targeted tasks; never the full `check`.

### Where things are today (verified)
- `CommentTimeline.kt` (package `io.gitlab.marcosfariasdev.tyba.sharedlogic.player`): `commentHeat(comments, durationMillis, bins): FloatArray` counts, per bin, the comments naming 1 or 2 times (`momentTimes`); `smoothHeat(heat)` convolves with the fixed 7-bin `KERNEL = 1-2-4-6-4-2-1`; `commentMoments(comments, durationMillis, slots)` groups moments for the hover card.
- `SeekBar.kt`: `HEAT_BINS = 160`, `HEAT_SLOTS = 120`; `val heat = remember(comments, end, compact, enabled) { if (compact || !enabled) null else smoothHeat(commentHeat(comments, end, HEAT_BINS)).takeIf { h -> h.any { it > 0f } } }`; `val moments = remember(comments, end, heat != null) { if (heat == null) emptyList() else commentMoments(...) }`; `rise` animates only when `using && heat != null`; the curve is a `Path` with `lineTo(i * step, base - v / top * amp)` per bin; the `MomentCard` shows when `d != null && heat != null && rise > 0.5f`.
- `CommentTimelineTest.smoothingSpreadsAPeakAndKeepsTheLength` pins the old kernel (6 at the peak, 4, 1); it must change with the new smoothing.
- `SeekHeatTest.hoveringNearAPeakShowsItsComments` uses ONE comment and expects the moment card; it must keep passing (so moments must not depend on the curve).

### 1. Tests first (red), in `CommentTimelineTest.kt`
Against this new API in `CommentTimeline.kt`:
```kotlin
/** Fewer comments naming a time than this draw no heat curve, only the moments (#251). */
public const val HEAT_MIN_COMMENTS: Int = 3
/** [heat] smoothed with a Gaussian of [sigmaBins] bins (cut at 3 sigma), the same length; a single spike becomes one wide hump. */
public fun smoothHeat(heat: FloatArray, sigmaBins: Float): FloatArray
/** The heat curve for [bins] bins: [commentHeat] smoothed with sigma = max(3 bins, 1.75 % of [bins]); null when fewer than [HEAT_MIN_COMMENTS] comments name a time before [durationMillis]. */
public fun heatCurve(comments: List<Comment>, durationMillis: Long, bins: Int): FloatArray?
```
Replace `smoothingSpreadsAPeakAndKeepsTheLength` with:
- `aSingleSpikeBecomesOneWideHump`: a 160-bin array with one 1f at index 80, `smoothHeat(it, 3f)`: same length, the maximum is at 80, values fall strictly on both sides out to at least 6 bins away (no zero bin within ±6 of the peak), and there is exactly one local maximum.
- `twoCloseCommentsMergeIntoOneHump`: spikes at 78 and 82 with sigma 3 give one local maximum, between them.
- `fewCommentsDrawNoCurve`: `heatCurve` of two comments each naming one time is null; of three it is non-null with 160 bins; a chapter-list comment (3+ times) does not count towards the threshold.
- `theCurveScalesWithTheBar`: for 160 bins and one hot spot among 3 comments at the same time, the hump's width at half its peak is at least 2 * 1.17 * 3 bins (the half-maximum width of a Gaussian is 2.355 sigma; allow rounding).
In `SeekHeatTest.kt` keep the three existing tests unchanged; they must still pass.

### 2. Logic (green)
- `smoothHeat(heat, sigmaBins)`: build a normalised-or-not Gaussian kernel `exp(-(k*k) / (2*sigma*sigma))` for `k` in `-ceil(3 sigma)..ceil(3 sigma)`, convolve with zero padding (as the old one did). The old one-argument `smoothHeat` and `KERNEL` go (nothing else uses them; check with a search).
- `heatCurve`: count the comments that name at least one time before the end (the same `momentTimes` rule as `commentHeat`); below `HEAT_MIN_COMMENTS` return null; else `smoothHeat(commentHeat(...), maxOf(3f, bins * 0.0175f))`.

### 3. `SeekBar.kt`
- `val heat = remember(comments, end, compact, enabled) { if (compact || !enabled) null else heatCurve(comments, end, HEAT_BINS) }`; drop the now-unused imports.
- `val moments = remember(comments, end, compact, enabled) { if (compact || !enabled) emptyList() else commentMoments(comments, end, HEAT_SLOTS) }` (independent of the curve).
- `rise` animates to 1 when `using && (heat != null || moments.isNotEmpty())`; the curve is drawn only when `heat != null`; the `MomentCard` condition drops `heat != null`.
- Draw the curve smooth: `moveTo(0f, base)`, then for each bin a `quadraticTo` (Compose `Path.quadraticTo`, formerly `quadraticBezierTo`) with the bin's point as the control point and the midpoint to the next bin's point as the end, then `lineTo(w, base)` and `close()`. Keep the clip that paints the played part.

### 4. Look at it (optional)
If you can, screenshot the bar with a few comments with the verify-tyba journey; not part of acceptance.

## Acceptance
```sh
flock /tmp/tyba-gradle.lock ./gradlew :sharedLogic:jvmTest --tests '*CommentTimelineTest*'
flock /tmp/tyba-gradle.lock ./gradlew :sharedUI:jvmTest --tests '*SeekHeatTest*' --tests '*NearestMomentTest*'
```

## Risks
- `Path.quadraticTo` vs `quadraticBezierTo`: use whichever the Compose 1.12 API in the catalog offers without a deprecation warning.
- A very long video with 160 bins keeps the same sigma in bins, so the hump is always about 3.5 % of the bar wide; that is the intent.
