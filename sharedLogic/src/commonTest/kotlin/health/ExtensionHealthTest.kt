package io.gitlab.marcosfariasdev.tyba.sharedlogic.health

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.HourCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Silent
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.SourceStats
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpResponse
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimit
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RateLimitedHttp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VideoWaits
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

private const val HOUR = 3_600_000L
private const val NOW = 500_000 * HOUR + 60_000

class ExtensionHealthTest {
    private fun state(
        challenge: ChallengeKind? = null,
        calls: CallCount = CallCount(20),
        gap: Long = 0,
        stats: SourceStats = SourceStats(),
        failed: Int = 0,
        waits: VideoWaits = VideoWaits(emptyList(), 20_000),
    ) = healthState(challenge, calls, gap, stats, failed, waits, NOW)

    @Test fun whatTheSiteAsksForComesBeforeEverythingElse() {
        assertEquals(HealthState.VERIFY, state(ChallengeKind.VERIFY, failed = 3))
        assertEquals(HealthState.SIGN_IN, state(ChallengeKind.SIGN_IN, gap = 1_000))
    }

    @Test fun aSourceIsLimitedWhileItWaitsToRetryOrKeepsASlowerPaceAfterARefusal() {
        assertEquals(HealthState.LIMITED, state(stats = SourceStats(retryAtMillis = NOW + 1)))
        assertEquals(HealthState.LIMITED, state(calls = CallCount(20, refusals = 1), gap = 500))
        assertEquals(HealthState.WORKING, state(calls = CallCount(20, refusals = 1), stats = SourceStats(retryAtMillis = NOW - 1)))
    }

    @Test fun aSourceThatAnswersNothingOrFailsIsSaidSo() {
        assertEquals(HealthState.NOT_ANSWERING, state(stats = SourceStats(silent = Silent.SOURCE)))
        assertEquals(HealthState.FAILING, state(failed = 1))
        assertEquals(HealthState.FAILING, state(calls = CallCount(10, failures = 3)))
        assertEquals(HealthState.WORKING, state(calls = CallCount(5, failures = 5)))
    }

    @Test fun aSourceWhoseVideosNeedMoreThanTheShortestWaitIsSlow() {
        assertEquals(HealthState.SLOW, state(waits = VideoWaits(listOf(23_000), 46_000)))
        assertEquals(HealthState.WORKING, state(waits = VideoWaits(listOf(3_000), 20_000)))
    }

    @Test fun theHoursEndWithTheCurrentOneAndHoldWhatIsNotStoredYet() {
        val current = NOW - NOW % HOUR
        val hours = hoursOf(SourceStats(hours = listOf(HourCount(current - 2 * HOUR, 7, 1), HourCount(current, 2, 0))), CallCount(3, 1), NOW)
        assertEquals(24, hours.size)
        assertEquals(HourCalls(7, 1), hours[21])
        assertEquals(HourCalls(5, 1), hours[23])
    }

    @Test fun answeredCallsGiveTheTypicalTimeAndServerErrorsCountAsFailures() = runTest {
        val pacers = Pacers { currentTime }
        val statuses = mutableListOf(200, 200, 500)
        val http = RateLimitedHttp(
            { req ->
                delay(if (statuses.size == 3) 100 else 300)
                HttpResponse(req.url, statuses.removeFirst(), emptyMap(), "")
            },
            "ext",
            RateLimit.Off,
            pacers,
        )
        repeat(3) { http.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        val calls = pacers.pending("ext")
        assertEquals(CallCount(3, 0, 1, 400), calls.copy(addresses = emptyMap()))
        assertEquals(200, calls.typicalAnswerMillis)
    }

    @Test fun aCallThatThrowsIsAFailure() = runTest {
        val pacers = Pacers { currentTime }
        val http = RateLimitedHttp({ error("no network") }, "ext", RateLimit.Auto, pacers)
        assertFailsWith<IllegalStateException> { http.fetchWithoutRedirects(HttpRequest("https://a.example/")) }
        assertEquals(CallCount(1, failures = 1), pacers.pending("ext").copy(addresses = emptyMap()))
        assertNull(pacers.pending("ext").typicalAnswerMillis)
    }

    @Test fun aChallengeStaysUntilTheSourceAnswersAgain() {
        val pacers = Pacers()
        pacers.challenged("ext", ChallengeKind.VERIFY)
        assertEquals(ChallengeKind.VERIFY, pacers.challenge("ext"))
        pacers.challenged("ext", null)
        assertNull(pacers.challenge("ext"))
    }
}
