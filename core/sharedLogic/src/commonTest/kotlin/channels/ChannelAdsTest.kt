package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

/** #1634: when the ad of a channel's page is asked for, and what its service hears of it. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChannelAdsTest {
    private val asked = mutableListOf<FakeAd>()
    private var now = 1_000_000L
    private var text = "Boats for sale."

    private val source = object : AdSource {
        override fun inChannel(creatorId: String): Flow<Ad?> = flow { emit(FakeAd(title = creatorId, text = text).also { asked += it }) }
    }

    private fun TestScope.ads() = ChannelAds(backgroundScope, source, "harbor") { now }

    private fun TestScope.show(ads: ChannelAds) = backgroundScope.launch { ads.ad.collect {} }.also { runCurrent() }

    @Test fun itIsAskedForEachTimeThePageOpens() = runTest {
        val ads = ads()
        assertEquals(0, asked.size)
        val page = show(ads)
        assertSame(asked.single(), ads.ad.value)
        assertEquals("harbor", ads.ad.value?.title)
        page.cancel()
        advanceTimeBy(6_000)
        show(ads)
        assertEquals(2, asked.size)
    }

    @Test fun anAnswerIsUsedForFiveMinutes() = runTest {
        val ads = ads()
        show(ads)
        now += AD_FRESH_MILLIS - 1
        ads.arrive()
        runCurrent()
        assertEquals(1, asked.size)
        now++
        ads.arrive()
        runCurrent()
        assertEquals(2, asked.size)
        assertSame(asked.last(), ads.ad.value)
    }

    @Test fun anAdThatWasSeenIsAskedForAgainToo() = runTest {
        val ads = ads()
        show(ads)
        ads.onSeen(asked.single())
        now += AD_FRESH_MILLIS
        ads.arrive()
        runCurrent()
        assertEquals(2, asked.size)
        ads.onSeen(asked.last())
        runCurrent()
        assertEquals(listOf("seen"), asked.last().told)
    }

    @Test fun itsServiceHearsOnceThatItWasSeen() = runTest {
        val ads = ads()
        show(ads)
        val ad = asked.single()
        repeat(3) { ads.onSeen(ad) }
        ads.onOpened(ad)
        ads.onOpened(ad)
        runCurrent()
        assertEquals(listOf("seen", "opened", "opened"), ad.told)
    }

    @Test fun aReportedAdGoesAndAFailedReportDoesNot() = runTest {
        val ads = ads()
        show(ads)
        val ad = asked.single()
        ad.fails = true
        ads.onSeen(ad)
        ads.onOpened(ad)
        runCurrent()
        assertNull(ads.report(ad, null))
        ad.fails = false
        val ask = ads.report(ad, null) as AdReport.Ask
        ad.answer = AdReport.NeedsPayment
        assertEquals(AdReport.NeedsPayment, ads.report(ad, ask.options.single()))
        runCurrent()
        assertSame<Ad?>(ad, ads.ad.value)
        ad.answer = AdReport.Done
        assertEquals(AdReport.Done, ads.report(ad, ask.options.single()))
        runCurrent()
        assertNull(ads.ad.value)
        now += AD_FRESH_MILLIS
        ads.arrive()
        runCurrent()
        assertEquals(2, asked.size)
        assertNull(ads.ad.value, "the service gave the same one again")
        text = "Another ad."
        now += AD_FRESH_MILLIS
        ads.arrive()
        runCurrent()
        assertSame<Ad?>(asked.last(), ads.ad.value)
    }

    @Test fun aReportThatIsNeverAnsweredFails() = runTest {
        val ads = ads()
        val silent = object : Ad by FakeAd() {
            override suspend fun report(option: AdReportOption?): AdReport = awaitCancellation()
        }
        assertNull(ads.report(silent, null))
    }

    @Test fun aSourceWithoutAdsHasNone() = runTest {
        val ads = ChannelAds(backgroundScope, null, "harbor") { now }
        show(ads)
        assertFalse(ads.any)
        assertNull(ads.ad.value)
    }
}
