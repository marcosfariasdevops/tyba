package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.sourceLimitRetryAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val HARBOR = -1_001_234L - 1_000_000_000_000L
private const val PRESS = -1_005_678L - 1_000_000_000_000L

/** #1635: a followed channel is refreshed as any other subscription. */
class FollowTelegramTest {
    private val folder = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-follow-${Random.nextLong().toULong()}"
    private val server = FakeTelegram().apply {
        channels = mapOf(TelegramChannel(HARBOR, "Harbor Clips") to TelegramChannelDetails(null, null), TelegramChannel(PRESS, "Paper Press") to TelegramChannelDetails(null, null))
    }
    private val graph = testGraph(telegramHost = TelegramHost(server, folder) { TelegramDevice("Test", "Test", "1") })
    private val telegram: Telegram = graph.get()

    private val threads = TestThreads()

    @AfterTest fun clean() {
        threads.close()
        systemFileSystem().deleteRecursively(folder)
    }

    // why: the library, the database and the timeouts run on real threads, which runTest's clock would overtake
    private fun onThreads(block: suspend CoroutineScope.() -> Unit): TestResult = runTest { threads.run { withTimeout(30.seconds) { block() } } }

    private suspend fun CoroutineScope.signIn() {
        telegram.setKey(checkNotNull(TelegramKey.of("12345", ("01234567" + "89abcdef").repeat(2))))
        val signIn = async(start = CoroutineStart.UNDISPATCHED) { telegram.signIn() }
        telegram.state.first { it is TelegramState.SigningIn && it.step == TelegramStep.PhoneOrQrCode }
        telegram.sendPhoneNumber("+5511999999999")
        telegram.checkCode(FAKE_TELEGRAM_CODE)
        signIn.await()
    }

    private suspend fun CoroutineScope.followed() {
        signIn()
        telegram.pick(TelegramPick(HARBOR, "Harbor Clips"))
        graph.subscriptions.subscribe(TELEGRAM_SOURCE, CreatorRef(HARBOR.toString(), "Harbor Clips"), emptySet())
    }

    private fun video(message: Long, channel: Long = HARBOR) = TelegramMedia(channel, message, TelegramMediaKind.VIDEO, "Clip $message", publishedAtMillis = graph.clock())

    private suspend fun sub(channel: Long = HARBOR): Subscription = assertNotNull(graph.db.subscriptions().get(TELEGRAM_SOURCE, channel.toString()))
    private suspend fun refresh() = graph.feed.refresh(RefreshMode.ALL)
    private suspend fun inFeed(message: Long): Boolean = graph.feed.item(TELEGRAM_SOURCE, telegramItemId(HARBOR, message)) != null

    private suspend fun awaitInFeed(message: Long) = graph.db.feed().observeByCreator(TELEGRAM_SOURCE, HARBOR.toString()).first { all -> all.any { it.itemId == telegramItemId(HARBOR, message) } }

    @Test fun newMessagesReachTheFeedAndNotify() = onThreads {
        graph.prefs.set(NewUploadsPref, true)
        val told = mutableListOf<String>()
        graph.device.onNewUploads = { works -> told += works.map { it.firstUnseen.title } }
        server.media = listOf(video(1))
        followed()
        assertTrue(inFeed(1))
        refresh()
        assertEquals(emptyList(), told)
        server.media += video(2)
        val result = refresh()
        assertEquals(1, result.refreshed)
        assertTrue(inFeed(2))
        assertEquals(listOf("Clip 2"), told)
        assertNull(sub().lastError)
    }

    @Test fun oneRunOfTheLibraryServesTheWholeRoundAndEndsWithIt() = onThreads {
        followed()
        telegram.pick(TelegramPick(PRESS, "Paper Press"))
        graph.subscriptions.subscribe(TELEGRAM_SOURCE, CreatorRef(PRESS.toString(), "Paper Press"), emptySet())
        telegram.rest()
        val before = server.clients.size
        assertEquals(2, refresh().refreshed)
        assertEquals(before + 1, server.clients.size)
        telegram.rest()
        assertEquals(TelegramStep.Stopped, server.clients.last().step.value)
    }

    @Test fun aPauseTelegramAsksForStopsTheRoundUntilItIsOver() = onThreads {
        followed()
        telegram.pick(TelegramPick(PRESS, "Paper Press"))
        graph.subscriptions.subscribe(TELEGRAM_SOURCE, CreatorRef(PRESS.toString(), "Paper Press"), emptySet())
        server.refusal = TelegramRefusal.TooMany(5.minutes)
        val result = refresh()
        assertEquals(emptyMap(), result.failed)
        val waits = listOf(sub(), sub(PRESS)).mapNotNull { it.sourceLimitRetryAt() }
        // why: the first channel met the limit, and the other was not asked for
        assertEquals(1, waits.size)
        assertTrue(waits.single() - graph.clock() in 4.minutes.inWholeMilliseconds..5.minutes.inWholeMilliseconds)
    }

    private suspend fun lacking(): SourceErrorKind? = graph.feed.failureCauses.first()[SubKey(TELEGRAM_SOURCE, HARBOR.toString())]?.let(::diagnoseSourceError)

    private suspend fun awaitLacking(kind: SourceErrorKind) = graph.feed.failureCauses.first { all -> all.values.any { diagnoseSourceError(it) == kind } }

    @Test fun withNoAccountTheFeedSaysSoAndNothingIsStored() = onThreads {
        server.media = listOf(video(1))
        followed()
        val stored = sub()
        telegram.signOut()
        awaitLacking(SourceErrorKind.ACCOUNT)
        val result = refresh()
        assertEquals(RefreshResult(0, emptyMap(), 0), result)
        assertNotNull(graph.feed.refreshSubscription(TELEGRAM_SOURCE, HARBOR.toString()))
        // why: the row syncs, and a paired device may have the account
        assertEquals(stored, sub())
        assertEquals(emptyList(), graph.subscriptions.failed().first())
        assertTrue(inFeed(1))
    }

    @Test fun theChannelsGoOnByThemselvesOnceTheAccountIsThere() = onThreads {
        followed()
        telegram.signOut()
        awaitLacking(SourceErrorKind.ACCOUNT)
        server.media = listOf(video(2))
        signIn()
        awaitInFeed(2)
        assertNull(lacking())
    }

    @Test fun aFirstSignInAsksForTheChannelsNext() = onThreads {
        // why: the channel was followed on another device, and this one has no account and no choice yet
        graph.db.subscriptions().upsert(Subscription(TELEGRAM_SOURCE, HARBOR.toString(), "Harbor Clips"))
        assertEquals(SourceErrorKind.ACCOUNT, lacking())
        server.media = listOf(video(1))
        signIn()
        awaitLacking(SourceErrorKind.NOT_CHOSEN)
        telegram.pick(TelegramPick(HARBOR, "Harbor Clips"))
        awaitInFeed(1)
        assertNull(lacking())
    }

    @Test fun aPauseTelegramAsksForStopsTheChannelsThatCameBack() = onThreads {
        followed()
        telegram.pick(TelegramPick(PRESS, "Paper Press"))
        graph.subscriptions.subscribe(TELEGRAM_SOURCE, CreatorRef(PRESS.toString(), "Paper Press"), emptySet())
        val picks = graph.prefs.prefValue(TelegramPicksPref)
        graph.prefs.set(TelegramPicksPref, null)
        awaitLacking(SourceErrorKind.NOT_CHOSEN)
        server.refusal = TelegramRefusal.TooMany(5.minutes)
        graph.prefs.set(TelegramPicksPref, picks)
        graph.subscriptions.all().first { all -> all.any { it.sourceLimitRetryAt() != null } }
        // why: nothing says that the other channel was left alone, so it gets the time to be asked for
        delay(300.milliseconds)
        assertEquals(1, listOf(sub(), sub(PRESS)).count { it.sourceLimitRetryAt() != null })
        assertEquals(emptyList(), graph.subscriptions.failed().first())
    }

    @Test fun aChannelNotChosenHereSaysSoBesideTheChosenOnes() = onThreads {
        followed()
        telegram.pick(TelegramPick(PRESS, "Paper Press"))
        telegram.unpick(HARBOR)
        val stored = sub()
        assertEquals(RefreshResult(0, emptyMap(), 0), refresh())
        assertEquals(stored, sub())
        assertEquals(SourceErrorKind.NOT_CHOSEN, lacking())
        assertEquals(SourceErrorKind.NOT_CHOSEN, graph.channels.info(TELEGRAM_SOURCE, HARBOR.toString()).lacks)
        telegram.unpick(PRESS)
        assertEquals(SourceErrorKind.NOT_CHOSEN, diagnoseSourceError(graph.sourceCalls.absence(TELEGRAM_SOURCE)))
    }

    @Test fun aChannelTheAccountLeftIsAFailure() = onThreads {
        followed()
        server.gone = setOf(HARBOR)
        assertEquals(1, refresh().failed.size)
        assertTrue("left" in sub().lastError.orEmpty())
        assertNull(lacking())
    }
}
