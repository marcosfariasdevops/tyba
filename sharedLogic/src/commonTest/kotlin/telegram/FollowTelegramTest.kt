package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.diagnoseSourceError
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.setupMissing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.sourceLimitRetryAt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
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

    /** Waits until the subscription's stored state is as [wanted]. */
    private suspend fun awaitSub(wanted: (Subscription) -> Boolean): Subscription = checkNotNull(graph.subscriptions.of(TELEGRAM_SOURCE, HARBOR.toString()).first { it != null && wanted(it) })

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

    @Test fun withNoAccountTheSubscriptionSaysSoAndGoesOnOnceThereIsOne() = onThreads {
        server.media = listOf(video(1))
        followed()
        telegram.signOut()
        assertEquals(SourceErrorKind.ACCOUNT, awaitSub { it.lastError != null }.lastError?.setupMissing())
        val result = refresh()
        assertEquals(0, result.noExtension)
        val cause = graph.feed.failureCauses.first { it.isNotEmpty() }.getValue(SubKey(TELEGRAM_SOURCE, HARBOR.toString()))
        assertEquals(SourceErrorKind.ACCOUNT, diagnoseSourceError(cause))
        assertTrue(inFeed(1))
        server.media += video(2)
        signIn()
        telegram.pick(TelegramPick(HARBOR, "Harbor Clips"))
        awaitSub { it.lastError == null }
        assertTrue(inFeed(2))
    }

    @Test fun aChannelNotChosenHereSaysSo() = onThreads {
        followed()
        telegram.pick(TelegramPick(PRESS, "Paper Press"))
        telegram.unpick(HARBOR)
        refresh()
        assertEquals(SourceErrorKind.NOT_CHOSEN, sub().lastError?.setupMissing())
        telegram.unpick(PRESS)
        assertEquals(SourceErrorKind.NOT_CHOSEN, diagnoseSourceError(graph.sourceCalls.absence(TELEGRAM_SOURCE)))
    }

    @Test fun aChannelTheAccountLeftIsAFailure() = onThreads {
        followed()
        server.gone = setOf(HARBOR)
        assertEquals(1, refresh().failed.size)
        val error = sub().lastError
        assertNull(error?.setupMissing())
        assertTrue("left" in error.orEmpty())
    }
}
