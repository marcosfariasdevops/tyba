package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockState
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackerSignInsTest {
    private val opened = mutableListOf<String>()

    private fun graph(answer: suspend () -> String?) = testGraph(
        loopbackRedirects = FakeLoopbackRedirects { answer() },
        http = HttpClient(MockEngine { respond("""{"data":{"Viewer":{"name":"Ann"}}}""", headers = headersOf(HttpHeaders.ContentType, "application/json")) }),
    )

    private fun TestScope.signIns(login: TrackerLogin) = TrackerSignIns(login, backgroundScope)

    private fun TrackerSignIns.begin(service: TrackerService = TrackerService.ANILIST) = start(service, "id") { opened.add(it) }

    private fun answered() = "http://localhost:47615/callback#access_token=t&expires_in=5&state=${Url(opened.last()).parameters["state"]}"

    @Test fun aNewSignInTakesThePlaceOfTheOneThatWaits() = runTest {
        val signIns = signIns(graph { if (opened.size == 1) awaitCancellation() else answered() }.trackerLogin)
        val first = signIns.begin(TrackerService.MAL)
        runCurrent()
        assertEquals(1, opened.size)
        val second = signIns.begin()
        assertEquals(SignInProgress(TrackerService.ANILIST), signIns.current.value)
        assertTrue(second.await())
        assertTrue(first.isCancelled)
        assertNull(signIns.current.value)
    }

    @Test fun theEndOfTheFirstLeavesTheSecondWaiting() = runTest {
        val signIns = signIns(graph { awaitCancellation() }.trackerLogin)
        val first = signIns.begin()
        runCurrent()
        val second = signIns.begin()
        runCurrent()
        assertTrue(first.isCancelled)
        assertEquals(2, opened.size)
        assertFalse(second.isCompleted)
        assertEquals(SignInProgress(TrackerService.ANILIST), signIns.current.value)
    }

    @Test fun aSignInGoesOnWithoutThePageThatStartedIt() = runTest {
        val back = CompletableDeferred<Unit>()
        val lib = graph {
            back.await()
            answered()
        }
        val signIns = signIns(lib.trackerLogin)
        val page = launch { signIns.begin().await() }
        runCurrent()
        page.cancelAndJoin()
        assertEquals(SignInProgress(TrackerService.ANILIST), signIns.current.value)
        back.complete(Unit)
        signIns.current.first { it == null }
        assertEquals("Ann", lib.prefs.prefValue(trackerAccountPref(TrackerService.ANILIST))?.userName)
    }

    @Test fun aSignInThatIsGivenUpFreesThePortForTheNext() = runTest {
        val signIns = signIns(graph { if (opened.size == 1) awaitCancellation() else answered() }.trackerLogin)
        signIns.begin()
        runCurrent()
        signIns.forget()
        assertNull(signIns.current.value)
        assertTrue(signIns.begin().await())
    }

    @Test fun theLockEndsASignInThatWaitsAndNoOther() = runTest {
        val lock = MutableStateFlow(LockState.LOCKED)
        val signIns = signIns(graph { awaitCancellation() }.trackerLogin)
        backgroundScope.launch { signIns.endWhenLocked(lock) }
        runCurrent()
        lock.value = LockState.OPEN
        val waiting = signIns.begin()
        runCurrent()
        assertFalse(waiting.isCompleted)
        lock.value = LockState.LOCKED
        runCurrent()
        assertTrue(waiting.isCancelled)
        assertNull(signIns.current.value)
    }
}
