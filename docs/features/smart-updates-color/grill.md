# Grill: smart updates and color correction

Request (pt-BR, paraphrased): implement smart updates and color correction, and start.

No new grilling round: both items were settled in the November 2026 feedback wayfinder (#3). The decisions below are copied from the issue resolutions and ADR 0014; they are authoritative.

## Items

- Smart updates: [[Performance] Smart updates under heavy load](https://gitlab.com/marcosFariasDev/tyba/-/work_items/19) (#19, closed as grilling; implementation has no issue yet).
- Color correction: [[Accessibility] Color-blind themes](https://gitlab.com/marcosFariasDev/tyba/-/work_items/5) (#5), [ADR 0014](../../adr/0014-color-correction.md).
- Glossary terms: Watch tier, Upload cadence, Heavy load, Smart updates, Color correction, Correction scope, Color plate (`GLOSSARY.md`).

## Facts (from the repo)

- Per-extension pacing: `core/src/commonMain/kotlin/extension/RateLimit.kt` (`Pacer`, Auto backs off on refusals).
- Feed refresh: `core/src/commonMain/kotlin/library/Feed.kt` refreshes all subscriptions every time, no priority. Feed is filtered/paged in SQL since #18 (`perf/feed-sql`).
- `history.creatorId` links views to channels. Image quality: `core/src/commonMain/kotlin/extension/Images.kt`, Data saver: `core/.../library/DataSaver.kt`, `ui/.../DataSaverSettings.kt`.
- Accessibility settings: `core/.../library/Accessibility.kt`, `ui/.../Accessibility.kt`, `ui/.../AccessibilitySettings.kt`; theme `ui/.../Theme.kt`, high contrast tests `ui/src/jvmTest/kotlin/HighContrastTest.kt`.
- Desktop player is mpv (`desktop/src/jvmMain/kotlin/player`). Flatpak manifest in `packaging/flatpak`.

## Decisions: smart updates (#19)

1. **Watch tiers** per subscription, from history: Frequent = watched in the last 30 days (score weights recent views), Occasional = within 6 months, Rare = the rest, including fresh imports. Refresh walks tiers in that order.
2. **Cadence per tier**, editable in Settings > Updates: Frequent every refresh, Occasional at most every 6 h, Rare at most daily. Pull-to-refresh follows it; "Refresh all" in the menu forces everything, still paced.
3. **Upload cadence**: typical gap = median gap between the channel's known uploads (lives and premieres count). The channel is skipped until 2/3 of that gap has passed since its last upload (monthly channel → ~20 days), then follows its tier cadence until a new upload lands. Fewer than 3 known uploads → tier only. Never more than 30 days without a check. Always refreshed regardless: opening the channel page, "Refresh all", a new subscription.
4. **Heavy load** (per source): on when the source has more than ~300 subscriptions, or the `Pacer` backed off repeatedly / more than 10% of the round's calls failed. While on: avatars and categorizing are deferred behind the refresh at a low pace and only for refreshed channels; thumbnails drop one quality step (bandwidth and RAM; not presented as fixing rate limits); Data saver choices stay the ceiling.
5. **User notice**: a quiet strip atop the feed while heavy load is on ("Updating slowly so YouTube isn't overloaded: 1,240 of 2,000 channels, most watched first"); tapping it opens the stats. A rate-limited subscription shows "Source limit, retrying at 14:30", not a failure.
6. **Settings > Updates**: Smart updates toggle (on by default), tier cadences, per-source stats (subscriptions per tier, calls and refusals in the last 24 h, current pace, last full refresh, failures, channels skipped by cadence last round, and a per-channel line "posts every ~30 days, next check in 12 days"). The per-extension rate limit stays on the extension page; Updates links to it.
7. **After an import**: heavy load starts at once (size trigger), the feed fills at the paced rate in the import file's order, avatars are fetched only for channels on screen.
8. Smart updates off = today's behaviour (every subscription every refresh, paced by the `Pacer`).

## Decisions: color correction (#5, ADR 0014)

1. **Shape**: accessibility setting *Color correction* over the current theme (Dynamic/Tyba, light/dark). High contrast overrides it: control disabled with hint "High contrast replaces color correction"; the choice is kept.
2. **Types**: Off, Protanopia, Deuteranopia, Tritanopia, separate daltonization matrices. No achromatopsia.
3. **Intensity**: light / medium (default) / strong, below the plates; plates update with it.
4. **Picker**: one generated dot plate per type (no copied Ishihara plates), a different number on each, drawn in the colors that type confuses and rendered through that option's correction, plus the type's name (what screen readers announce) and the hint "Pick the plate where the number is clearest".
5. **Scope**: *App colors* (default, everywhere): theme color roles, segment colors, live red; user-picked segment colors win over corrected defaults. *Whole app*: also thumbnails, avatars and video (window color filter via `graphicsLayer { colorFilter }`; video via an mpv `glsl-shaders` shader generated from type and intensity, swapped live; keeps zero-copy hwdec).
6. **Per platform**:
   - Android: read `Settings.Secure` `accessibility_display_daltonizer_enabled` / `accessibility_display_daltonizer` (no permission); show "On: <type>" / "Off" and a button to the system setting; no Whole app.
   - Windows: read `HKCU\Software\Microsoft\ColorFiltering` `Active` / `FilterType`; same as Android. Values are undocumented: if unreliable, Windows falls back to the macOS treatment.
   - macOS: state unreadable; both scopes plus a note that macOS has Color Filters (do not use both) and a button to open them.
   - KDE Plasma 6: read `kwinrc` `[Plugins] colorblindnesscorrectionEnabled` and `[Effect-colorblindnesscorrection] Mode`; like Android when on. Flatpak gets `--filesystem=xdg-config/kwinrc:ro`.
   - GNOME and other Linux desktops: no OS correction, both scopes.
   - With OS correction detected on, App colors stays available with a warning that using both distorts colors (no block).
7. **Info card**: a "?" button next to the setting opens a card listing which systems have their own correction, whether Tyba can read its state on each, and what each scope does.
8. **Non-color cues** stay on for everyone (WCAG 1.4.1). Only SponsorBlock segments on the seek bar (and their swatches in Integrations) need a new non-color signal; also check that error states (`colorScheme.error` uses) each carry text or an icon.

## Assumptions

- Color correction settings are synced like the other accessibility settings (no `device.` prefix); smart-updates cadences are synced too, stats are local.
- The segment non-color signal is the planner's design call (a per-category pattern or glyph); keep it legible at seek-bar height.
- Strings go in every locale dir present (`values`, `values-pt`, `values-zh`).
- The two items are independent; the planner may run them in parallel waves.
- Windows registry mapping cannot be verified here: implement the reader with the documented-by-observation mapping and unit-test the parsing; note it as unverified.
