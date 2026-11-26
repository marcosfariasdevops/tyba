package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RemotePlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.LastSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerDetailsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RefetchPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.util.zip.GZIPInputStream
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
        if (garbage != null && p.decode(garbage) == null) {
            lib.db.settings().put(Setting(p.key, garbage))
            assertEquals(p.default, lib.pref(p).first(), p.key)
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

    @Test fun everyDeclaredPrefIsListedAndScoped() = runTest {
        checkModulePrefs(Pref::class.java, AllPrefs, CoreFamilies)
    }

    /**
     * A function whose whole body is `pref(XPref)`, `prefValue(XPref)` or `set(XPref, itsOwnParameter)` adds a name
     * to learn and no behaviour: callers use `pref`, `set` or `rememberPref` on the public Pref instead.
     * Allowed: a setter of a fixed value (it names a domain action, like `declineArchiveOffer`), and a function over
     * an internal Pref (it is the only way in from outside core).
     */
    @Test fun noFunctionOnlyForwardsToAPublicPref() {
        val sources = File("src/commonMain/kotlin").walk().filter { it.extension == "kt" }.toList()
        val hidden = sources.flatMap { it.readLines() }
            .mapNotNull { Regex("""^(?:internal|private) val (\w+)\s*:\s*Pref<""").find(it)?.groupValues?.get(1) }.toSet()
        val forward = Regex(
            """fun Library\.(\w+)\(([^)]*)\)\s*(?::\s*[^=\n{]+)?=\s*(?:prefValue|pref|set)\((\w+)(?:,\s*(\w+))?\)\s*$""",
            RegexOption.MULTILINE,
        )
        val found = sources.flatMap { f ->
            forward.findAll(f.readText()).mapNotNull { m ->
                val (name, params, pref, arg) = m.destructured
                val paramNames = params.split(",").map { it.substringBefore(":").trim() }.filter { it.isNotEmpty() }
                val forwards = arg.isEmpty() || arg in paramNames
                if (forwards && pref !in hidden) "${f.name}: $name" else null
            }.toList()
        }
        assertTrue(found.isEmpty(), "use pref/set/rememberPref on the Pref instead of these pass-throughs: $found")
    }

    @Test fun highContrastFalseDeletesTheKey() = runTest {
        val lib = testLibrary()
        lib.set(HighContrastPref, true)
        lib.set(HighContrastPref, false)
        assertNull(lib.db.settings().get(HIGH_CONTRAST_SETTING))
    }

    @Test fun legacyLayoutReadsAsPhone() = runTest {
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

    @Test fun garbageSaverVideoQualityReadsAs1080() = runTest {
        val lib = testLibrary()
        lib.db.settings().put(Setting(SAVER_VIDEO_SETTING, "bogus"))
        assertEquals(Quality.Max(1080), lib.pref(MeteredQualityPref).first())
    }

    @Test fun density() = runTest {
        val lib = testLibrary()
        lib.setDensity(LayoutScreen.FEED, FeedDensity.AUTO)
        assertEquals(FeedDensity.AUTO.encode(), lib.db.settings().get(LayoutScreen.FEED.setting))
        // why: garbage in an own key reads as the screen's default, not the fallback
        lib.setDensity(LayoutScreen.BROWSE, FeedDensity.LIST)
        lib.db.settings().put(Setting(LayoutScreen.CHANNEL.setting, "bogus"))
        assertEquals(FeedDensity.AUTO, lib.density(LayoutScreen.CHANNEL).first())
    }

    @Test fun unknownSearchTriggerReadsAsDefault() = runTest {
        val lib = testLibrary()
        lib.db.settings().put(Setting(SEARCH_TRIGGER_SETTING, "#"))
        assertEquals("!", lib.pref(SearchTriggerPref).first())
    }

    @Test fun lenientDecoding() = runTest {
        val lib = testLibrary()
        lib.db.settings().put(Setting(ArchiveCapPref.key, "0"))
        assertEquals(ArchiveCapPref.default, lib.pref(ArchiveCapPref).first())
        lib.db.settings().put(Setting(ArchiveCapPref.key, "-5"))
        assertEquals(ArchiveCapPref.default, lib.pref(ArchiveCapPref).first())
        lib.db.settings().put(Setting(ArchiveWifiOnlyPref.key, "bogus"))
        assertTrue(lib.pref(ArchiveWifiOnlyPref).first())
        lib.db.settings().put(Setting(CommentsModePref.key, "overlay"))
        assertEquals(CommentsMode.OVERLAY, lib.pref(CommentsModePref).first())
        lib.db.settings().put(Setting(QualityPref.key, "auto"))
        assertEquals(Quality.Auto, lib.pref(QualityPref).first())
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
