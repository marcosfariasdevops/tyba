package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestResult
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

/** What every [TelegramClient] must do the same without an account and without a network; each client's test extends this. */
public abstract class TelegramClientContract {
    private val folder: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY / "tyba-telegram-${Random.nextLong().toULong()}"
    private val storageKey = ByteArray(STORAGE_KEY) { it.toByte() }

    /** A fresh client for one run. */
    protected abstract fun client(): TelegramClient

    @AfterTest public fun deleteTheFolder(): Unit = systemFileSystem().deleteRecursively(folder)

    private fun setup(storageKey: ByteArray = this.storageKey) = TelegramSetup(
        checkNotNull(TelegramKey.of("12345", "0123456789abcdef0123456789abcdef")),
        folder,
        storageKey,
        TelegramDevice("Test", "Test", "1"),
    )

    // why: a client works on its own threads, so its waits must be real ones and not runTest's
    private fun onRealTime(threads: CoroutineDispatcher = Dispatchers.Default, block: suspend () -> Unit): TestResult = runTest { withContext(threads) { withTimeout(WAIT) { block() } } }

    private suspend fun started(storageKey: ByteArray = this.storageKey): TelegramClient = client().also { it.start(setup(storageKey), TelegramRoute.Blocked) }

    @Test public fun asksForTheSignInWithNoNetwork(): TestResult = onRealTime {
        val c = started()
        assertEquals(TelegramStep.PhoneOrQrCode, c.step.first { it != TelegramStep.Starting })
        c.stop()
    }

    @Test public fun aStoppedRunIsOverAndTheNextOneOpensItsFiles(): TestResult = onRealTime {
        repeat(2) {
            val c = started()
            c.step.first { it == TelegramStep.PhoneOrQrCode }
            c.stop()
            assertEquals(TelegramStep.Stopped, c.step.value)
        }
    }

    @Test public fun stopsBeforeItStarted(): TestResult = onRealTime {
        val c = client()
        c.stop()
        assertEquals(TelegramStep.Stopped, c.step.value)
    }

    @Test public fun stopsTwice(): TestResult = onRealTime {
        val c = started()
        c.stop()
        c.stop()
        assertEquals(TelegramStep.Stopped, c.step.value)
    }

    @Test public fun whatIsStoredOpensOnlyWithItsKey(): TestResult = onRealTime {
        started().run {
            step.first { it == TelegramStep.PhoneOrQrCode }
            stop()
        }
        val c = client()
        assertEquals(TelegramRefusal.Storage, assertFailsWith<TelegramException> { c.start(setup(ByteArray(STORAGE_KEY)), TelegramRoute.Blocked) }.refusal)
        c.stop()
    }

    @Test public fun changesItsRouteWhileItRuns(): TestResult = onRealTime {
        val c = started()
        // why: nothing listens on port 1, so the client never gets past it
        listOf(TelegramRoute.Socks("127.0.0.1", 1, "u", "p"), TelegramRoute.Socks("127.0.0.1", 1, "u", "q"), TelegramRoute.Blocked).forEach { c.changeRoute(it) }
        assertEquals(TelegramStep.PhoneOrQrCode, c.step.first { it != TelegramStep.Starting })
        c.stop()
    }

    @Test public fun showsNoChannelWithoutAnAccount(): TestResult = onRealTime {
        val c = started()
        c.step.first { it == TelegramStep.PhoneOrQrCode }
        assertFailsWith<TelegramException> { c.channels() }
        assertFailsWith<TelegramException> { c.channelDetails(1, picture = true) }
        assertFailsWith<TelegramException> { c.media(1, TelegramMediaKind.VIDEO, "", null, 1) }
        assertFailsWith<TelegramException> { c.media(1, 1) }
        assertFailsWith<TelegramException> { c.picture(1, null, whole = false) }
        assertFailsWith<TelegramException> { c.mediaAfter(1, TelegramMediaKind.PICTURE, 0, 1) }
        assertFailsWith<TelegramException> { c.album(1, 1) }
        assertFailsWith<TelegramException> { c.file(1, 1, TELEGRAM_SENT_FILE) }
        c.stop()
    }

    private companion object {
        const val STORAGE_KEY = 32
        val WAIT = 30.seconds
    }
}
