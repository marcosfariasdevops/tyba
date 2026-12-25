package io.gitlab.marcosfariasdev.tyba.sharedlogic.channels

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** #1864: when the ads over a video come and go, all of it in the time that the video is watched. */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoAdsTest {
    private val first = FakeAd(title = "First")
    private val second = FakeAd(title = "Second")
    private var breaks: VideoAdBreaks? = VideoAdBreaks(listOf(VideoAd(first, 5.seconds, 20.seconds), VideoAd(second, 5.seconds, 20.seconds)), startDelay = 10.seconds, betweenDelay = 60.seconds)
    private val asked = mutableListOf<String>()
    private var held = 0
    private val playing = MutableStateFlow<PlayItem?>(item("boat"))

    private val source = object : AdSource {
        override fun inChannel(creatorId: String): Flow<Ad?> = flowOf(null)

        override fun inVideo(itemId: String): Flow<VideoAdBreaks?> = flow {
            asked += itemId
            held++
            try {
                emit(breaks)
                awaitCancellation()
            } finally {
                held--
            }
        }
    }

    private fun item(id: String) = PlayItem("@own", id, ContentType.VIDEO, id, "u")

    private fun TestScope.ads(watched: Boolean = true) = VideoAds(backgroundScope, { source.takeIf { _ -> it == "@own" } }, playing) { currentTime }.also {
        it.watched(watched)
        runCurrent()
    }

    private fun TestScope.pass(time: Duration) {
        advanceTimeBy(time)
        runCurrent()
    }

    @Test fun theFirstComesAfterTheStartAndGoesByItself() = runTest {
        val ads = ads()
        pass(9.seconds)
        assertNull(ads.shown.value)
        pass(1.seconds)
        assertEquals(ShownAd(first, 5), ads.shown.value)
        pass(4.seconds)
        assertEquals(1, ads.shown.value?.closesIn)
        pass(1.seconds)
        assertEquals(0, ads.shown.value?.closesIn)
        pass(14.seconds)
        assertSame(first, ads.shown.value?.ad)
        pass(1.seconds)
        assertNull(ads.shown.value)
    }

    @Test fun itClosesOnlyOnceThatIsAllowed() = runTest {
        val ads = ads()
        pass(12.seconds)
        ads.close()
        assertSame(first, ads.shown.value?.ad)
        pass(3.seconds)
        ads.close()
        assertNull(ads.shown.value)
        pass(1.seconds)
        assertNull(ads.shown.value)
    }

    @Test fun theNextComesOnceAndCountsFromWhenTheLastWent() = runTest {
        val ads = ads()
        pass(15.seconds)
        ads.close()
        pass(59.seconds)
        assertNull(ads.shown.value)
        pass(2.seconds)
        assertSame(second, ads.shown.value?.ad)
        pass(10.minutes)
        assertNull(ads.shown.value)
        assertEquals(1, asked.size)
        assertEquals(0, held)
    }

    @Test fun aPauseStopsEveryTime() = runTest {
        val ads = ads()
        pass(8.seconds)
        ads.watched(false)
        pass(1.minutes)
        assertNull(ads.shown.value)
        ads.watched(true)
        pass(3.seconds)
        val before = ads.shown.value
        assertSame(first, before?.ad)
        ads.watched(false)
        pass(1.minutes)
        assertSame(first, ads.shown.value?.ad)
        assertEquals(before?.closesIn, ads.shown.value?.closesIn)
        assertEquals(1, held)
    }

    @Test fun aVideoThatIsNeverWatchedAsksForNone() = runTest {
        val ads = ads(watched = false)
        pass(1.minutes)
        assertEquals(emptyList(), asked)
        ads.watched(true)
        runCurrent()
        assertEquals(listOf("boat"), asked)
    }

    @Test fun anotherVideoHasItsOwn() = runTest {
        val ads = ads()
        pass(12.seconds)
        playing.value = item("pier")
        runCurrent()
        assertNull(ads.shown.value)
        assertEquals(listOf("boat", "pier"), asked)
        assertEquals(1, held)
        pass(10.seconds)
        assertSame(first, ads.shown.value?.ad)
        playing.value = PlayItem("other", "x", ContentType.VIDEO, "x", "u")
        pass(1.minutes)
        assertNull(ads.shown.value)
        assertEquals(0, held)
    }

    @Test fun anAnswerThatIsTooOldIsAskedForAgain() = runTest {
        breaks = breaks?.copy(betweenDelay = 6.minutes)
        val ads = ads()
        pass(15.seconds)
        ads.close()
        pass(6.minutes)
        pass(1.seconds)
        assertEquals(2, asked.size)
        assertSame(second, ads.shown.value?.ad)
    }

    @Test fun aVideoLeftWithAdsToComeLetsTheServiceGo() = runTest {
        val ads = ads()
        pass(4.seconds)
        ads.watched(false)
        pass(4.minutes)
        assertEquals(1, held)
        pass(2.minutes)
        assertEquals(0, held)
        assertEquals(1, asked.size)
        ads.watched(true)
        pass(10.seconds)
        assertEquals(2, asked.size)
        assertSame(first, ads.shown.value?.ad)
    }

    @Test fun aVideoWithoutAnyShowsNone() = runTest {
        breaks = null
        val ads = ads()
        pass(5.minutes)
        assertNull(ads.shown.value)
        assertEquals(1, asked.size)
        assertEquals(0, held)
    }

    @Test fun aReportedOneGoesAndNoMoreMeansNone() = runTest {
        val ads = ads()
        pass(11.seconds)
        first.answer = AdReport.NoMoreAds
        assertEquals(AdReport.NoMoreAds, ads.report(first, AdReportOption(okio.ByteString.EMPTY, "Scam")))
        assertNull(ads.shown.value)
        pass(5.minutes)
        assertNull(ads.shown.value)
        playing.value = item("pier")
        runCurrent()
        assertEquals(1, asked.size)
    }

    @Test fun itsServiceHearsOnceThatItWasSeen() = runTest {
        val ads = ads()
        pass(11.seconds)
        ads.onSeen(first)
        ads.onSeen(first)
        ads.onOpened(first)
        runCurrent()
        assertEquals(listOf("seen", "opened"), first.told)
    }
}
