---
id: 001.1
title: Typed prefs (Pref<T>, Library.pref/set, rememberPref)
wave: 001
depends_on: []
---

## Goal
One typed way to read and write a setting. A `Pref<T>` names the key, the default and the string form; `Library.pref(p)` reads it as a `Flow<T>`, `Library.set(p, v)` writes it (the default deletes the key). The per-setting get/set function pairs in core and the raw `library.db.settings()` calls in `ui/src/commonMain` go away.

## Scope
In scope:
- New `Pref<T>` API in core `library/Pref.kt`.
- Migrate core Appearance, Accessibility, DataSaver, Interface, FeedDensity, SearchKeys; add prefs for the extension rate limit and declared settings, the download location, auto-backup folder/last, the app language, the player audio and captions language.
- Replace every `library.db.settings()` call in `ui/src/commonMain` (Language.kt, DownloadSettings.kt, DataSettings.kt, LibraryScreen.kt, ExtensionPage.kt) and every call of a removed function.
- Compose helper `rememberPref`.
- Fold the per-setting core tests into one `PrefTest`.

Not in scope:
- `player.*` settings read by `PlayerController` (Controller.kt, Selection.kt): wave 2 (002.2) owns them. Do not edit `Controller.kt` or `Selection.kt`.
- `library.db.*` calls other than `settings()` (subscriptions, groups, extensions): wave 2 (002.1).
- The test fixtures `testLibrary()` / `FakeEngine`: sibling 001.2 moves them into a new `:testing` module; keep calling `testLibrary()` exactly as today (no new parameters, no new imports), it keeps working after both merge.

Invariants:
- Stored keys and values stay byte-identical. One exception: high contrast stops storing `"false"` and deletes its key at the default.
- Keep every `*_SETTING` / `*_PREFIX` constant (desktop `UiShots.kt` and tests use them).
- Keep the legacy `MOBILE` value reading as `UiLayout.PHONE`.
- Keep the `device.` prefix rule: `device.*` keys stay out of backups (`Backup.kt` filter unchanged).
- Keep these composite read models as functions, with the same signatures: `Library.density(screen)`, `Library.setDensity(screen, d)`, `Library.gestures()`, `Library.searchKeyOverrides()`, `Library.meteredImageQuality()`, `networkImagesBlocked()`, `playbackQuality()`, `playbackAudioQuality()`, `currentImagePrefs()`. `ChannelScreen.kt` (sibling 001.3), `PlayerScreen.kt` (sibling 001.2) and `UiShots.kt` call them and must not need edits.
- Edit only the files listed below. If a function you remove still has a caller in an unlisted file, keep it as a one-line wrapper over the pref instead.

## Files
- `core/src/commonMain/kotlin/library/Pref.kt`
- `core/src/commonMain/kotlin/library/Appearance.kt`
- `core/src/commonMain/kotlin/library/Accessibility.kt`
- `core/src/commonMain/kotlin/library/DataSaver.kt`
- `core/src/commonMain/kotlin/library/Interface.kt`
- `core/src/commonMain/kotlin/library/FeedDensity.kt`
- `core/src/commonMain/kotlin/library/SearchKeys.kt`
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonMain/kotlin/extension/Settings.kt`
- `core/src/commonMain/kotlin/download/DownloadSettings.kt`
- `core/src/commonMain/kotlin/player/PlayerPrefs.kt`
- `core/src/commonTest/kotlin/library/PrefTest.kt`
- `core/src/commonTest/kotlin/library/AppearanceTest.kt` (delete)
- `core/src/commonTest/kotlin/library/AccessibilityTest.kt` (delete)
- `core/src/commonTest/kotlin/library/DataSaverTest.kt`
- `core/src/commonTest/kotlin/library/InterfaceTest.kt`
- `core/src/commonTest/kotlin/library/FeedDensityTest.kt`
- `core/src/commonTest/kotlin/library/SearchKeysTest.kt`
- `ui/src/commonMain/kotlin/Prefs.kt`
- `ui/src/commonMain/kotlin/App.kt`
- `ui/src/commonMain/kotlin/AppearanceSettings.kt`
- `ui/src/commonMain/kotlin/AccessibilitySettings.kt`
- `ui/src/commonMain/kotlin/DataSaverSettings.kt`
- `ui/src/commonMain/kotlin/SearchKeysSettings.kt`
- `ui/src/commonMain/kotlin/SearchScope.kt`
- `ui/src/commonMain/kotlin/PlaybackSettings.kt`
- `ui/src/commonMain/kotlin/Language.kt`
- `ui/src/commonMain/kotlin/DownloadSettings.kt`
- `ui/src/commonMain/kotlin/DataSettings.kt`
- `ui/src/commonMain/kotlin/LibraryScreen.kt`
- `ui/src/commonMain/kotlin/ExtensionPage.kt`
- `ui/src/jvmTest/kotlin/AppearanceSettingsTest.kt`
- `ui/src/jvmTest/kotlin/AccessibilitySettingsTest.kt`
- `ui/src/jvmTest/kotlin/HighContrastTest.kt`
- `ui/src/jvmTest/kotlin/InterfaceSettingsTest.kt`
- `ui/src/jvmTest/kotlin/DataSaverSettingsTest.kt`
- `ui/src/jvmTest/kotlin/SearchKeysSettingsTest.kt`
- `ui/src/jvmTest/kotlin/AudioSettingTest.kt`

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. Create `core/src/commonMain/kotlin/library/Pref.kt` (package `io.gitlab.marcosfariasdev.tyba.core.library`):
   ```kotlin
   /** One stored setting. [decode] returns null for a value it cannot read; that reads as [default]. */
   public class Pref<T>(
       public val key: String,
       public val default: T,
       public val encode: (T) -> String,
       public val decode: (String) -> T?,
   )
   /** Unset or undecodable reads as the default. */
   public fun <T> Library.pref(p: Pref<T>): Flow<T> = db.settings().observe(p.key).map { v -> v?.let(p.decode) ?: p.default }
   public suspend fun <T> Library.prefValue(p: Pref<T>): T = db.settings().get(p.key)?.let(p.decode) ?: p.default
   /** The default deletes the key. */
   public suspend fun <T> Library.set(p: Pref<T>, value: T) {
       if (value == p.default) db.settings().delete(p.key) else db.settings().put(Setting(p.key, p.encode(value)))
   }
   public fun boolPref(key: String, default: Boolean): Pref<Boolean> = Pref(key, default, Boolean::toString) { it.toBooleanStrictOrNull() }
   public fun stringPref(key: String, default: String = ""): Pref<String> = Pref(key, default, { it }) { it }
   /** Null (the default) deletes the key. */
   public fun optionalStringPref(key: String): Pref<String?> = Pref(key, null, { it.orEmpty() }) { it }
   public inline fun <reified E : Enum<E>> enumPref(key: String, default: E): Pref<E> =
       Pref(key, default, { it.name }) { v -> enumValues<E>().firstOrNull { it.name == v } }
   ```
3. Core migrations (remove the old get/set pair, add the `Pref` value next to its key constant):
   - `Appearance.kt`: `ThemePalettePref = enumPref(THEME_PALETTE_SETTING, ThemePalette.DYNAMIC)`, `ThemeModePref = enumPref(THEME_MODE_SETTING, ThemeMode.SYSTEM)`; remove `themePalette`, `setThemePalette`, `themeMode`, `setThemeMode`.
   - `Accessibility.kt`: `HighContrastPref = boolPref(HIGH_CONTRAST_SETTING, false)`, `AnimationsPref = enumPref(ANIMATIONS_SETTING, Animations.SYSTEM)`; remove `highContrast`, `setHighContrast`, `animations`, `setAnimations`. Keep `Animations.reduced`.
   - `Interface.kt`: `UiLayoutPref = Pref(UI_LAYOUT_SETTING, UiLayout.AUTO, { it.name }) { v -> if (v == "MOBILE") UiLayout.PHONE else UiLayout.entries.firstOrNull { it.name == v } }` (keep the `// why:` comment on MOBILE); `GesturesPref = boolPref(GESTURES_SETTING, true)`; `fun gesturePref(g: Gesture): Pref<Boolean> = boolPref(GESTURE_SETTING_PREFIX + g.name, true)`. Remove `uiLayout`, `setUiLayout`, `setGesturesEnabled`, `setGestureEnabled`, `putFlag`; rewrite `gestures()` over `pref(GesturesPref)` and `pref(gesturePref(g))` with `combine`.
   - `DataSaver.kt`: `MeteredQualityPref: Pref<Quality?> = Pref(SAVER_VIDEO_SETTING, null, { it!!.encode() }) { decodeQuality(it) }` (decodeQuality never returns null: garbage keeps reading as 1080, as today); `MeteredAudioQualityPref: Pref<AudioQuality?> = Pref(SAVER_AUDIO_SETTING, null, { it!!.name }) { decodeAudioQuality(it) }`; `fun meteredImagePref(k: ImageKind): Pref<ImageQuality?>` (decode by enum name, null on unknown); `MeteredImagesOffPref = boolPref(SAVER_IMAGES_OFF_SETTING, false)`. Remove `meteredQuality`, `setMeteredQuality`, `meteredAudioQuality`, `setMeteredAudioQuality`, `setMeteredImageQuality`, `meteredImagesOff`, `setMeteredImagesOff`; keep `meteredImageQuality()` (combine of the per-kind prefs), `networkImagesBlocked`, `playbackQuality`, `playbackAudioQuality`, `currentImagePrefs`, reimplemented over the prefs.
   - `FeedDensity.kt`: add `val LayoutScreen.pref: Pref<FeedDensity?> get() = Pref(setting, null, { it!!.encode() }) { parseFeedDensity(it, default) }`. Null default because `setDensity` must keep storing every value, the default included (CHANNEL and REMOTE_PLAYLIST fall back to BROWSE only while their own key is unset). `density(screen)` reads `pref(screen.pref)` (and the fallback screen's pref) and maps null to the screen default / fallback exactly as now; `setDensity` becomes `set(screen.pref, density)`.
   - `SearchKeys.kt`: `SearchTriggerPref = Pref(SEARCH_TRIGGER_SETTING, DEFAULT_SEARCH_TRIGGER, { it }) { it.takeIf { v -> v in SEARCH_TRIGGERS } }`; `fun searchKeyPref(source: String): Pref<String> = stringPref(SEARCH_KEY_PREFIX + source)`. Remove `searchTrigger`, `setSearchTrigger`, `setSearchKey`; callers write `set(searchKeyPref(s), normalizeSearchKey(v))`. Keep `searchKeyOverrides()` (prefix read), `normalizeSearchKey`, `searchKeys`, `parseSearchKey`.
   - `extension/Settings.kt`: `fun rateLimitPref(extensionId: String): Pref<RateLimit> = Pref(rateLimitKey(extensionId), RateLimit.Auto, RateLimit::encode) { RateLimit.parse(it) }`; `fun extensionSettingPref(extensionId: String, key: String): Pref<String?> = optionalStringPref(extensionSettingKey(extensionId, key))`. Reimplement `rateLimitOf`, `setRateLimit`, `setExtensionSetting` over them (keep them: core callers).
   - `download/DownloadSettings.kt`: `DownloadLocationPref = optionalStringPref(DOWNLOAD_LOCATION_SETTING)` (Manager.kt keeps its raw calls; not yours).
   - `library/Backup.kt`: only add `AutoBackupFolderPref = optionalStringPref(AUTO_BACKUP_FOLDER)` and `AutoBackupLastPref = optionalStringPref(AUTO_BACKUP_LAST)`.
   - New `player/PlayerPrefs.kt`: `AudioLanguagePref = stringPref(AUDIO_SETTING)` (the empty string = unset, which is how the player stores "Auto"), `CaptionsLanguagePref = stringPref(CAPTIONS_SETTING)`. 002.2 extends this file later.
4. Create `ui/src/commonMain/kotlin/Prefs.kt` (package `io.gitlab.marcosfariasdev.tyba.ui`):
   ```kotlin
   @Stable internal class PrefState<T>(private val state: State<T>, private val write: (T) -> Unit) {
       val value: T get() = state.value
       fun set(v: T) = write(v)
   }
   @Composable internal fun <T> rememberPref(library: Library, pref: Pref<T>): PrefState<T> {
       val state = remember(library, pref.key) { library.pref(pref) }.collectAsState(pref.default)
       val scope = rememberCoroutineScope()
       return remember(state, scope, pref.key) { PrefState(state) { v -> scope.launch { library.set(pref, v) } } }
   }
   ```
5. UI migration: use `rememberPref` (or `library.pref(p)` + `collectAsState` where the screen needs a different initial value) in `App.kt` (highContrast, animations, palette, mode, uiLayout), `AppearanceSettings.kt`, `AccessibilitySettings.kt`, `DataSaverSettings.kt`, `SearchKeysSettings.kt`, `SearchScope.kt` (trigger), `PlaybackSettings.kt` (gesture setters only). Then remove raw settings access:
   - `Language.kt`: `internal val LanguagePref = optionalStringPref(LANGUAGE_SETTING)`; `AppLanguage` and `LanguageSettings` read it; the audio row uses `AudioLanguagePref`, the captions row `CaptionsLanguagePref`. Leave the `library.db.extensions()` line (002.1 owns it).
   - `DownloadSettings.kt`: `DownloadLocationPref`.
   - `DataSettings.kt`: `AutoBackupFolderPref`, `AutoBackupLastPref` (`get` becomes `prefValue`, put/delete become `set`). Leave line `library.db.subscriptions().observeFailed()` (002.1).
   - `LibraryScreen.kt`: `private val SectionPref = enumPref(SECTION_SETTING, LibrarySection.QUEUE)`; keep the null-until-read behaviour (`remember { library.pref(SectionPref) }.collectAsState(null)`).
   - `ExtensionPage.kt`: `rateLimitPref(ext.id)`, `extensionSettingPref(ext.id, spec.key)`.
6. Tests. New `core/src/commonTest/kotlin/library/PrefTest.kt` with `testLibrary()` and `runTest`, covering for every pref above: unset reads the default; a round trip; setting the default deletes the key (assert `db.settings().get(key) == null`), except `LayoutScreen.pref` which stores every non-null value; garbage reads as default; `"MOBILE"` reads `UiLayout.PHONE`; high contrast `false` deletes the key; gesture master switch keeps per-gesture choices (from InterfaceTest); device keys start with `device.` and a backup export leaves them out while `accessibility.*` keys travel (from AppearanceTest/AccessibilityTest `keysAreDeviceLocal`, `backupKeepsBoth`); `Animations.reduced` truth table. Delete `AppearanceTest.kt` and `AccessibilityTest.kt`; in `DataSaverTest.kt`, `InterfaceTest.kt`, `FeedDensityTest.kt`, `SearchKeysTest.kt` drop what PrefTest now covers and port the rest (metered overrides, `networkImagesBlocked`, columns math, `searchKeys`, `parseSearchKey`, density fallback) to the new API. Update the listed ui tests to the new API (`lib.pref(ThemePalettePref).first()`, `lib.set(...)`, `lib.prefValue(AudioLanguagePref)` instead of `library.db.settings()` in `AudioSettingTest.kt`).
7. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*PrefTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
test -f core/src/commonMain/kotlin/library/Pref.kt
test ! -e core/src/commonTest/kotlin/library/AppearanceTest.kt
test ! -e core/src/commonTest/kotlin/library/AccessibilityTest.kt
! grep -rn 'settings()' ui/src/commonMain
! grep -rnE 'fun Library\.(themePalette|setThemePalette|themeMode|setThemeMode|highContrast|setHighContrast|animations|setAnimations|uiLayout|setUiLayout|searchTrigger|setSearchTrigger|meteredImagesOff|setMeteredImagesOff)\(' core/src/commonMain
grep -q 'MOBILE' core/src/commonMain/kotlin/library/Interface.kt
```

## Risks
- `Library.set` / `Library.pref` are generic extension names; if one clashes with an existing symbol at a call site, qualify the import rather than renaming the API.
- The density prefs must keep storing the default: a "default deletes" density would make CHANNEL silently follow BROWSE again.
- Search trigger validation moves to the UI (only valid triggers are offered); `PrefTest` should check that an invalid stored trigger reads as `!`.
- `rememberPref` keys its `remember` on `pref.key` because `rateLimitPref(id)` builds a new instance each call.
