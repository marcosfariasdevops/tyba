package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveCardPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchivePref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.core.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.integrations.pref
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.core.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.core.player.SegmentAction
import io.gitlab.marcosfariasdev.tyba.core.player.segmentActionPref
import io.gitlab.marcosfariasdev.tyba.core.player.segmentColorPref
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.core.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.core.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrefTest {
    /** [unset] reads as the default; [value] round-trips; the default deletes the key; [garbage] reads as the default. */
    private suspend fun <T> check(p: Pref<T>, value: T, garbage: String? = "bogus") {
        val lib = testLibrary()
        assertEquals(p.default, lib.pref(p).first(), p.key)
        lib.set(p, value)
        assertEquals(value, lib.pref(p).first(), p.key)
        assertEquals(value, lib.prefValue(p), p.key)
        assertEquals(p.encode(value), lib.db.settings().get(p.key), p.key)
        lib.set(p, p.default)
        assertNull(lib.db.settings().get(p.key), p.key)
        if (garbage != null) {
            lib.db.settings().put(Setting(p.key, garbage))
            assertEquals(p.default, lib.pref(p).first(), p.key)
        }
    }

    @Test fun appearance() = runTest {
        check(ThemePalettePref, ThemePalette.TYBA)
        check(ThemeModePref, ThemeMode.DARK)
    }

    @Test fun accessibility() = runTest {
        check(HighContrastPref, true)
        check(AnimationsPref, Animations.OFF)
    }

    @Test fun colorCorrection() = runTest {
        check(ColorCorrectionPref, CorrectionType.DEUTERANOPIA)
        check(ColorCorrectionIntensityPref, CorrectionIntensity.STRONG)
        check(ColorCorrectionScopePref, CorrectionScope.WHOLE_APP)
        assertFalse(ColorCorrectionPref.deviceOnly)
        assertFalse(ColorCorrectionIntensityPref.deviceOnly)
        assertFalse(ColorCorrectionScopePref.deviceOnly)
    }

    @Test fun highContrastFalseDeletesTheKey() = runTest {
        val lib = testLibrary()
        lib.set(HighContrastPref, true)
        lib.set(HighContrastPref, false)
        assertNull(lib.db.settings().get(HIGH_CONTRAST_SETTING))
    }

    @Test fun layoutAndGestures() = runTest {
        check(UiLayoutPref, UiLayout.TABLET)
        check(GesturesPref, false)
        for (g in Gesture.entries) check(gesturePref(g), false)
        val lib = testLibrary()
        lib.db.settings().put(Setting(UI_LAYOUT_SETTING, "MOBILE"))
        assertEquals(UiLayout.PHONE, lib.pref(UiLayoutPref).first())
        assertTrue(Gesture.entries.all(lib.gestures().first()::on))
    }

    @Test fun masterSwitchKeepsPerGestureChoices() = runTest {
        val lib = testLibrary()
        lib.set(gesturePref(Gesture.DRAG_VOLUME), false)
        lib.set(GesturesPref, false)
        assertTrue(Gesture.entries.none(lib.gestures().first()::on))
        lib.set(GesturesPref, true)
        val g = lib.gestures().first()
        assertFalse(g.on(Gesture.DRAG_VOLUME))
        assertTrue(g.on(Gesture.SWIPE_UP_FULLSCREEN))
    }

    @Test fun dataSaver() = runTest {
        check(MeteredQualityPref, Quality.Max(360), garbage = null)
        check(MeteredAudioQualityPref, AudioQuality.LOW)
        check(MeteredImagesOffPref, true)
        for (k in ImageKind.entries) check(meteredImagePref(k), ImageQuality.LOW)
        // garbage video quality keeps reading as 1080, as before
        val lib = testLibrary()
        lib.db.settings().put(Setting(SAVER_VIDEO_SETTING, "bogus"))
        assertEquals(Quality.Max(1080), lib.pref(MeteredQualityPref).first())
    }

    @Test fun density() = runTest {
        for (s in LayoutScreen.entries) check(s.pref, FeedDensity.LIST, garbage = null)
        val lib = testLibrary()
        lib.setDensity(LayoutScreen.FEED, FeedDensity.AUTO)
        assertEquals(FeedDensity.AUTO.encode(), lib.db.settings().get(LayoutScreen.FEED.setting))
        // garbage in an own key reads as the screen's default, not the fallback
        lib.setDensity(LayoutScreen.BROWSE, FeedDensity.LIST)
        lib.db.settings().put(Setting(LayoutScreen.CHANNEL.setting, "bogus"))
        assertEquals(FeedDensity.AUTO, lib.density(LayoutScreen.CHANNEL).first())
    }

    @Test fun searchKeys() = runTest {
        check(SearchTriggerPref, ":")
        check(searchKeyPref("yt.ext"), "zz", garbage = null)
        val lib = testLibrary()
        lib.db.settings().put(Setting(SEARCH_TRIGGER_SETTING, "#"))
        assertEquals("!", lib.pref(SearchTriggerPref).first())
    }

    @Test fun extensionAndPlayerAndStrings() = runTest {
        check(rateLimitPref("x"), RateLimit.Fixed(30))
        check(extensionSettingPref("x", "region"), "BR", garbage = null)
        check(DownloadLocationPref, "/tmp/d", garbage = null)
        check(AutoBackupFolderPref, "abc", garbage = null)
        check(AutoBackupLastPref, "123", garbage = null)
        check(AudioLanguagePref, "pt", garbage = null)
        check(CaptionsLanguagePref, "en", garbage = null)
    }

    @Test fun deviceKeysStayOutOfBackups() = runTest {
        val keys = listOf(
            THEME_PALETTE_SETTING, THEME_MODE_SETTING, UI_LAYOUT_SETTING, GESTURES_SETTING, GESTURE_SETTING_PREFIX,
            LayoutScreen.FEED.setting, AUTO_BACKUP_FOLDER, AUTO_BACKUP_LAST,
        )
        assertTrue(keys.all { it.startsWith("device.") })
        val a = testLibrary()
        a.set(ThemePalettePref, ThemePalette.TYBA)
        a.set(HighContrastPref, true)
        a.set(AnimationsPref, Animations.OFF)
        val b = testLibrary()
        b.restoreBackup(a.exportBackup())
        assertEquals(ThemePalette.DYNAMIC, b.pref(ThemePalettePref).first())
        assertTrue(b.pref(HighContrastPref).first())
        assertEquals(Animations.OFF, b.pref(AnimationsPref).first())
    }

    @Test fun remainingSettings() = runTest {
        for (sw in IntegrationSwitch.entries) check(sw.pref, !sw.default)
        for (sv in IntegrationServer.entries) check(sv.pref, "https://example.org", garbage = null)
        check(DownloadQualityPref, Quality.Max(480), garbage = null)
        check(ArchivePref, true)
        check(ArchiveCapPref, 5L, garbage = "0")
        check(ArchiveWifiOnlyPref, false)
        check(ArchiveCardPref, true)
        check(HistoryPausedPref, true)
        check(AutoCategoryPref, true)
        check(VideoCategoriesPref, true)
        check(CommentsModePref, CommentsMode.OVERLAY)
        check(QualityPref, Quality.Auto, garbage = null)
        check(AudioQualityPref, AudioQuality.LOW)
        val c = SegmentCategory.entries.first()
        check(segmentActionPref(c), SegmentAction.ASK)
        check(segmentColorPref(c), 0xFF112233L)
        for (k in ImageKind.entries) check(imageQualityPref(k), ImageQuality.ORIGINAL)
        val lib = testLibrary()
        lib.db.settings().put(Setting(ArchiveCapPref.key, "-5"))
        assertEquals(ArchiveCapPref.default, lib.pref(ArchiveCapPref).first())
        lib.db.settings().put(Setting(ArchiveWifiOnlyPref.key, "bogus"))
        assertTrue(lib.pref(ArchiveWifiOnlyPref).first())
        lib.db.settings().put(Setting(CommentsModePref.key, "overlay"))
        assertEquals(CommentsMode.OVERLAY, lib.pref(CommentsModePref).first())
        lib.db.settings().put(Setting(QualityPref.key, "auto"))
        assertEquals(Quality.Auto, lib.pref(QualityPref).first())
    }

    @Test fun deviceOnly() {
        assertTrue(DownloadLocationPref.deviceOnly)
        assertTrue(AutoBackupFolderPref.deviceOnly)
        assertFalse(HistoryPausedPref.deviceOnly)
    }

    @Test fun deleteSyncedKeepsDeviceKeys() = runTest {
        val lib = testLibrary()
        lib.db.settings().put(Setting("device.x", "1"))
        lib.db.settings().put(Setting("x", "1"))
        lib.db.settings().deleteSynced()
        assertEquals(listOf("device.x"), lib.db.settings().list().map { it.key })
    }

    @Test fun reducedTruthTable() {
        assertTrue(Animations.SYSTEM.reduced(true))
        assertFalse(Animations.SYSTEM.reduced(false))
        assertFalse(Animations.ON.reduced(true))
        assertTrue(Animations.OFF.reduced(false))
    }
}
