---
id: 001.3
title: Read the Linux accent colour and colour scheme from the xdg-desktop-portal
wave: 001
depends_on: []
---

## Goal
Grill decision 2, desktop side: read `accent-color` and `color-scheme` from the portal's Settings interface (namespace `org.freedesktop.appearance`) and follow `SettingChanged`, as a `Flow` the desktop theme (002.1) turns into colours. No portal, no `gdbus` or no accent means "nothing": the theme falls back to Tyba.

## Scope
In: a JVM-only `Portal.kt` that runs `gdbus`, parses its output, and exposes `portalAppearance(): Flow<PortalAppearance>`; parser tests.
Not in: turning the accent into a colour scheme (`seedScheme`, 001.2), the `expect`/`actual` that feeds `TybaTheme` and `App.kt` (002.1), Android, any Flatpak permission (the portal is reachable from every sandbox).

## Files
- `ui/src/jvmMain/kotlin/Portal.kt` (new)
- `ui/src/jvmTest/kotlin/PortalTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/appearance/grill.md`, `ui/src/jvmMain/kotlin/SystemMotion.jvm.kt` (the existing pattern: a CLI via `ProcessBuilder` on `Dispatchers.IO`, timeouts, any failure means the default; a pure `parse*` function tested in `AccessibilityThemeTest`). Portal facts (xdg-desktop-portal Settings, `org.freedesktop.portal.Settings` on bus name `org.freedesktop.portal.Desktop`, path `/org/freedesktop/portal/desktop`):
- `ReadOne(namespace, key)` (interface version 2) returns the value; older portals only have `Read`, which wraps it in one more variant.
- `color-scheme`: `uint32` 0 = no preference, 1 = prefer dark, 2 = prefer light.
- `accent-color`: `(ddd)` sRGB in 0..1; any component outside 0..1 means "no accent".
- `SettingChanged(namespace, key, value)` is a signal on the same object.
- Typical `gdbus` output: `gdbus call --session --dest org.freedesktop.portal.Desktop --object-path /org/freedesktop/portal/desktop --method org.freedesktop.portal.Settings.ReadOne org.freedesktop.appearance color-scheme` prints `(<uint32 1>,)`; for `accent-color` `(<(0.2078, 0.5176, 0.8941)>,)`; via `Read` `(<<uint32 1>>,)`. `gdbus monitor --session --dest org.freedesktop.portal.Desktop --object-path /org/freedesktop/portal/desktop` prints lines like `/org/freedesktop/portal/desktop: org.freedesktop.portal.Settings.SettingChanged ('org.freedesktop.appearance', 'color-scheme', <uint32 2>)`. Verify the exact format on this machine before writing the parser (`gdbus` is installed here); if a key is unset the call fails with `org.freedesktop.portal.Error.NotFound`.

Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Git: `mst start feat/appearance-001.3 --wt`, commit per step.

1. `Portal.kt` (package `io.gitlab.marcosfariasdev.tyba.ui`, all `internal`):
   ```kotlin
   /** The desktop's appearance as the portal reports it: [accent] null = none; [colorScheme] 0 none, 1 dark, 2 light. */
   internal data class PortalAppearance(val accent: Color? = null, val colorScheme: Int = 0)
   internal fun parseColorScheme(output: String): Int?            // "(<uint32 1>,)", "(<<uint32 1>>,)", "<uint32 1>" → 1; anything else → null
   internal fun parseAccent(output: String): Color?                // "(<(0.2, 0.5, 0.8)>,)" and the Read form → Color(r, g, b); a component outside 0..1, or garbage → null
   internal fun parseSettingChanged(line: String): Pair<String, String>?  // a monitor line for namespace org.freedesktop.appearance → (key, value text after the key), else null
   ```
   Parse with regexes: colour scheme `uint32\s+(\d+)`; accent `\(\s*([-\d.eE]+)\s*,\s*([-\d.eE]+)\s*,\s*([-\d.eE]+)\s*\)`. `Color(r.toFloat(), g.toFloat(), b.toFloat())` from `androidx.compose.ui.graphics.Color`.
2. `Portal.kt`, reading: `private fun gdbus(vararg args: String): String?` runs `gdbus` with a 2 s timeout, returns stdout on exit 0, else null (and `destroy()`s a hung process); any exception → null. `private fun readOne(key)` tries `ReadOne`, then `Read` when `ReadOne` fails. `internal fun readPortalAppearance(): PortalAppearance` = both keys, defaults for misses.
3. `Portal.kt`, following: `internal fun portalAppearance(): Flow<PortalAppearance> = callbackFlow { ... }.flowOn(Dispatchers.IO)`:
   - send `readPortalAppearance()` first;
   - then start `gdbus monitor ...` (`ProcessBuilder`, stderr discarded), read its stdout lines on the IO dispatcher; on a `parseSettingChanged` hit for `color-scheme` or `accent-color`, update the current value (parse the value text with `parseColorScheme`/`parseAccent`; an unparsable accent clears it) and send it;
   - `awaitClose { process.destroy() }`; if the monitor cannot start or ends, keep the last value and just wait for close (no retry loop).
   - `// why:` comment: `gdbus` from the runtime instead of a DBus library (ADR 0001 addendum, 001.2); start-up read plus the signal, so an accent change shows without a restart.
   Use `distinctUntilChanged()` on the result.
4. `PortalTest.kt` (plain tests): `parseColorScheme` for `(<uint32 1>,)` → 1, `(<<uint32 2>>,)` → 2, `(<uint32 0>,)` → 0, `""` → null, `Error: GDBus.Error:org.freedesktop.portal.Error.NotFound: ...` → null; `parseAccent` for `(<(0.2078, 0.5176, 0.8941)>,)` → that colour (compare `red`/`green`/`blue` with 0.01 tolerance), the `Read` form `(<<(1.0, 0.0, 0.5)>>,)`, `(<(-1.0, -1.0, -1.0)>,)` → null (GNOME's "unset"), garbage → null; `parseSettingChanged` for the sample monitor line above → `("color-scheme", "<uint32 2>")`, for an accent line → `("accent-color", "<(0.1, 0.2, 0.3)>")`, for another namespace (`'org.gnome.desktop.interface'`) → null. Plus one smoke test: `readPortalAppearance()` returns without throwing within 5 s (`withTimeout` in `runBlocking`), whatever the machine has.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*PortalTest*'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:compileKotlinJvm :desktop:compileKotlinJvm
grep -q 'org.freedesktop.appearance' ui/src/jvmMain/kotlin/Portal.kt
grep -q 'SettingChanged' ui/src/jvmMain/kotlin/Portal.kt
```

## Risks
- `gdbus` must exist inside the Flatpak (`org.freedesktop.Platform` 26.08). If `flatpak` and the runtime are installed, check with `flatpak run --command=sh org.freedesktop.Platform//26.08 -c 'command -v gdbus'`; if it is missing, also try `dbus-send --session --print-reply --dest=org.freedesktop.portal.Desktop /org/freedesktop/portal/desktop org.freedesktop.portal.Settings.ReadOne string:org.freedesktop.appearance string:color-scheme` and support that output too (`uint32 1`, `double 0.2`), and say which one shipped in the commit message. Without either, the app just uses Tyba.
- Old portals (before `ReadOne`) and desktops without an accent (GNOME before 47, many WMs) are normal: they must give `PortalAppearance()` quietly, with nothing logged per frame.
- The monitor process must die with the flow; a leaked `gdbus monitor` per recomposition would pile up. 002.1 collects this flow once (`remember`).
- Do not edit `Theme.kt`, `SettingsScreen.kt`, `Media.kt`, `App.kt`, `SystemMotion.jvm.kt`, build files or strings (001.1 and 001.2 own them in this wave).
