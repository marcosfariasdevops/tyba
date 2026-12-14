package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Quality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DownloadSettingsTest {
    @Test fun qualityFollowsPlaybackUntilSet() = runTest {
        val lib = testLibrary()
        lib.prefs.set(QualityPref, Quality.Max(720))
        assertEquals(Quality.Max(720), lib.prefs.downloadQuality().first())
        assertTrue(lib.prefs.downloadQualityFollowsPlayback().first())
        lib.prefs.set(DownloadQualityPref, Quality.Auto)
        assertEquals(Quality.Auto, lib.prefs.downloadQuality().first())
        assertFalse(lib.prefs.downloadQualityFollowsPlayback().first())
        lib.prefs.set(DownloadQualityPref, null)
        assertEquals(Quality.Max(720), lib.prefs.downloadQuality().first())
        assertTrue(lib.prefs.downloadQualityFollowsPlayback().first())
    }

    @Test fun archiveSettings() = runTest {
        val lib = testLibrary()
        assertFalse(lib.prefs.pref(ArchivePref).first())
        lib.prefs.set(ArchivePref, true)
        assertTrue(lib.prefs.pref(ArchivePref).first())
        assertEquals(DEFAULT_ARCHIVE_CAP_BYTES, lib.prefs.pref(ArchiveCapPref).first())
        lib.prefs.set(ArchiveCapPref, 5_000_000_000)
        assertEquals(5_000_000_000, lib.prefs.pref(ArchiveCapPref).first())
        assertTrue(lib.prefs.pref(ArchiveWifiOnlyPref).first())
        lib.prefs.set(ArchiveWifiOnlyPref, false)
        assertFalse(lib.prefs.pref(ArchiveWifiOnlyPref).first())
        assertTrue(lib.archiveOfferShown().first())
    }

    @Test fun acceptingTheArchiveOfferTurnsArchivingOnAndRetiresIt() = runTest {
        val lib = testLibrary()
        lib.acceptArchiveOffer()
        assertTrue(lib.prefs.pref(ArchivePref).first())
        assertFalse(lib.archiveOfferShown().first())
    }

    @Test fun decliningTheArchiveOfferRetiresItAndLeavesArchivingOff() = runTest {
        val lib = testLibrary()
        lib.declineArchiveOffer()
        assertFalse(lib.archiveOfferShown().first())
        assertFalse(lib.prefs.pref(ArchivePref).first())
    }

    @Test fun alwaysArchiveStoresClock() = runTest {
        val lib = testLibrary()
        lib.db.subscriptions().upsert(Subscription("rss", "f", "F"))
        lib.subscriptions.setAlwaysArchive(SubKey("rss", "f"), true)
        assertEquals(1_000_000L, lib.db.subscriptions().get("rss", "f")?.alwaysArchiveSinceMillis)
        lib.subscriptions.setAlwaysArchive(SubKey("rss", "f"), false)
        assertNull(lib.db.subscriptions().get("rss", "f")?.alwaysArchiveSinceMillis)
    }

    @Test fun codecsRoundTrip() {
        val d = Detail(Item("i", ContentType.VIDEO, "t", "u"), "desc", chapters = listOf(Chapter("c", 1.5)))
        assertEquals(d, decodeDetail(encodeDetail(d)))
        assertNull(decodeDetail("garbage"))
        val subs = listOf(Subtitle("/a.vtt", "en", "English"))
        assertEquals(subs, decodeSubtitles(encodeSubtitles(subs)))
        assertNull(encodeSubtitles(emptyList()))
    }
}
