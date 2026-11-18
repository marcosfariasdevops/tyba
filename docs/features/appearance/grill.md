# Grill: appearance

Request (pt-BR, paraphrased): add an Appearance section to Settings that gathers every screen's display settings (feed is a grid, playlist is a list, ...) in one place. Add a theme option: the default theme is dynamic colours on Android and Linux; more variations later. Check whether high contrast must be yellow.

## Facts (from the repo)

- Per-screen layout: `core/src/commonMain/kotlin/library/FeedDensity.kt` (`LayoutScreen`: FEED, HISTORY, DOWNLOADS, BROWSE, CHANNEL, REMOTE_PLAYLIST, PLAYLISTS, PLAYLIST, SUBSCRIPTIONS, GROUPS; `device.*` settings; CHANNEL and REMOTE_PLAYLIST fall back to BROWSE). UI: `LayoutAction` / `LayoutPanel` in `ui/src/commonMain/kotlin/Media.kt`; the panel's column slider needs a window width.
- Settings: `SettingsCategory` / `SettingsSection` in `ui/src/commonMain/kotlin/SettingsScreen.kt`; helpers `SettingRow`, `ChoiceRow`, `SwitchRow`.
- Theme: `ui/src/commonMain/kotlin/Theme.kt`. The app is dark-only (`TybaDark`). `TybaHighContrast` is black/white with a lilac accent. High contrast is a synced switch in Accessibility (`library.highContrast()`, `App.kt:96`). Tests: `ui/src/jvmTest/kotlin/AccessibilityThemeTest.kt`, `HighContrastTest.kt`.
- minSdk 26. Locales: `values`, `values-pt`, `values-zh` under `ui/src/commonMain/composeResources/`.

## High contrast and yellow (checked)

No standard requires yellow. WCAG 2.x sets contrast ratios only (4.5:1 AA, 7:1 AAA, 1.4.6). Material 3 contrast levels and Android's high-contrast text do not use yellow, and GNOME HighContrast is black and white. The idea comes from Windows' legacy "High Contrast Black", which has yellow links. Yellow on black is a common low-vision preference, so the user chose it anyway (decision 3).

## Decisions

1. Appearance category in Settings lists every `LayoutScreen`'s layout. The bar's layout buttons stay; both edit the same stored setting.
2. Theme: palette Dynamic (default) or Tyba (current purple). Mode Light / Dark / Follow system, which is new: the app needs a light Tyba scheme. Android 12+ uses `dynamic{Light,Dark}ColorScheme`; below API 31 it falls back to Tyba. Linux reads `accent-color` and `color-scheme` from the xdg-desktop-portal Settings interface (`org.freedesktop.appearance`) and generates the scheme from the accent seed. With no accent or no portal it falls back to Tyba.
3. High contrast stays the Accessibility switch and overrides the palette and mode. Its accent becomes yellow on black, replacing lilac: primary and containers yellow, black on them. It must keep 7:1.

## Assumptions (planner applies)

- High contrast is always dark (black/yellow), even when mode is Light.
- Mode default: Follow system. Palette default: Dynamic.
- Theme settings are per device (`device.` prefix, kept out of backups) like layouts, because the system accent and light/dark are per device.
- Appearance layout rows: per screen, a grid/list choice plus "Auto" or a fixed column count (1..`FEED_MAX_GRID` / `FEED_MAX_LIST`). The slider's window-width cap applies only in the bar dialog. A stored count larger than fits is already clamped by `columnsFor`.
- A seed-to-scheme library is allowed if Apache-2.0 or MIT (e.g. materialkolor); record it in an ADR or a note in ADR 0001. A DBus client for the portal is allowed on the same terms, or call `gdbus` / `busctl` if that is simpler and robust. Desktop picks up accent changes on the portal's `SettingChanged` signal when cheap, else at start.
- Follow system on desktop uses the portal `color-scheme` (1 = dark, 2 = light, 0 = no preference: dark).
