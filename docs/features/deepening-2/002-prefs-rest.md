---
id: 002.1
title: The remaining settings as Prefs; device-only as a property of the key
wave: 002
depends_on: [001.1, 001.2, 001.3]
---

## Goal
Every setting still read and written by hand in core becomes a `Pref` (from `library/Pref.kt`, merged in the previous batch), and "device-only" becomes one property that `Backup.kt` (both directions) and `SettingsDao.kt` read instead of repeating `"device."`.

Why wave 2: 001.1 edited the extension-call lines of `AutoCategory.kt`, `TimedComments.kt` and `Segments.kt`; 001.2 rewrote `Backup.kt`; 001.3 moved the download-location lines of `Manager.kt` onto `DownloadLocationPref`. All three are merged before this starts, so this item edits only the settings lines of those files.

## Scope
In scope (core only):
- `integrations/Integrations.kt` (switches and servers), `download/DownloadSettings.kt` (quality, archive, cap, Wi-Fi only, archive card), `library/History.kt` (paused), `library/AutoCategory.kt` (the two switches and their reads in `categorizePending`), `player/TimedComments.kt` (comments mode), `player/Selection.kt` (default quality, default audio quality), `player/Segments.kt` (action and colour per category), `extension/Images.kt` (image quality per kind).
- Device-only: `library/Pref.kt`, `library/SettingsDao.kt`, the two `device.` checks and `autoBackupIfDue` in `library/Backup.kt`.

Design choice (keeps this item core-only): each existing public read/write function stays, as a one-line wrapper over its pref (`fun Library.historyPaused(): Flow<Boolean> = pref(HistoryPausedPref)`), so its callers in `ui`, `desktop`, `Controller.kt`, `Manager.kt` and `DataSaver.kt` need no edit. New code should use the prefs directly.

Behaviour (grill answer 2): writing a pref's default deletes the key instead of storing it (for example `setArchiveWifiOnly(true)`, `setIntegrationSwitch(SPONSORBLOCK, false)`, `setCommentsMode(PANEL)`, `setSegmentAction(c, SKIP)`, `setDefaultQuality(Quality.Max(1080))`, `setArchiveCapBytes(DEFAULT_ARCHIVE_CAP_BYTES)`). Reads are unchanged, including for values stored by older versions and for garbage. Every other stored key and value stays byte-identical. No migration.

Not in scope: `extension/Settings.kt` (declared extension settings, already prefs), `library/SearchKeys.kt` prefix read, `ui/` (no edits), `Manager.kt`, `Controller.kt`, `DataSaver.kt`.

## Files
- `core/src/commonMain/kotlin/library/Pref.kt`
- `core/src/commonMain/kotlin/library/SettingsDao.kt`
- `core/src/commonMain/kotlin/library/Backup.kt`
- `core/src/commonMain/kotlin/integrations/Integrations.kt`
- `core/src/commonMain/kotlin/download/DownloadSettings.kt`
- `core/src/commonMain/kotlin/library/History.kt`
- `core/src/commonMain/kotlin/library/AutoCategory.kt`
- `core/src/commonMain/kotlin/player/TimedComments.kt`
- `core/src/commonMain/kotlin/player/Selection.kt`
- `core/src/commonMain/kotlin/player/Segments.kt`
- `core/src/commonMain/kotlin/extension/Images.kt`
- `core/src/commonTest/kotlin/library/PrefTest.kt`
- `core/src/commonTest/kotlin/library/BackupTest.kt`
- `core/src/commonTest/kotlin/download/DownloadSettingsTest.kt` (only where it asserts a stored default, step 5)
- `core/src/commonTest/kotlin/integrations/IntegrationsTest.kt` (only where it asserts a stored default, step 5)
- `core/src/commonTest/kotlin/player/SegmentsTest.kt` (only where it asserts a stored default, step 5)
- `core/src/commonTest/kotlin/player/TimedCommentsTest.kt` (only where it asserts a stored default, step 5)
- `core/src/commonTest/kotlin/player/SelectionTest.kt` (only where it asserts a stored default, step 5)
- `core/src/commonTest/kotlin/library/HistoryTest.kt` (only where it asserts a stored default, step 5)
- `core/src/commonTest/kotlin/library/AutoCategoryTest.kt` (only where it asserts a stored default, step 5)

## Steps
1. Work in the worktree and branch the batch gave you (no `mst start`). Commit after each numbered step.
2. Device-only, in `Pref.kt`:
   ```kotlin
   /** Keys under this prefix stay on the device: backups neither export nor restore them. */
   public const val DEVICE_PREFIX: String = "device."
   public fun isDeviceKey(key: String): Boolean = key.startsWith(DEVICE_PREFIX)
   public val Pref<*>.deviceOnly: Boolean get() = isDeviceKey(key)
   ```
   `SettingsDao.deleteSynced`: `@Query("DELETE FROM settings WHERE `key` NOT LIKE '$DEVICE_PREFIX%'")` (a `const val` template is a compile-time constant). In `Backup.kt` replace both `startsWith("device.")` checks with `isDeviceKey(...)` (export filter and restore filter), and `autoBackupIfDue` reads `prefValue(AutoBackupFolderPref)` / `prefValue(AutoBackupLastPref)?.toLongOrNull()` and writes `set(AutoBackupLastPref, clock().toString())`. Leave the key constants (`"device.downloads.location"`, ...) as they are.
3. The prefs (next to each key constant; public `val` or a `fun` per enum value):
   - `Integrations.kt`: `val IntegrationSwitch.pref: Pref<Boolean>` = `boolPref(key, default)`; `val IntegrationServer.pref: Pref<String>` = `stringPref(key, default)`. Wrappers: `integrationSwitch`, `setIntegrationSwitch`, `integrationServer`; `setIntegrationServer` keeps its validation and writes `set(s.pref, s.default)` for blank, `set(s.pref, url)` otherwise.
   - `DownloadSettings.kt`: `DownloadQualityPref: Pref<Quality?> = Pref(DOWNLOAD_QUALITY_SETTING, null, { it!!.encode() }) { decodeQuality(it) }` (null = follow playback); `ArchivePref = boolPref(ARCHIVE_SETTING, false)`; `ArchiveCapPref: Pref<Long> = Pref(ARCHIVE_CAP_SETTING, DEFAULT_ARCHIVE_CAP_BYTES, Long::toString) { it.toLongOrNull()?.takeIf { v -> v > 0 } }`; `ArchiveWifiOnlyPref = boolPref(ARCHIVE_WIFI_ONLY_SETTING, true)`; `ArchiveCardPref = boolPref(ARCHIVE_CARD_SETTING, false)`. Rewrite `downloadQuality` (combine with `defaultQuality()`, null -> playback), `downloadQualityFollowsPlayback` (`pref(DownloadQualityPref).map { it == null }`), and the archive getters/setters as wrappers.
   - `History.kt`: `HistoryPausedPref = boolPref(HISTORY_PAUSED, false)`; `historyPaused`, `setHistoryPaused`, and the two `get(HISTORY_PAUSED) == "true"` checks become `prefValue(HistoryPausedPref)`.
   - `AutoCategory.kt`: `AutoCategoryPref = boolPref(AUTO_CATEGORY_SETTING, false)`, `VideoCategoriesPref = boolPref(VIDEO_CATEGORY_SETTING, false)`; `autoCategory()`, `videoCategories()`, `setCategorySwitch` and the two reads at the top of `categorizePending` use them. Do not touch the `callSourceOrNull` loop 001.1 wrote.
   - `TimedComments.kt`: `CommentsModePref: Pref<CommentsMode> = Pref(COMMENTS_SETTING, CommentsMode.PANEL, { it.name.lowercase() }) { v -> CommentsMode.entries.firstOrNull { it.name.lowercase() == v } }`.
   - `Selection.kt`: `QualityPref: Pref<Quality> = Pref(QUALITY_SETTING, DEFAULT_QUALITY, Quality::encode) { decodeQuality(it) }`; `AudioQualityPref: Pref<AudioQuality> = Pref(AUDIO_QUALITY_SETTING, AudioQuality.HIGH, { it.name }) { decodeAudioQuality(it) }`.
   - `Segments.kt`: `fun segmentActionPref(c: SegmentCategory): Pref<SegmentAction>` (default SKIP, by name); `fun segmentColorPref(c: SegmentCategory): Pref<Long?>` (null default; encode `toString(16).padStart(8, '0').uppercase()`, decode `toLongOrNull(16)`). `segmentActions()` / `segmentColors()` combine the per-category prefs.
   - `Images.kt`: `fun imageQualityPref(k: ImageKind): Pref<ImageQuality>` (default `k.default`, by name); `imagePrefs()` combines them, `setImageQuality` wraps `set`.
   Remove `Setting` imports that become unused.
4. Check: `grep -rnE 'settings\(\)\.(get|put|observe|delete)\(' core/src/commonMain` must list only `Pref.kt`, `extension/Settings.kt` and the restore loop in `Backup.kt` (bulk copy of the backup's settings).
5. Tests:
   - `PrefTest.kt`: one `check(...)` (the existing helper: unset = default, round trip, default deletes the key, garbage = default) per new pref: every `IntegrationSwitch` and `IntegrationServer`, `DownloadQualityPref`, `ArchivePref`, `ArchiveCapPref` (garbage "0" and "-5" read the default), `ArchiveWifiOnlyPref` (garbage reads true), `ArchiveCardPref`, `HistoryPausedPref`, `AutoCategoryPref`, `VideoCategoriesPref`, `CommentsModePref` (stored as lowercase: `"overlay"`), `QualityPref` (`"auto"` reads `Quality.Auto`), `AudioQualityPref`, `segmentActionPref` and `segmentColorPref` for one category, `imageQualityPref` for each kind. Add `deviceOnly`: `DownloadLocationPref.deviceOnly`, `AutoBackupFolderPref.deviceOnly`, `!HistoryPausedPref.deviceOnly`; and `deleteSyncedKeepsDeviceKeys`: put a `device.x` and an `x` setting, `deleteSynced()`, only `device.x` is left.
   - `BackupTest.kt`: export leaves out every key with `isDeviceKey`, restore ignores a `device.` key present in a backup file (build the gzip JSON by hand as `rejectsBadInput` does).
   - Existing tests that asserted the default being stored now see the key deleted: run `./gradlew :core:jvmTest` and update those assertions only (likely in `DownloadSettingsTest`, `IntegrationsTest`, `SegmentsTest`, `TimedCommentsTest`, `SelectionTest`, `HistoryTest`, `AutoCategoryTest`). Do not change what they read.
6. Run the acceptance commands; fix; commit.

## Acceptance
```sh
./gradlew :core:jvmTest --tests '*PrefTest*' --tests '*BackupTest*'
./gradlew :core:jvmTest :ui:jvmTest :desktop:jvmTest :harness:test
./gradlew :android:compileDebugKotlin
! grep -rn 'startsWith("device\.")' core/src/commonMain
! grep -n "'device\." core/src/commonMain/kotlin/library/SettingsDao.kt
test -z "$(grep -rlE 'settings\(\)\.(get|put|observe|delete)\(' core/src/commonMain --include=*.kt | grep -v -e 'library/Pref.kt' -e 'extension/Settings.kt' -e 'library/Backup.kt')"
! grep -nE 'settings\(\)\.(get|put)\(Setting\(AUTO_BACKUP|settings\(\)\.get\(AUTO_BACKUP' core/src/commonMain/kotlin/library/Backup.kt
```

## Risks
- If Room's KSP processor rejects the `$DEVICE_PREFIX` template in `@Query`, keep the literal `'device.%'` with `// why: Room needs a literal; keep in step with DEVICE_PREFIX` and let the `deleteSyncedKeepsDeviceKeys` test guard it; then drop the SettingsDao grep from the acceptance run and say so in the commit message.
- `Library.set` / `Library.pref` are generic names; inside files that already have a local `set`/`pref` symbol, qualify the import.
- `setDefaultQuality(DEFAULT_QUALITY)` now deletes `player.quality`; `downloadQuality()` follows `defaultQuality()`, which still reads 1080 at the default, so downloads are unaffected.
- `ArchiveWifiOnlyPref` default is `true`: `setArchiveWifiOnly(true)` deletes the key; reading an old stored `"true"` still reads true.
