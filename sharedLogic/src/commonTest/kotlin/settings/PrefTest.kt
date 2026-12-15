package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Animations
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionIntensityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionScopePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GesturesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HIGH_CONTRAST_SETTING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SAVER_VIDEO_SETTING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SEARCH_TRIGGER_SETTING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UI_LAYOUT_SETTING
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.boolPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.deviceOnly
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.gesturePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.gestures
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.reduced
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.samplePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.stringPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeyCombo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.LastSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerDetailsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RefetchPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RemotePlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.util.zip.GZIPInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrefTest {
    /** [unset] reads as the default; [value] round-trips; the default deletes the key; [garbage] reads as the default. */
    private suspend fun <T> check(p: Pref<T>, value: T, garbage: String? = "bogus") {
        val lib = testGraph()
        assertEquals(p.default, lib.prefs.pref(p).first(), p.key)
        lib.prefs.set(p, value)
        assertEquals(value, lib.prefs.pref(p).first(), p.key)
        assertEquals(value, lib.prefs.prefValue(p), p.key)
        assertEquals(p.encode(value), lib.db.settings().get(p.key), p.key)
        lib.prefs.set(p, p.default)
        assertNull(lib.db.settings().get(p.key), p.key)
        if (garbage != null && p.decode(garbage) == null) {
            lib.db.settings().put(Setting(p.key, garbage))
            assertEquals(p.default, lib.prefs.pref(p).first(), p.key)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun Pref<*>.any(): Pref<Any?> = this as Pref<Any?>

    @Test fun everyPrefRoundTrips() = runTest {
        for (p in AllPrefs) check(p.any(), samplePref(p))
    }

    @Test fun registryKeysAreUnique() {
        assertEquals(AllPrefs.size, AllPrefs.map { it.key }.toSet().size)
    }

    @Test fun scopeMustMatchTheKey() {
        assertFailsWith<IllegalArgumentException> { boolPref("device.x", PrefScope.SYNCED, false) }
        assertFailsWith<IllegalArgumentException> { boolPref("x", PrefScope.DEVICE, false) }
        assertEquals(PrefScope.DEVICE, PrefScope.of("device.x"))
        assertEquals(PrefScope.SYNCED, PrefScope.of("x"))
    }

    @Test fun highContrastFalseDeletesTheKey() = runTest {
        val lib = testGraph()
        lib.prefs.set(HighContrastPref, true)
        lib.prefs.set(HighContrastPref, false)
        assertNull(lib.db.settings().get(HIGH_CONTRAST_SETTING))
    }

    @Test fun legacyLayoutReadsAsPhone() = runTest {
        val lib = testGraph()
        lib.db.settings().put(Setting(UI_LAYOUT_SETTING, "MOBILE"))
        assertEquals(UiLayout.PHONE, lib.prefs.pref(UiLayoutPref).first())
        assertTrue(Gesture.entries.all(lib.prefs.gestures().first()::on))
    }

    @Test fun masterSwitchKeepsPerGestureChoices() = runTest {
        val lib = testGraph()
        lib.prefs.set(gesturePref(Gesture.DRAG_VOLUME), false)
        lib.prefs.set(GesturesPref, false)
        assertTrue(Gesture.entries.none(lib.prefs.gestures().first()::on))
        lib.prefs.set(GesturesPref, true)
        val g = lib.prefs.gestures().first()
        assertFalse(g.on(Gesture.DRAG_VOLUME))
        assertTrue(g.on(Gesture.SWIPE_UP_FULLSCREEN))
    }

    @Test fun garbageSaverVideoQualityReadsAs1080() = runTest {
        val lib = testGraph()
        lib.db.settings().put(Setting(SAVER_VIDEO_SETTING, "bogus"))
        assertEquals(Quality.Max(1080), lib.prefs.pref(MeteredQualityPref).first())
    }

    @Test fun density() = runTest {
        val lib = testGraph()
        lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity.AUTO)
        assertEquals(FeedDensity.AUTO.encode(), lib.db.settings().get(LayoutScreen.FEED.setting))
        // why: garbage in an own key reads as the screen's default, not the fallback
        lib.prefs.set(LayoutScreen.BROWSE.pref, FeedDensity.LIST)
        lib.db.settings().put(Setting(LayoutScreen.CHANNEL.setting, "bogus"))
        assertEquals(FeedDensity.AUTO, lib.prefs.density(LayoutScreen.CHANNEL).first())
    }

    @Test fun unknownSearchTriggerReadsAsDefault() = runTest {
        val lib = testGraph()
        lib.db.settings().put(Setting(SEARCH_TRIGGER_SETTING, "#"))
        assertEquals("!", lib.prefs.pref(SearchTriggerPref).first())
    }

    @Test fun lenientDecoding() = runTest {
        val lib = testGraph()
        lib.db.settings().put(Setting(ArchiveCapPref.key, "0"))
        assertEquals(ArchiveCapPref.default, lib.prefs.pref(ArchiveCapPref).first())
        lib.db.settings().put(Setting(ArchiveCapPref.key, "-5"))
        assertEquals(ArchiveCapPref.default, lib.prefs.pref(ArchiveCapPref).first())
        lib.db.settings().put(Setting(ArchiveWifiOnlyPref.key, "bogus"))
        assertTrue(lib.prefs.pref(ArchiveWifiOnlyPref).first())
        lib.db.settings().put(Setting(CommentsModePref.key, "overlay"))
        assertEquals(CommentsMode.OVERLAY, lib.prefs.pref(CommentsModePref).first())
        lib.db.settings().put(Setting(QualityPref.key, "auto"))
        assertEquals(Quality.Auto, lib.prefs.pref(QualityPref).first())
    }

    @Test fun scopes() {
        assertTrue(DownloadLocationPref.deviceOnly)
        assertTrue(AutoBackupFolderPref.deviceOnly)
        assertTrue(ThemePalettePref.deviceOnly)
        assertFalse(HistoryPausedPref.deviceOnly)
        assertFalse(HighContrastPref.deviceOnly)
        assertFalse(ColorCorrectionPref.deviceOnly)
        assertFalse(ColorCorrectionIntensityPref.deviceOnly)
        assertFalse(ColorCorrectionScopePref.deviceOnly)
    }

    @Test fun setIfWritesOnlyWhileTheValueIsUnchanged() = runTest {
        val p = stringPref("device.k", PrefScope.DEVICE, "d")
        val lib = testGraph()
        lib.prefs.set(p, "one")
        assertTrue(lib.prefs.setIf(p, "one", "two"))
        assertEquals("two", lib.prefs.prefValue(p))
        assertFalse(lib.prefs.setIf(p, "one", "three"))
        assertEquals("two", lib.prefs.prefValue(p))
    }

    @Test fun deleteSyncedKeepsDeviceKeys() = runTest {
        val lib = testGraph()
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
