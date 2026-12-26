package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.Audience
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohProvider
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.FakeLoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRoute
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Runs everything on [threads], but keeps the first turn asked for after [holdTheNext] waiting until [release]. */
private class TurnsWithALateOne(private val threads: CoroutineDispatcher = Dispatchers.Default) : CoroutineDispatcher() {
    private val open = MutableStateFlow(0)
    private val holding = MutableStateFlow(false)
    private val held = CompletableDeferred<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (holding.compareAndSet(expect = true, update = false)) {
            held.complete(block)
            return
        }
        open.update { it + 1 }
        threads.dispatch(context) {
            block.run()
            open.update { it - 1 }
        }
    }

    /** Waits until nobody has a turn left, so the next one belongs to what happens after this. */
    suspend fun holdTheNext() {
        open.first { it == 0 }
        holding.value = true
    }

    suspend fun release() {
        val block = held.await()
        threads.dispatch(EmptyCoroutineContext, block)
    }
}

class TelegramTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-${Random.nextLong().toULong()}"
    private val key = checkNotNull(TelegramKey.of("12345", "0123456789abcdef".repeat(2)))
    private val graph = testGraph()
    private val server = FakeTelegram()
    private val socks = FakeLoopbackSocks()
    private val host = TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") }
    private val telegram = telegram()

    // why: a parameter with the default, because detekt's InjectDispatcher flags Dispatchers.IO used in a body
    private fun telegram(linger: Duration = 10.minutes, host: TelegramHost? = this.host, answerWait: Duration = 30.seconds, io: CoroutineDispatcher = Dispatchers.IO) = Telegram(graph.prefs, graph.network, graph.scope, io, host, socks, linger, signOutWait = 300.milliseconds, answerWait = answerWait)

    @AfterTest fun clean() = systemFileSystem().deleteRecursively(folder)

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun onRealTime(threads: CoroutineDispatcher = Dispatchers.Default, block: suspend CoroutineScope.() -> Unit): TestResult = runTest { withContext(threads) { withTimeout(30.seconds) { block() } } }

    private suspend inline fun <reified S : TelegramStep> at(): S = assertIs<S>(assertIs<TelegramState.SigningIn>(telegram.state.first { it is TelegramState.SigningIn && it.step is S }).step)

    /** A sign-in that waits for a phone number. */
    private suspend fun CoroutineScope.signingIn(): Deferred<TelegramAccount> {
        telegram.setKey(key)
        return async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }.also { at<TelegramStep.PhoneOrQrCode>() }
    }

    private suspend fun CoroutineScope.signedIn(): TelegramAccount {
        val signIn = signingIn()
        telegram.sendPhoneNumber("+5511999999999")
        telegram.checkCode(FAKE_TELEGRAM_CODE)
        return signIn.await()
    }

    @Test fun withoutAClientItIsUnavailable() = onRealTime { assertEquals(TelegramState.Unavailable, telegram(host = null).state.first()) }

    @Test fun thePersonsKeyComesFirst() = onRealTime {
        assertEquals(TelegramState.NeedsKey, telegram.state.first())
        assertEquals(TelegramRefusal.Key, assertFailsWith<TelegramException> { telegram.signIn() }.refusal)
        telegram.setKey(key)
        assertEquals(TelegramState.SignedOut(endedElsewhere = false), telegram.state.first())
        assertTrue(server.clients.isEmpty())
    }

    @Test fun signsInWithANumberACodeAndAPassword() = onRealTime {
        server.password = "horse"
        val signIn = signingIn()
        telegram.sendPhoneNumber("+5511999999999")
        assertEquals(TelegramStep.Code(TelegramCodeWay.TELEGRAM_APP, 5, TelegramCodeWay.SMS), at<TelegramStep.Code>())
        telegram.sendCodeAgain()
        telegram.state.first { it == TelegramState.SigningIn(TelegramStep.Code(TelegramCodeWay.SMS, 5, null)) }
        telegram.checkCode(FAKE_TELEGRAM_CODE)
        assertEquals(TelegramStep.Password("the usual"), at<TelegramStep.Password>())
        telegram.checkPassword("horse")
        assertEquals(server.account, signIn.await())
        assertEquals(TelegramState.SignedIn(server.account), telegram.state.first())
        assertEquals(server.account, telegram.signIn())
        assertEquals(1, server.clients.size)
    }

    @Test fun signsInWithAQrCode() = onRealTime {
        val signIn = signingIn()
        telegram.askQrCode()
        assertEquals("tg://login?token=fake", at<TelegramStep.QrCode>().link)
        server.openQrCode()
        assertEquals(server.account, signIn.await())
    }

    @Test fun whatIsRefusedCanBeTriedAgain() = onRealTime {
        server.password = "horse"
        val signIn = signingIn()
        suspend fun refused(expected: TelegramRefusal, ask: suspend () -> Unit) = assertEquals(expected, assertFailsWith<TelegramException> { ask() }.refusal)
        refused(TelegramRefusal.PhoneNumber) { telegram.sendPhoneNumber("11999999999") }
        server.refusal = TelegramRefusal.TooMany(37.seconds)
        refused(TelegramRefusal.TooMany(37.seconds)) { telegram.sendPhoneNumber("+5511999999999") }
        server.refusal = null
        telegram.sendPhoneNumber("+5511999999999")
        refused(TelegramRefusal.Code) { telegram.checkCode("00000") }
        telegram.checkCode(FAKE_TELEGRAM_CODE)
        refused(TelegramRefusal.Password) { telegram.checkPassword("donkey") }
        telegram.checkPassword("horse")
        assertEquals(server.account, signIn.await())
    }

    @Test fun aSignInGivenUpLeavesNothing() = onRealTime {
        val signIn = signingIn()
        telegram.sendPhoneNumber("+5511999999999")
        signIn.cancelAndJoin()
        assertEquals(TelegramState.SignedOut(endedElsewhere = false), telegram.state.first())
        assertEquals(TelegramStep.Stopped, server.clients.single().step.value)
        assertFalse(systemFileSystem().exists(folder))
        assertFailsWith<TelegramSignedOutException> { telegram.checkCode(FAKE_TELEGRAM_CODE) }
    }

    @Test fun oneClientServesEveryoneAndStopsAfterTheLast() = onRealTime {
        signedIn()
        val short = telegram(linger = 50.milliseconds)
        short.use { outer -> short.use { inner -> assertSame(outer, inner) } }
        val client = server.clients.last()
        assertEquals(2, server.clients.size)
        client.step.first { it == TelegramStep.Stopped }
        assertEquals(server.account, short.use { it.account() })
        assertEquals(3, server.clients.size)
    }

    @Test fun aClientInUseDoesNotStop() = onRealTime {
        signedIn()
        val short = telegram(linger = 20.milliseconds)
        short.use { }
        short.use {
            delay(200.milliseconds)
            assertEquals(TelegramStep.SignedIn, it.step.value)
        }
    }

    @Test fun aSessionEndedFromAnotherDeviceSignsOut() = onRealTime {
        signedIn()
        server.endSession()
        assertEquals(TelegramState.SignedOut(endedElsewhere = true), telegram.state.first { it is TelegramState.SignedOut })
        assertFailsWith<TelegramSignedOutException> { telegram.use { } }
        assertFalse(systemFileSystem().exists(folder))
        assertEquals(key, graph.prefs.prefValue(TelegramKeyPref))
    }

    // why: #2048. The state joins flows that each wake up in a turn of their own, and the news that the session was ended elsewhere can come after the news that it is gone
    @Test fun aSessionEndedFromAnotherDeviceNeverShowsAsAPlainSignOut() = onRealTime {
        signedIn()
        val turns = TurnsWithALateOne()
        val connected = CompletableDeferred<Unit>()
        val signedOut = CompletableDeferred<TelegramState>()
        val watching = launch(turns) {
            telegram.state.collect {
                if (it is TelegramState.SignedIn) connected.complete(Unit)
                if (it is TelegramState.SignedOut) signedOut.complete(it)
            }
        }
        connected.await()
        turns.holdTheNext()
        server.endSession()
        try {
            assertEquals(TelegramState.SignedOut(endedElsewhere = true), signedOut.await())
        } finally {
            // why: a turn that never comes would keep the collector, and with it a test that fails, from ending
            turns.release()
            watching.cancel()
        }
    }

    @Test fun aSessionEndedWhileTheAppWasClosedSignsOutAtTheNextUse() = onRealTime {
        signedIn()
        server.sessionOpen = false
        val next = telegram()
        assertFailsWith<TelegramSignedOutException> { next.use { } }
        assertEquals(TelegramState.SignedOut(endedElsewhere = true), next.state.first { it is TelegramState.SignedOut })
    }

    @Test fun filesThatDoNotOpenSignOut() = onRealTime {
        signedIn()
        val session = assertNotNull(graph.prefs.prefValue(TelegramSessionPref))
        graph.prefs.set(TelegramSessionPref, TelegramSession(session.account.id, session.account.name, "AAAA"))
        val next = telegram()
        assertEquals(TelegramRefusal.Storage, assertFailsWith<TelegramException> { next.use { } }.refusal)
        assertEquals(TelegramState.SignedOut(endedElsewhere = true), next.state.first { it is TelegramState.SignedOut })
    }

    @Test fun signingOutEndsTheSessionAndKeepsTheKey() = onRealTime {
        signedIn()
        assertTrue(telegram.signOut())
        assertFalse(server.sessionOpen)
        assertEquals(TelegramState.SignedOut(endedElsewhere = false), telegram.state.first { it is TelegramState.SignedOut })
        assertNull(graph.prefs.prefValue(TelegramSessionPref))
        assertFalse(systemFileSystem().exists(folder))
        assertEquals(key, graph.prefs.prefValue(TelegramKeyPref))
    }

    @Test fun signingOutWithNoAnswerStillForgetsAndSaysSo() = onRealTime {
        signedIn()
        server.answers = false
        assertFalse(telegram.signOut())
        assertTrue(server.sessionOpen)
        assertNull(graph.prefs.prefValue(TelegramSessionPref))
        assertFalse(systemFileSystem().exists(folder))
    }

    @Test fun anotherKeySignsOutAndTheSameOneDoesNot() = onRealTime {
        signedIn()
        telegram.setKey(key)
        assertIs<TelegramState.SignedIn>(telegram.state.first())
        telegram.setKey(null)
        assertFalse(server.sessionOpen)
        assertEquals(TelegramState.NeedsKey, telegram.state.first { it == TelegramState.NeedsKey })
    }

    @Test fun followsTheAppsNetworkAndClosesTheLoopbackServerBetweenTwoWays() = onRealTime {
        graph.network.apply(NetworkSettings(doh = DohProvider.QUAD9))
        signedIn()
        val client = server.clients.single()
        val first = TelegramRoute.Socks("127.0.0.1", 40_000, "tyba", "fake")
        assertEquals(listOf(TelegramRoute.Blocked, first), client.routes.toList())
        graph.network.apply(NetworkSettings(doh = DohProvider.CLOUDFLARE))
        while (client.routes.size < 4) delay(5.milliseconds)
        assertEquals(listOf(TelegramRoute.Blocked, first, TelegramRoute.Blocked, first.copy(port = 40_001)), client.routes.toList())
        graph.network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        while (client.routes.size < 6) delay(5.milliseconds)
        assertEquals(TelegramRoute.Blocked, client.routes.last())
        assertFalse(socks.isOpen)
        graph.network.apply(NetworkSettings(tunnel = TunnelRoute(9000, "u", "p")))
        while (client.routes.size < 7) delay(5.milliseconds)
        assertEquals(TelegramRoute.Socks("127.0.0.1", 9000, "u", "p"), client.routes.last())
    }

    @Test fun aClientThatCannotChangeItsRouteStops() = onRealTime {
        signedIn()
        val client = server.clients.single()
        server.routeRefusal = TelegramRefusal.Other
        graph.network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
        client.step.first { it == TelegramStep.Stopped }
        assertIs<TelegramState.SignedIn>(telegram.state.first())
        server.routeRefusal = null
        assertEquals(server.account, telegram.use { it.account() })
    }

    @Test fun aClientThatStopsByItselfKeepsTheAccount() = onRealTime {
        signedIn()
        server.clients.single().stop()
        assertEquals(server.account, telegram.use { it.account() })
        assertEquals(2, server.clients.size)
        assertTrue(server.sessionOpen)
        assertEquals(TelegramState.SignedIn(server.account), telegram.state.first())
    }

    @Test fun aSignInWhoseRouteFailsLeavesNothing() = onRealTime {
        // why: a sign-in that fails must not end the test with it
        supervisorScope {
            val signIn = signingIn()
            server.routeRefusal = TelegramRefusal.Other
            graph.network.apply(NetworkSettings(tunnel = TunnelRoute(null)))
            assertFailsWith<TelegramSignedOutException> { signIn.await() }
            assertFalse(systemFileSystem().exists(folder))
            assertEquals(TelegramState.SignedOut(endedElsewhere = false), telegram.state.first { it is TelegramState.SignedOut })
        }
    }

    @Test fun aSignInWhoseAccountIsNeverAnsweredEndsAndLeavesNothing() = onRealTime {
        val short = telegram(answerWait = 50.milliseconds)
        short.setKey(key)
        // why: a scope of its own, since a sign-in that never ends cannot be cancelled either and would keep the test from ending
        val signIn = CoroutineScope(coroutineContext + Job()).async { short.signIn() }
        short.state.first { it == TelegramState.SigningIn(TelegramStep.PhoneOrQrCode) }
        server.answers = false
        server.openQrCode()
        assertEquals(TelegramRefusal.NoAnswer, assertFailsWith<TelegramException> { signIn.await() }.refusal)
        assertEquals(TelegramState.SignedOut(endedElsewhere = false), short.state.first())
        assertNull(graph.prefs.prefValue(TelegramSessionPref))
        assertEquals(TelegramStep.Stopped, server.clients.single().step.value)
        assertFalse(systemFileSystem().exists(folder))
        assertTrue(short.setKey(null))
        assertEquals(TelegramState.NeedsKey, short.state.first { it == TelegramState.NeedsKey })
    }

    @Test fun aKeyRemovedDuringTheSignInEndsIt() = onRealTime {
        // why: a sign-in that fails must not end the test with it
        supervisorScope {
            val signIn = signingIn()
            telegram.setKey(null)
            assertFailsWith<TelegramSignedOutException> { signIn.await() }
            assertNull(graph.prefs.prefValue(TelegramSessionPref))
            assertFalse(systemFileSystem().exists(folder))
        }
    }

    @Test fun aStartThatFailsLeavesNoClientBehind() = onRealTime {
        signedIn()
        val next = telegram()
        server.routeRefusal = TelegramRefusal.Other
        assertFailsWith<TelegramException> { next.use { } }
        assertEquals(TelegramStep.Stopped, server.clients.last().step.value)
        server.routeRefusal = null
        assertEquals(server.account, next.use { it.account() })
    }

    @Test fun cancellingAUseLetsTheClientGo() = onRealTime {
        signedIn()
        val short = telegram(linger = 20.milliseconds)
        val use = async(start = CoroutineStart.UNDISPATCHED) { short.use { awaitCancellation() } }
        while (server.clients.size < 2) delay(5.milliseconds)
        use.cancelAndJoin()
        server.clients.last().step.first { it == TelegramStep.Stopped }
    }

    private val harbor = TelegramPick(-100, "Harbor Clips")
    private val press = TelegramPick(-200, "Paper Press", TelegramContent.COMICS, Audience.GENERAL)

    @Test fun listsTheChannelsOfTheAccountAndTheirDetails() = onRealTime {
        assertFailsWith<TelegramSignedOutException> { telegram.channels() }
        val channel = TelegramChannel(-100, "Harbor Clips")
        server.channels = mapOf(channel to TelegramChannelDetails(48_000, null))
        signedIn()
        assertEquals(listOf(channel), telegram.channels())
        assertEquals(48_000, telegram.channelDetails(-100).subscribers)
        assertFailsWith<TelegramException> { telegram.channelDetails(-300) }
    }

    @Test fun aRequestWithNoAnswerFailsInsteadOfWaitingForever() = onRealTime {
        signedIn()
        server.answers = false
        assertEquals(TelegramRefusal.NoAnswer, assertFailsWith<TelegramException> { telegram(answerWait = 50.milliseconds).channels() }.refusal)
    }

    @Test fun picksChangeAndGoOneByOne() = onRealTime {
        assertFailsWith<TelegramSignedOutException> { telegram.pick(harbor) }
        signedIn()
        assertEquals(emptyList(), telegram.picks.first())
        telegram.pick(harbor)
        telegram.pick(press)
        assertEquals(listOf(harbor, press), telegram.picks.first { it.size == 2 })
        telegram.pick(harbor.copy(content = TelegramContent.VIDEO))
        assertEquals(listOf(harbor.copy(content = TelegramContent.VIDEO), press), telegram.picks.first { it.first().content == TelegramContent.VIDEO })
        telegram.unpick(harbor.id)
        assertEquals(listOf(press), telegram.picks.first { it.size == 1 })
    }

    @Test fun theSameAccountFindsItsPicksAgain() = onRealTime {
        signedIn()
        telegram.pick(harbor)
        telegram.signOut()
        assertEquals(emptyList(), telegram.picks.first { it.isEmpty() })
        signedIn()
        assertEquals(listOf(harbor), telegram.picks.first { it.isNotEmpty() })
    }

    @Test fun anotherAccountStartsWithNoPick() = onRealTime {
        signedIn()
        graph.prefs.set(TelegramPicksPref, TelegramPicks(server.account.id + 1, listOf(harbor)))
        assertEquals(emptyList(), telegram.picks.first())
        telegram.signOut()
        signedIn()
        assertNull(graph.prefs.prefValue(TelegramPicksPref))
    }
}
