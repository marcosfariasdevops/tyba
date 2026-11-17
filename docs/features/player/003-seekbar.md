---
id: 003.2
title: UI - seek bar with chapters, skip segments, buffer and live window
wave: 003
depends_on: [001.1]
---

## Goal
A stateless seek bar for the player and mini-player: played, buffered, chapter gaps and colored skip segments on the track (PRD § Player, grill §5), drag or tap to seek with a time + chapter label while dragging, and a live window (DVR) where the start is `seekableStartMillis`.

## Scope
In: `SeekBar.kt` (composable plus small internal helpers other player files reuse) and its strings.
Not in: where it is placed (004.1, 004.3), controller calls (the caller passes `onSeek`), tests (no UI tests, PRD).

## Files
- `ui/src/commonMain/kotlin/player/SeekBar.kt`
- `ui/src/commonMain/composeResources/values/strings_seekbar.xml`

## Steps
Context: `:ui`, package `io.gitlab.marcosfariasdev.tyba.ui.player`, Material 3, every user-visible string in `strings_seekbar.xml` with keys prefixed `seekbar_` (`Res.string.*` from `io.gitlab.marcosfariasdev.tyba.ui.resources`). Models: `io.gitlab.marcosfariasdev.tyba.extensionapi.{Chapter(title, startSeconds), Segment(startSeconds, endSeconds, category), SegmentCategory}`. Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`. Commit per step.

1. Helpers (`internal`, top level in `SeekBar.kt`; 004.1 and 004.3 use them):
   - `fun formatTime(ms: Long): String`: `h:mm:ss` when ≥ 1 h, else `m:ss`; negative → `0:00`.
   - `fun chapterAt(positionMillis: Long, chapters: List<Chapter>): Chapter?`: last chapter with `startSeconds * 1000 <= position` (chapters sorted by start first).
   - `fun segmentColor(c: SegmentCategory): Color`: one fixed color per category (sponsor green `0xFF00D400`, intro cyan `0xFF00FFFF`, outro blue `0xFF0202ED`, selfpromo yellow `0xFFFFFF00`, interaction purple `0xFFCC00FF`, preview light blue `0xFF008FD6`, filler violet `0xFF7300FF`).
   - `fun segmentLabel(c: SegmentCategory): StringResource` (strings `seekbar_segment_sponsor` … "Sponsor", "Intro", "Outro", "Self-promotion", "Interaction reminder", "Preview", "Filler"); 004.1 uses it for the "Skipped: sponsor" toast.
2. `@Composable fun SeekBar(positionMillis: Long, durationMillis: Long?, bufferedMillis: Long, chapters: List<Chapter>, segments: List<Segment>, onSeek: (Long) -> Unit, modifier: Modifier = Modifier, seekableStartMillis: Long = 0, compact: Boolean = false)`.
   - Range = `seekableStartMillis..durationMillis`; with an unknown or zero duration draw an empty, disabled track.
   - Draw with `Canvas` (height 4 dp, 2 dp in `compact`; touch target 32 dp tall, 4 dp in compact which is display only): inactive track (`onSurface` 24 % alpha), buffered (`onSurface` 48 %), played (`primary`), segments as `segmentColor` spans over the track, chapter boundaries as 2 dp gaps (draw the background color at each chapter start except 0), a thumb circle (6 dp radius) when not compact.
   - Input (not compact): `pointerInput` with `detectTapGestures { onSeek(...) }` and `detectHorizontalDragGestures` keeping a local `dragFraction` state; call `onSeek` on drag end; while dragging show a small label above the thumb with `formatTime` of the drag position and the `chapterAt` title.
   - Keyboard and accessibility: `Modifier.semantics { progressBarRangeInfo = ProgressBarRangeInfo(...); setProgress { onSeek(...); true } }` and a content description from `seekbar_description` ("Seek bar").
3. No `Text("literal")`; every string via `stringResource`.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :ui:compileAndroidMain
! grep -nE 'Text\("[A-Za-z]' ui/src/commonMain/kotlin/player/SeekBar.kt
```

## Risks
- Only this file and its strings: the player screen, mini-player and `App.kt` belong to other plans.
- Two gesture detectors in one `pointerInput` block do not both run; use two chained `pointerInput` modifiers.
