package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoIndex
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The repos of Settings > Sources & extensions are asked together (docs/ui.md). */
@OptIn(ExperimentalCoroutinesApi::class)
class RepoPreviewsTest {
    private fun preview(url: String) = RepoPreview(url, RepoIndex("k", emptyList()), KeyCheck.Trusted)

    private class Answer(val urls: List<String>, val error: String?)

    // why: what already shows stays where it is, so a tap cannot land on a row that moved in under it
    @Test fun lateAnswersGoBelowAndTheResultKeepsTheReposOrder() = runTest {
        val answers = mutableListOf<Answer>()
        val all = previewRepos(listOf("a", "b", "c"), { url ->
            delay(mapOf("a" to 300L, "b" to 200L, "c" to 100L).getValue(url))
            preview(url)
        }) { previews, error -> answers += Answer(previews.map { it.url }, error) }
        assertEquals(listOf(listOf("c"), listOf("c", "b"), listOf("c", "b", "a")), answers.map { it.urls })
        assertEquals(listOf("a", "b", "c"), all.map { it.url })
        assertEquals(300, currentTime)
    }

    @Test fun aRepoThatHangsHoldsBackNoneOfTheOthersAndIsCancelledWithTheCaller() = runTest {
        var shown = emptyList<String>()
        var cancelled = false
        val job = launch {
            previewRepos(listOf("dead", "b", "c"), { url ->
                if (url == "dead") {
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled = true
                    }
                }
                preview(url)
            }) { previews, _ -> shown = previews.map { it.url } }
        }
        runCurrent()
        assertEquals(listOf("b", "c"), shown)
        job.cancel()
        advanceUntilIdle()
        assertTrue(cancelled)
    }

    @Test fun aRepoThatFailsStopsNoneOfTheOthers() = runTest {
        var last = Answer(emptyList(), null)
        previewRepos(listOf("first", "b", "second", "c"), { url ->
            if (url == "first") delay(100)
            check(url.length == 1) { url }
            preview(url)
        }) { previews, error -> last = Answer(previews.map { it.url }, error) }
        assertEquals(listOf("b", "c"), last.urls)
        // why: as before, the note names the last failed repo of the list, not the one that failed last
        assertTrue("second" in last.error.orEmpty(), last.error)
    }

    @Test fun noErrorWhenEveryRepoAnswers() = runTest {
        var last = Answer(emptyList(), "none yet")
        previewRepos(listOf("a"), { preview(it) }) { previews, error -> last = Answer(previews.map { it.url }, error) }
        assertNull(last.error)
    }

    @Test fun atMostFourAreAskedAtOnce() = runTest {
        var open = 0
        var most = 0
        var asked = 0
        previewRepos(List(10) { "r$it" }, { url ->
            asked++
            most = maxOf(most, ++open)
            delay(100)
            open--
            preview(url)
        }) { _, _ -> }
        assertEquals(10, asked)
        assertEquals(4, most)
        assertEquals(300, currentTime)
    }
}
