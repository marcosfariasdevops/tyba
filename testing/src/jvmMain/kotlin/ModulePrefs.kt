package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.extensionapi.WebViewCookie
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupLastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupSectionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonSourceLink
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.backupSectionOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseLocalShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseShelfLabelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressHour
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredAudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitleLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SubtitleKeep
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.RemoteSync
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.Retention
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohActivePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohChoice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProviderRelays
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProviderServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxySetting
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ServerFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFilterPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRelaysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.WindscribeAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.Hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.HintsSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeyCombo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleBackgroundAlphaPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerDetails
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayRoute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RemotePlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.WireItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPick
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPicks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPicksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSession
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerPushedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.FilmFacts
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ListMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationAskedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationNeed
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import java.io.File
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.jar.JarFile
import java.util.zip.GZIPInputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The id standing in for an extension or source in a module's list, for prefs whose key holds one. */
public const val SAMPLE_ID: String = "sample.ext"

/**
 * Checks a module's Prefs from its compiled classes, so a Pref nobody listed cannot skip the checks.
 * [anchor] is any class of the module (its output root is scanned). Every Pref held by a static field or returned by a
 * no-argument static method must be in [prefs] (by identity); every static method returning a Pref from arguments
 * (a family, such as one keyed by extension id) must be named in [families], with one instance in [prefs].
 * Then each listed Pref round-trips and backups keep device prefs out and restore synced ones.
 */
public suspend fun checkModulePrefs(anchor: Class<*>, prefs: List<Pref<*>>, families: Set<String> = emptySet()) {
    val found = declaredPrefs(anchor)
    val listed = prefs.map { System.identityHashCode(it) to it }.toMap()
    val missing = found.prefs.filter { System.identityHashCode(it.value) !in listed }.keys
    assertTrue(found.prefs.isNotEmpty(), "no Pref found in the classes of ${anchor.name}")
    assertTrue(missing.isEmpty(), "declared but not in the list: $missing")
    assertEquals(found.families, families, "Pref families declared by the module")
    assertEquals(prefs.size, prefs.map { it.key }.toSet().size, "duplicate Pref keys")

    val a = testGraph()
    for (p in prefs) {
        val any = p.any()
        val v = samplePref(p)
        a.prefs.set(any, v)
        assertEquals(v, a.prefs.prefValue(any), p.key)
        assertEquals(v, a.prefs.pref(any).first(), p.key)
        a.prefs.set(any, p.default)
        assertEquals(p.default, a.prefs.prefValue(any), p.key)
    }
    for (p in prefs) a.prefs.set(p.any(), samplePref(p))
    val bytes = a.backup.export()
    val text = GZIPInputStream(bytes.inputStream()).use { it.readBytes().decodeToString() }
    val b = testGraph()
    b.backup.restore(bytes)
    for (p in prefs) {
        // why: a plain backup.export() holds no Secrets, so a key routed there is not in this file
        val travels = backupSectionOf(p.key).let { it != null && it != BackupSection.SECRETS }
        assertEquals(travels, "\"${p.key}\"" in text, "exported: ${p.key}")
        assertEquals(if (travels) samplePref(p) else p.default, b.prefs.prefValue(p.any()), "restored: ${p.key}")
    }
}

@Suppress("UNCHECKED_CAST")
private fun Pref<*>.any(): Pref<Any?> = this as Pref<Any?>

private class Declared(val prefs: Map<String, Pref<*>>, val families: Set<String>)

private fun declaredPrefs(anchor: Class<*>): Declared {
    val prefs = LinkedHashMap<String, Pref<*>>()
    val families = sortedSetOf<String>()
    for (name in classNames(anchor)) {
        // why: Pref.kt's builders (boolPref, enumPref...) make a Pref, they are not one module's family
        if (name == Pref::class.java.name + "Kt") continue
        val c = Class.forName(name, false, anchor.classLoader)
        if (c.isSynthetic || c.isAnonymousClass) continue
        val instance = if (c.declaredFields.any { it.name == "INSTANCE" && Modifier.isStatic(it.modifiers) }) c.getDeclaredField("INSTANCE").also { it.isAccessible = true }.get(null) else null
        fun add(what: String, value: Any?) {
            if (value is Pref<*>) prefs["${c.simpleName}.$what"] = value
        }
        for (f in c.declaredFields) {
            if (!Pref::class.java.isAssignableFrom(f.type) || f.isSynthetic) continue
            if (!Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            add(f.name, f.get(null))
        }
        for (m in c.declaredMethods) {
            if (!Pref::class.java.isAssignableFrom(m.returnType) || m.isSynthetic || Regex("""\$(default|lambda|\d)""").containsMatchIn(m.name)) continue
            val static = Modifier.isStatic(m.modifiers)
            val receiver = if (static) null else instance
            if (!static && receiver == null && !c.isEnum) continue
            if (m.parameterCount == 0 && (static || receiver != null)) {
                m.isAccessible = true
                add(m.cleanName(), m.invoke(receiver))
            } else if (static || c.isEnum) {
                families += "${c.simpleName}.${m.cleanName()}"
            }
        }
    }
    return Declared(prefs, families)
}

private fun Method.cleanName(): String = name.substringBefore('$')

/** Fully qualified names of the classes in the output root (a directory or a jar) that holds [anchor]. */
private fun classNames(anchor: Class<*>): List<String> {
    val root = File(anchor.protectionDomain.codeSource.location.toURI())
    val entries = if (root.isDirectory) {
        root.walk().filter { it.isFile }.map { it.relativeTo(root).path }.toList()
    } else {
        JarFile(root).use { jar -> jar.entries().asSequence().map { it.name }.toList() }
    }
    return entries.filter { it.endsWith(".class") && !it.startsWith("META-INF") && !it.endsWith("module-info.class") }
        .map { it.removeSuffix(".class").replace(File.separatorChar, '.').replace('/', '.') }
}

/** A value other than the default that [p] can store, one rule for every module. */
public fun samplePref(p: Pref<*>): Any = samples[p.key] ?: when {
    p.key.startsWith("datasaver.images.") -> ImageQuality.LOW

    p.key.endsWith(".density") -> FeedDensity.LIST

    p.key.startsWith("segments.") && p.key.endsWith(".color") -> 0xFF112233L

    p.key.startsWith("device.audiobook.sync.") -> RemoteSync(seen = 7, pushedPartId = "c2", pushedSeconds = 12.5)

    p.key.startsWith("player.series.") && p.key.endsWith(".quality") -> Quality.Max(480)

    p.key.startsWith("player.series.") && p.key.endsWith(".speed") -> 1.5f

    else -> when (val d = p.default) {
        null -> "x"
        is Boolean -> !d
        is Enum<*> -> d.declaringJavaClass.enumConstants.first { it != d }
        is String -> d + "x"
        is Int -> d + 3
        is Long -> d + 7
        is Float -> 1.5f
        is Double -> d + 0.5
        is Set<*> -> setOf("a.example")
        is List<*> -> listOf("a query")
        else -> null
    }
} ?: error("${p.key}: add a sample value to samplePref")

private val samples: Map<String, Any> by lazy {
    mapOf(
        "device.updates.addresses" to mapOf("ext" to listOf(AddressHour(0, listOf(AddressCount("a.example", "/browse", 1))))),
        QualityPref.key to Quality.Auto,
        HintsSeenPref.key to setOf(Hint.FEED_FILTERS),
        NotificationAskedPref.key to setOf(NotificationNeed.SYNC),
        BrowseShelvesPref.key to listOf(ShelfPin("a.ext", "trending")),
        BrowseLocalShelvesPref.key to listOf(ShelfPin("a.ext", "trending")),
        BrowseShelfLabelsPref.key to listOf(ShelfLabel(ShelfPin("a.ext", "trending"), "Trending", ContentType.MUSIC)),
        BrowseTypePref.key to ContentType.MUSIC,
        HiddenWordsPref.key to listOf(HiddenWord("a b", regex = true, inChannel = true)),
        HiddenChannelsPref.key to listOf(HiddenChannel("s", "c", "N")),
        RemovedDownloadsPref.key to listOf(RemovedDownload("s", "i", "T", "C", 1)),
        TunnelServersPref.key to listOf(TunnelServer("a", "[Interface]")),
        trackerAccountPref(TrackerService.ANILIST).key to TrackerAccount("t", null, 9, "Ann", "id"),
        trackerAccountPref(TrackerService.MAL).key to TrackerAccount("t", "r", 9, "Ann", "id"),
        trackerClientIdPref(TrackerService.ANILIST).key to "31482",
        trackerClientIdPref(TrackerService.MAL).key to "0123456789abcdef".repeat(2),
        trackerPushedPref(TrackerService.ANILIST).key to mapOf("tracked|s|1" to "f"),
        trackerPushedPref(TrackerService.MAL).key to mapOf("tracked|s|1" to "f"),
        TunnelProviderPref.key to WindscribeAccount("k", listOf("10.0.0.2/32"), "p", 443, listOf("10.255.255.1")),
        TunnelRelaysPref.key to ProviderRelays(5, listOf(ProviderServer("a-1", "se", "Sweden", "Gothenburg", "k", "192.0.2.1"))),
        TunnelFilterPref.key to ServerFilter("se"),
        DohActivePref.key to DohChoice(DohProvider.GOOGLE),
        ArchiveRulesPref.key to listOf(ArchiveRule("s", ContentType.MUSIC, 60, ArchiveAction.MAX_QUALITY, 480)),
        MeteredQualityPref.key to Quality.Max(360),
        MeteredAudioQualityPref.key to AudioQuality.LOW,
        DownloadQualityPref.key to Quality.Max(480),
        DownloadSubtitlesPref.key to SubtitleKeep.ALL,
        DownloadSubtitleLanguagesPref.key to "ja,pt",
        SearchTriggerPref.key to ":",
        rateLimitPref(SAMPLE_ID).key to RateLimit.Fixed(30),
        historyKeepPref(SAMPLE_ID).key to Retention.DAYS_30,
        sourceStatsPref(SAMPLE_ID).key to SourceStats(heavy = true, failures = 2),
        ProxyPref.key to ProxySetting(ProxyType.SOCKS, "127.0.0.1", 9050),
        ShortcutsPref.key to Keymap.Default.replace(Shortcut.Quit, 0, KeyCombo("x", ctrl = true)),
        DownloadLocationPref.key to "/tmp/d",
        AutoBackupFolderPref.key to "abc",
        AutoBackupLastPref.key to "123",
        AutoBackupKeepPref.key to 5,
        AutoBackupSectionsPref.key to setOf(BackupSection.TITLES),
        "import.mihonSources" to listOf(MihonSourceLink(1, "Harbor", SAMPLE_ID, 2, "https://a.example")),
        VolumeBlockPref.key to 25,
        extensionSettingPref(SAMPLE_ID, "region").key to "BR",
        webViewCookiesPref(SAMPLE_ID).key to listOf(WebViewCookie("sid", "v", "example.com")),
        workReadingModePref(SAMPLE_ID, SAMPLE_ID).key to ReadingMode.VERTICAL,
        workReaderPref(PageGapPref, SAMPLE_ID, SAMPLE_ID).key to PageGap.LARGE,
        DeviceNamePref.key to "Desk",
        "device.sync.refetch" to mapOf("peer" to setOf(SyncType.HISTORY, SyncType.FEED)),
        "device.sync.refetch.from" to mapOf("peer" to mapOf("history" to 5L)),
        "device.sync.seen" to mapOf("peer" to 1_234L),
        "device.sync.offSince" to mapOf("PLAYLISTS" to 5_678L),
        "device.sync.details" to mapOf("peer" to PeerDetails(app = "0.14.2", platform = "Android 16", protocol = 3, sent = 2, takes = listOf("QUEUE"), relays = true)),
        "library.film:$SAMPLE_ID/$SAMPLE_ID" to FilmFacts(ContentRating.EROTICA, "c", "Dockside"),
        "lists.mark.tag:$SAMPLE_ID" to ListMark(pinned = true, madeAtMillis = 5),
        "lists.mark.view:$SAMPLE_ID" to ListMark(pinned = true, madeAtMillis = 6),
        TelegramKeyPref.key to checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2))),
        TelegramSessionPref.key to TelegramSession(7, "Ann", "a2V5"),
        TelegramPicksPref.key to TelegramPicks(7, listOf(TelegramPick(-100, "Harbor Clips"))),
        relayRoutePref(SAMPLE_ID).key to RelayRoute.Through("peer"),
        HandoffPref.key to RemotePlayback("d", "Desk", WireItem("yt", "v", ContentType.VIDEO, "V", "u"), 5_000, playing = false, atMillis = 9),
        SubtitleBackgroundAlphaPref.key to 0.85f,
    )
}
