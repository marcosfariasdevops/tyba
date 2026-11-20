package io.gitlab.marcosfariasdev.tyba.core.download

import io.gitlab.marcosfariasdev.tyba.core.library.SubKey
import io.gitlab.marcosfariasdev.tyba.core.library.Subscription
import io.gitlab.marcosfariasdev.tyba.core.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.core.player.Quality
import io.gitlab.marcosfariasdev.tyba.core.player.setDefaultQuality
import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.Detail
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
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
        lib.setDefaultQuality(Quality.Max(720))
        assertEquals(Quality.Max(720), lib.downloadQuality().first())
        assertTrue(lib.downloadQualityFollowsPlayback().first())
        lib.setDownloadQuality(Quality.Auto)
        assertEquals(Quality.Auto, lib.downloadQuality().first())
        assertFalse(lib.downloadQualityFollowsPlayback().first())
        lib.setDownloadQuality(null)
        assertEquals(Quality.Max(720), lib.downloadQuality().first())
        assertTrue(lib.downloadQualityFollowsPlayback().first())
    }

    @Test fun archiveSettings() = runTest {
        val lib = testLibrary()
        assertFalse(lib.archiveEnabled().first())
        lib.setArchiveEnabled(true)
        assertTrue(lib.archiveEnabled().first())
        assertEquals(DEFAULT_ARCHIVE_CAP_BYTES, lib.archiveCapBytes().first())
        lib.setArchiveCapBytes(5_000_000_000)
        assertEquals(5_000_000_000, lib.archiveCapBytes().first())
        assertTrue(lib.archiveWifiOnly().first())
        lib.setArchiveWifiOnly(false)
        assertFalse(lib.archiveWifiOnly().first())
        assertFalse(lib.archiveCardDone().first())
        lib.setArchiveCardDone()
        assertTrue(lib.archiveCardDone().first())
    }

    @Test fun acceptingTheArchiveOfferTurnsArchivingOnAndRetiresIt() = runTest {
        val lib = testLibrary()
        lib.acceptArchiveOffer()
        assertTrue(lib.archiveEnabled().first())
        assertTrue(lib.archiveCardDone().first())
    }

    @Test fun alwaysArchiveStoresClock() = runTest {
        val lib = testLibrary()
        lib.db.subscriptions().upsert(Subscription("rss", "f", "F"))
        lib.setAlwaysArchive(SubKey("rss", "f"), true)
        assertEquals(1_000_000L, lib.db.subscriptions().get("rss", "f")?.alwaysArchiveSinceMillis)
        lib.setAlwaysArchive(SubKey("rss", "f"), false)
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
