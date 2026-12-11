# 0160: Adaptive Material Design 3 Expressive player controls

Status: accepted, 2026-12-11. Supersedes [0159](0159-floating-player-hud-and-fullscreen-drawer.md), amends the Bar and Options points of [0056](0056-player-bar-and-details.md), and restores the edge-to-edge gradient top bar chrome of [0073](0073-player-back-in-the-video-bar.md). Issue #605.

## Context
ADR 0159 introduced floating translucent dark-glass capsules and a glass side drawer inspired by non-Material desktop players. While functional improvements such as flanking timestamps with a remaining-time toggle, balanced 3-zone bottom layout, and in-fullscreen controls/panel access worked well, the glass capsule aesthetic diverged from `tyba`'s adaptive Material Design 3 Expressive design language across the rest of the app.

## Decision
- **Edge-to-edge gradient scrims with M3 Expressive controls:** replace the floating glass capsules (`0xB8111118` + 1 dp border) with edge-to-edge top and bottom vertical gradient scrims (solid black under high-contrast accessibility) hosting Material Design 3 Expressive controls (`FilledIconButton` Play/Pause with animated corner morphing between circle and rounded square, `FilledTonalIconButton` transport skips, tonal `Surface` chapter pill using `secondaryContainer`, and M3 tonal feedback/status pills). The bottom bar keeps overflow unclipped above its bounds so `SeekBar` frame previews, moment cards, and comment heat curves still render cleanly.
- **Timestamps, remaining time, and finish time:** keep current position / `Live` chip on the left and total duration on the right of `SeekBar`; tapping the right timestamp toggles between total duration and `-remaining · Ends at HH:MM` (adjusted for the current playback speed).
- **Quick skip and balanced transport:** add `-10 s` / `+10 s` quick skip buttons alongside Previous/Play/Next in the compact center transport overlay and in the expanded bottom bar's center zone (hidden on live streams).
- **Adaptive fullscreen and theater panel:** in fullscreen and theater modes, replace the translucent glass drawer with an adaptive Material 3 surface using `surfaceContainer` and `ConnectedTabs` (`Options`, `Subtitles`, `Chapters`, `Queue`): a docked M3 Side Sheet on medium and expanded widths (`>= 600 dp`) and a native M3 `ModalBottomSheet` on compact widths (`< 600 dp`). Outside fullscreen and theater, `Options` keeps its `DropdownMenu` / `ModalBottomSheet` behavior and `SidePanel` remains in `SupportingPaneScaffold`.
- **Expanded video and playback controls:**
  - **Video scale / aspect ratio & pinch-to-zoom:** `Fit`, `Fill / Crop`, and `Stretch` modes implemented across `Media3Engine`/`AndroidPlayerPlatform` and `MpvEngine`, switchable from Options, the expanded bottom bar, or a touch pinch gesture (`Gesture.PINCH_ZOOM`).
  - **Hold-to-speed:** holding on the video (`Gesture.HOLD_SPEED`) temporarily plays at `2×` (or `3×` if already `>= 2×`) with a top-center M3 tonal indicator pill, restoring the previous speed on release without overwriting the saved speed preference.
  - **Lock controls:** a Lock button in the top bar hides the overlay and ignores playback taps/drags while locked, leaving only a bottom M3 tonal Unlock button when tapped.
  - **Expressive speed picker:** drill-in panel with a continuous `0.05×` slider (`0.25×..3.0×`), `-0.05×` / `+0.05×` steppers, and quick preset `FilterChip`s.
  - **A–B Loop:** set A, set B, and clear segment loop inside Options with visual A/B markers and range highlight on `SeekBar`, automatically seeking back to A when playback reaches B.
  - **Volume boost:** `100%..200%` multiplier backed by `volume-max=200` on `libmpv` and `LoudnessEnhancer` on `Media3`.
  - **Subtitle appearance & delay:** text size scale (`75%..175%`), background opacity (`0%..100%`), and subtitle delay adjustment (`-10 s..+10 s` in `libmpv`, `0..+10 s` via delayed cue emission on Android Compose subtitle overlay), accessible in the Subtitles tab and Options.

## Alternatives
- **Keep ADR 0159's floating glass capsules:** inconsistent with the rest of `tyba`'s Material Design 3 Expressive surface and color system.
- **Revert strictly to ADR 0056 without its new features:** loses flanking timestamps, balanced 3-zone transport, in-fullscreen access to chapters/queue/options, and the new video/audio/subtitle controls.

## Consequences
- `PlayerHud.kt` replaces floating glass shapes and colors with M3 Expressive scrims, tonal surfaces, morphing Play/Pause, `HudOverlayPanel` (Side Sheet vs `ModalBottomSheet`), `HudLockedOverlay`, and `HudStatusPill`.
- `PlayerEngine`, `Controller`, `Media3Engine`, `AndroidPlayerPlatform`, and `MpvEngine` gain scale mode, volume boost, subtitle appearance/delay, and A–B loop support.
- `Gesture` adds `HOLD_SPEED` and `PINCH_ZOOM`, configurable in Settings > Watching & listening > Gestures.
