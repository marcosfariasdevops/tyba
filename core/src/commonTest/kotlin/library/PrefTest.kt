package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.core.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.core.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.core.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.core.sync.RemotePlayback
import io.gitlab.marcosfariasdev.tyba.core.sync.HandoffPref
import io.gitlab.marcosfariasdev.tyba.core.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.core.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.core.sync.LastSeenPref
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerDetails
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerDetailsPref
import io.gitlab.marcosfariasdev.tyba.core.sync.RefetchPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.core.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.core.extension.commentSortPref
import io.gitlab.marcosfariasdev.tyba.core.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.extensionapi.CommentSort
import io.gitlab.marcosfariasdev.tyba.core.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsMode
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.core.player.KeyCombo
import io.gitlab.marcosfariasdev.tyba.core.player.Keymap
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.core.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.core.player.QualityPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.util.zip.GZIPInputStream
import io.gitlab.marcosfariasdev.tyba.core.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveAction
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveRule
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.core.download.RemovedDownloadsPref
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

    private val samples: Map<String, Any> = mapOf(
        QualityPref.key to Quality.Auto,
        HiddenWordsPref.key to listOf(HiddenWord("a b", regex = true, inChannel = true)),
        HiddenChannelsPref.key to listOf(HiddenChannel("s", "c", "N")),
        RemovedDownloadsPref.key to listOf(RemovedDownload("s", "i", "T", "C", 1)),
        ArchiveRulesPref.key to listOf(ArchiveRule("s", ContentType.MUSIC, 60, ArchiveAction.MAX_QUALITY, 480)),
        MeteredQualityPref.key to Quality.Max(360),
        MeteredAudioQualityPref.key to AudioQuality.LOW,
        DownloadQualityPref.key to Quality.Max(480),
        SearchTriggerPref.key to ":",
        rateLimitPref(SAMPLE_ID).key to RateLimit.Fixed(30),
        sourceStatsPref(SAMPLE_ID).key to SourceStats(heavy = true, failures = 2),
        ProxyPref.key to ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050),
        ShortcutsPref.key to Keymap.Default.replace(Shortcut.Quit, 0, KeyCombo("x", ctrl = true)),
        DownloadLocationPref.key to "/tmp/d",
        AutoBackupFolderPref.key to "abc",
        AutoBackupLastPref.key to "123",
        extensionSettingPref(SAMPLE_ID, "region").key to "BR",
        commentSortPref(SAMPLE_ID, null).key to CommentSort.NEWEST,
        LockSecretPref.key to "secret",
        LockRecoveryPref.key to "recovery",
        DeviceNamePref.key to "Desk",
        IdentityPref.key to "key.cert",
        RefetchPref.key to mapOf("peer" to setOf(SyncType.HISTORY, SyncType.FEED)),
        LastSeenPref.key to mapOf("peer" to 1_234L),
        PeerDetailsPref.key to mapOf("peer" to PeerDetails(app = "0.14.2", platform = "Android 16", protocol = 3, sent = 2, takes = listOf("QUEUE"), relays = true)),
        relayRoutePref(SAMPLE_ID).key to RelayRoute.Through("peer"),
        HandoffPref.key to RemotePlayback("d", "Desk", WireItem("yt", "v", ContentType.VIDEO, "V", "u"), 5_000, playing = false, atMillis = 9),
    )

    /** A value other than the default that [p] can store. */
    private fun sample(p: Pref<*>): Any = samples[p.key] ?: when {
        p.key.startsWith("datasaver.images.") -> ImageQuality.LOW
        p.key.endsWith(".density") -> FeedDensity.LIST
        p.key.startsWith("segments.") && p.key.endsWith(".color") -> 0xFF112233L
        else -> when (val d = p.default) {
            is Boolean -> !d
            is Enum<*> -> d.declaringJavaClass.enumConstants.first { it != d }
            is String -> d + "x"
            is Int -> d + 3
            is Long -> d + 7
            is Float -> 1.5f
            is Set<*> -> setOf("a.example")
            is List<*> -> listOf("a query")
            else -> null
        }
    } ?: error("${p.key}: add a sample value to PrefTest")

    @Suppress("UNCHECKED_CAST")
    private fun Pref<*>.any(): Pref<Any?> = this as Pref<Any?>

    @Test fun everyPrefRoundTrips() = runTest {
        for (p in AllPrefs) check(p.any(), sample(p))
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

    @Test fun devicePrefsNeverLeaveTheDevice() = runTest {
        val a = testLibrary()
        for (p in AllPrefs) a.set(p.any(), sample(p))
        val bytes = a.exportBackup()
        val text = GZIPInputStream(bytes.inputStream()).use { it.readBytes().decodeToString() }
        val exported = Json.parseToJsonElement(text).jsonObject.getValue("settings").jsonObject.keys
        val (device, synced) = AllPrefs.partition { it.scope == PrefScope.DEVICE }
        assertTrue(device.isNotEmpty() && synced.isNotEmpty())
        for (p in device) assertFalse(p.key in exported, p.key)
        for (p in synced) assertTrue(p.key in exported, p.key)
        val b = testLibrary()
        b.restoreBackup(bytes)
        for (p in device) assertNull(b.db.settings().get(p.key), p.key)
        for (p in synced) assertEquals(sample(p), b.prefValue(p.any()), p.key)
    }

    /** A Pref defined in core but missing from [AllPrefs] would skip both checks above. */
    @Test fun registryListsEveryPref() {
        val sources = File("src/commonMain/kotlin").walk().filter { it.extension == "kt" && it.name != "Pref.kt" }
        val registry = File("src/commonMain/kotlin/library/PrefRegistry.kt").readLines().filterNot { it.startsWith("import ") }.joinToString("\n")
        val named = Regex("""^(?:public |internal )?(?:val|fun) (\w+)(?:\([^)]*\))?\s*:\s*Pref<""")
        val onEnum = Regex("""^(?:public |internal )?val (\w+)\.\w+\s*:\s*Pref<""")
        val found = sources.flatMap { it.readLines() }.mapNotNull { line ->
            named.find(line)?.groupValues?.get(1) ?: onEnum.find(line)?.groupValues?.get(1)?.let { "$it.entries" }
        }.toList()
        assertTrue(found.size > 40, "scan found only $found")
        val missing = found.filter { !Regex("""\b${Regex.escape(it)}\b""").containsMatchIn(registry) }
        assertTrue(missing.isEmpty(), "not in AllPrefs: $missing")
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
