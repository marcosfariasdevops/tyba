package io.gitlab.marcosfariasdev.tyba.sharedlogic.health

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.CallCount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChallengeKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** How often the health is worked out again while requests are made (#2313). */
@OptIn(ExperimentalCoroutinesApi::class)
class ExtensionHealthRepositoryTest {
    private class Answer(val atMillis: Long, val health: ExtensionHealth)

    private suspend fun TestScope.graph(): TestGraph {
        val graph = testGraph(defaultDispatcher = StandardTestDispatcher(testScheduler))
        graph.db.subscriptions().insertIgnore(listOf(Subscription("yt", "a", "A")))
        return graph
    }

    /** Every answer the open page gets, with when it came. */
    private fun TestScope.answers(graph: TestGraph): List<Answer> {
        val answers = mutableListOf<Answer>()
        backgroundScope.launch { graph.get<ExtensionHealthRepository>().health().collect { answers += Answer(currentTime, it.single()) } }
        runCurrent()
        return answers
    }

    @Test fun requestsAloneGiveOneAnswerASecondAndTheLastOneCounts() = runTest {
        val graph = graph()
        val answers = answers(graph)
        assertEquals(listOf(0L to 0), answers.map { it.atMillis to it.health.calls.calls })
        delay(20)
        repeat(50) {
            graph.pacers.count("yt", CallCount(1))
            delay(40)
        }
        delay(5_000)
        assertEquals(listOf(0L to 0, 1_000L to 25, 2_000L to 50), answers.map { it.atMillis to it.health.calls.calls })
    }

    @Test fun aRequestAfterAQuietSecondCountsAtOnce() = runTest {
        val graph = graph()
        val answers = answers(graph)
        delay(5_000)
        graph.pacers.count("yt", CallCount(1))
        runCurrent()
        assertEquals(5_000L to 1, answers.last().atMillis to answers.last().health.calls.calls)
    }

    @Test fun aSourceThatAsksForACheckOrPassedItShowsAtOnce() = runTest {
        val graph = graph()
        val answers = answers(graph)
        delay(10)
        graph.pacers.count("yt", CallCount(1))
        graph.pacers.challenged("yt", ChallengeKind.VERIFY, "https://a.example/")
        runCurrent()
        assertEquals(10L to HealthState.VERIFY, answers.last().atMillis to answers.last().health.state)
        delay(10)
        graph.get<ExtensionHealthRepository>().verified("yt")
        runCurrent()
        assertEquals(20L to HealthState.WORKING, answers.last().atMillis to answers.last().health.state)
    }

    @Test fun aRoundsProgressDoesNotReadTheFollowsAgain() = runTest {
        val graph = graph()
        val state = graph.get<RefreshState>().updates
        var reads = 0
        backgroundScope.launch { graph.feed.updateOverview().collect { reads++ } }
        runCurrent()
        assertEquals(1, reads)
        repeat(5) {
            state.value = UpdatesState(true, RefreshProgress(it, 5))
            runCurrent()
        }
        assertEquals(2, reads)
        state.value = UpdatesState()
        runCurrent()
        assertEquals(3, reads)
    }
}
