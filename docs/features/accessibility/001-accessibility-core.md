---
id: 001.1
title: Accessibility settings model, theme hook and ui test harness
wave: 001
depends_on: []
---

## Goal
Lay the shared base for high contrast (002.2), reduced motion (003.1) and the accessibility dialog/settings (002.3): synced settings in core, one `LocalAccessibility` the whole UI reads, the theme switching its motion scheme, the system "remove animations" signal on Android and desktop, and a `:ui:jvmTest` source set with a test host so later plans can write Compose semantics tests.

## Scope
In: core settings (`accessibility.highContrast`, `accessibility.animations`), the ui `Accessibility` state + `LocalAccessibility`, `Modifier.contrastOutline`, system reduced-motion detection (expect/actual), `TybaTheme` taking the state and using a no-motion scheme when reduced, `App.kt` wiring, `ui` jvmTest dependencies and a reusable `TestHost`.
Not in: the high-contrast colour scheme (002.2: until then `highContrast` only changes `contrastOutline`), the dialog/button/Settings section (002.3), per-component motion changes (003.1), any strings.

## Files
- `core/src/commonMain/kotlin/library/Accessibility.kt` (new)
- `core/src/commonTest/kotlin/library/AccessibilityTest.kt` (new)
- `ui/build.gradle.kts`
- `ui/src/commonMain/kotlin/Accessibility.kt` (new)
- `ui/src/androidMain/kotlin/SystemMotion.android.kt` (new)
- `ui/src/jvmMain/kotlin/SystemMotion.jvm.kt` (new)
- `ui/src/commonMain/kotlin/Theme.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/jvmTest/kotlin/TestHost.kt` (new)
- `ui/src/jvmTest/kotlin/AccessibilityThemeTest.kt` (new)

## Steps
Context: read `AGENTS.md`, `docs/features/accessibility/grill.md` (decisions 2, 3, 6), `core/src/commonMain/kotlin/download/DownloadSettings.kt` (the settings-flow style), `core/src/commonMain/kotlin/library/{SettingsDao.kt,Backup.kt,FeedDensity.kt}`, `core/src/commonTest/kotlin/library/{TestLibrary.kt,BackupTest.kt}`, `ui/src/commonMain/kotlin/{Theme.kt,App.kt,Language.kt,Components.kt}` (`LocalShell`, `Shell`, `LocalNotices`, `Notices`, `LocalDesktop`), `ui/src/{androidMain,jvmMain}/kotlin/Language.*.kt` (expect/actual style), `desktop/build.gradle.kts` and `desktop/src/jvmTest/kotlin/shots/UiShots.kt` (how a Compose ui test and a fake `PlayerUi` are built). `:core` uses explicit API mode: every public declaration needs `public`. Package names: core `io.gitlab.marcosfariasdev.tyba.core.library`, ui `io.gitlab.marcosfariasdev.tyba.ui` (tests use the same package so `internal` is visible). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`; after the last run `./gradlew --stop; pkill -f '[K]otlinCompileDaemon'`. Commit per step.

1. Core `library/Accessibility.kt`. Keys have no `device.` prefix so backups carry them (grill 6):
   ```kotlin
   public const val HIGH_CONTRAST_SETTING: String = "accessibility.highContrast"
   public const val ANIMATIONS_SETTING: String = "accessibility.animations"
   /** SYSTEM follows the OS "remove animations" switch; ON and OFF override it. */
   public enum class Animations { SYSTEM, ON, OFF }
   public fun Animations.reduced(systemReduced: Boolean): Boolean = when (this) { Animations.SYSTEM -> systemReduced; Animations.ON -> false; Animations.OFF -> true }
   public fun Library.highContrast(): Flow<Boolean>            // "true" = on; unset/other = off
   public suspend fun Library.setHighContrast(on: Boolean)
   public fun Library.animations(): Flow<Animations>           // unset or unknown = SYSTEM
   public suspend fun Library.setAnimations(a: Animations)     // SYSTEM deletes the key; ON/OFF store the name
   ```
2. `AccessibilityTest.kt` (`runTest`, `testLibrary()`): defaults (off, SYSTEM); set/read round trip; `setAnimations(SYSTEM)` removes the key (`db.settings().get(ANIMATIONS_SETTING) == null`); garbage value reads as SYSTEM; `reduced()` truth table; `exportBackup()` then `restoreBackup()` into a fresh `testLibrary()` keeps both settings (they are synced, unlike `device.*`).
3. `ui/build.gradle.kts`: add `@file:OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)` at the top and, in `sourceSets`, a `jvmTest.dependencies { implementation(libs.kotlin.test); implementation(compose.uiTest); implementation(compose.desktop.currentOs); implementation(libs.coroutines.test); implementation(libs.room.runtime); implementation(libs.sqlite.bundled) }` block (comment `// why:` that it is for Compose semantics tests of the shared UI). Do not touch `gradle/libs.versions.toml`.
4. ui `Accessibility.kt`:
   ```kotlin
   /** What the UI adapts to; [reduceMotion] is already resolved against the system setting. */
   @Immutable internal data class Accessibility(val highContrast: Boolean = false, val reduceMotion: Boolean = false)
   internal val LocalAccessibility = staticCompositionLocalOf { Accessibility() }
   /** True when the OS asks for no animations (Android animator scale 0, GNOME enable-animations false). */
   @Composable internal expect fun systemReducedMotion(): Boolean
   /** A visible outline on a card in high contrast; nothing otherwise. */
   @Composable internal fun Modifier.contrastOutline(shape: Shape): Modifier =
       if (LocalAccessibility.current.highContrast) border(2.dp, MaterialTheme.colorScheme.outline, shape) else this
   ```
5. `SystemMotion.android.kt`: `actual` reads `Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f` (context from `LocalContext.current`), held in `remember { mutableStateOf(...) }` and refreshed by a `ContentObserver` on `Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)` registered in a `DisposableEffect` (unregister on dispose).
   `SystemMotion.jvm.kt`: add `internal fun parseGnomeAnimations(output: String): Boolean? = when (output.trim()) { "false" -> true; "true" -> false; else -> null }` (returns "reduced"). The `actual` starts `false`, and in a `LaunchedEffect(Unit)` on `Dispatchers.IO` runs `ProcessBuilder("gsettings", "get", "org.gnome.desktop.interface", "enable-animations")` with a 2 s `waitFor` timeout; any exception or non-zero exit keeps `false`. `// why:` the Flatpak and non-GNOME desktops may lack gsettings, so missing means "not reduced".
6. `Theme.kt`: add
   ```kotlin
   // why: grill 3, reduced motion means no transitions at all, not a softer spring
   private object NoMotion : MotionScheme { /* every spec method returns snap() */ }
   @Composable fun TybaTheme(accessibility: Accessibility = Accessibility(), content: @Composable () -> Unit) =
       CompositionLocalProvider(LocalAccessibility provides accessibility) {
           MaterialExpressiveTheme(TybaDark, if (accessibility.reduceMotion) NoMotion else MotionScheme.expressive(), TybaShapes, TybaTypography, content)
       }
   ```
   Check the `MotionScheme` interface in the material3 `1.12.0-alpha03` sources (Gradle cache, or the IDE) and override exactly its methods (`defaultSpatialSpec`, `fastSpatialSpec`, `slowSpatialSpec`, `defaultEffectsSpec`, `fastEffectsSpec`, `slowEffectsSpec` as of 1.4), each `= snap()`. If the interface cannot be implemented outside material3, use `MotionScheme.standard()` and say so in the commit. Keep `TybaDark` as the only scheme (002.2 adds the high-contrast one). `TybaTheme` is public: `Accessibility` must then be at least as visible, so either make the parameter `internal fun TybaTheme` if no other module calls it (grep `:android`, `:desktop`; `App.kt` is the only known caller) or make `Accessibility` public; prefer `internal`.
7. `App.kt`: before `TybaTheme`, read `library.highContrast()` (initial `false`) and `library.animations()` (initial `Animations.SYSTEM`) with `remember { ... }.collectAsState(...)`, then `TybaTheme(Accessibility(highContrast, animations.reduced(systemReducedMotion()))) { ... }`. Nothing else changes.
8. `ui/src/jvmTest/kotlin/TestHost.kt` (shared by every later ui test):
   - `fun testLibrary(): Library` = `Library(Room.inMemoryDatabaseBuilder<TybaDatabase>().setDriver(BundledSQLiteDriver()).build(), scope = CoroutineScope(Dispatchers.Unconfined))` (check `Library`'s constructor in `core/.../library/Library.kt`).
   - `fun testPlayerUi(library: Library): PlayerUi` built like `UiShots.env` (a fake `PlayerEngine`, `PlayerPlatform`, `DownloadHost`; copy the minimal fakes, `DownloadHost.locations()` under `Files.createTempDirectory`).
   - `fun testShell(rail: Boolean = false, wide: Boolean = false, topNav: Boolean = false, reselected: MutableSharedFlow<String> = MutableSharedFlow(extraBufferCapacity = 1), openChannel: (ChannelRoute) -> Unit = {}): Shell`.
   - `@Composable fun TestHost(library: Library, accessibility: Accessibility = Accessibility(), shell: Shell = testShell(), desktop: Boolean = false, content: @Composable () -> Unit)`: `TybaTheme(accessibility)` then `CompositionLocalProvider(LocalPlayerUi provides testPlayerUi(library) (remembered), LocalNotices provides Notices(SnackbarHostState(), rememberCoroutineScope()), LocalDesktop provides desktop, LocalShell provides shell) { Surface { content() } }`.
9. `AccessibilityThemeTest.kt` (`@OptIn(ExperimentalTestApi::class)`, `runComposeUiTest`): (a) inside `TestHost(lib, Accessibility(reduceMotion = true))` capture `MaterialTheme.motionScheme.defaultSpatialSpec<Float>()` and assert it `is SnapSpec` (or, if step 6 fell back to `standard()`, that it differs from `MotionScheme.expressive()`'s); (b) `LocalAccessibility.current` inside equals what was passed; (c) a `Box(Modifier.size(10.dp).contrastOutline(RectangleShape).testTag("b"))` renders with both values (smoke). Plus plain tests for `parseGnomeAnimations` ("false\n" → true, "true" → false, "" → null).

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests '*AccessibilityTest*' :core:compileAndroidMain
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :ui:jvmTest --tests '*AccessibilityThemeTest*' :ui:compileAndroidMain :desktop:compileKotlinJvm
grep -q 'accessibility.highContrast' core/src/commonMain/kotlin/library/Accessibility.kt
! grep -n '"device\.accessibility' core/src/commonMain/kotlin/library/Accessibility.kt
grep -q 'LocalAccessibility provides' ui/src/commonMain/kotlin/Theme.kt
grep -q 'fun TestHost' ui/src/jvmTest/kotlin/TestHost.kt
```

## Risks
- Compose desktop ui tests need Skiko natives: `compose.desktop.currentOs` in `jvmTest` brings them; the tests run headless the way `UiShots` does. If `runComposeUiTest` fails for lack of a display, set `systemProperty("java.awt.headless", "true")` on the ui `jvmTest` task.
- The ui module's resource tasks `dependsOn(aboutFiles, ...)` by name match; new `jvmTest*Resource*` tasks inherit that, which is fine.
- First frame renders with the defaults before the settings flow answers (one frame of normal contrast); acceptable, do not block the UI on it.
- Do not edit `Media.kt`, `ChannelScreen.kt`, `RemotePlaylistScreen.kt` or `FeedDensity.kt` (001.2 owns them in this wave).
