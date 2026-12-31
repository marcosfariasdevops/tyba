package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.crypto.secureRandom
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.LoopbackSocks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.secrets.SecretVaultException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString
import okio.FileSystem
import okio.IOException
import kotlin.io.encoding.Base64
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The Telegram account of this device, for the screens. */
public sealed interface TelegramState {
    /** This build has no client. */
    public data object Unavailable : TelegramState

    /** The person has to enter their own API key first. */
    public data object NeedsKey : TelegramState

    /** [endedElsewhere]: there was an account until the session was ended from another device, or its files were gone. */
    public data class SignedOut(val endedElsewhere: Boolean) : TelegramState

    /** [Telegram.signIn] runs and waits at [step]. */
    public data class SigningIn(val step: TelegramStep) : TelegramState

    public data class SignedIn(val account: TelegramAccount) : TelegramState
}

private const val STORAGE_KEY_BYTES = 32

// why: a screen closes and the next one opens, or one track ends and the next one starts, without a new connection
private val TELEGRAM_LINGER = 30.seconds
private val TELEGRAM_SIGN_OUT_WAIT = 10.seconds

// why: with no connection the library keeps a request until there is one, and a screen would wait without a word
private val TELEGRAM_ANSWER_WAIT = 30.seconds

/**
 * The one Telegram account of this device (ADR 0029). The library runs only during a sign-in and while something [use]s it, and follows the
 * app's network: it starts by the route the network has and moves with it, or stops.
 */
public class Telegram(
    private val prefs: PrefStore,
    private val network: AppNetwork,
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher,
    /** Null where the platform has none. */
    private val host: TelegramHost?,
    private val loopback: LoopbackSocks?,
    private val linger: Duration = TELEGRAM_LINGER,
    private val signOutWait: Duration = TELEGRAM_SIGN_OUT_WAIT,
    private val answerWait: Duration = TELEGRAM_ANSWER_WAIT,
    private val fileSystem: FileSystem = systemFileSystem(),
) {
    /** One run of the library. */
    private class Run(val client: TelegramClient, var way: TelegramWay) {
        var holders = 0

        /** True once this device ends the session itself. */
        var leaving = false
        var following: Job? = null
        var lingering: Job? = null
    }

    private val lock = Mutex()
    private var run: Run? = null
    private val signInLock = Mutex()
    private val picksLock = Mutex()
    private val signing = MutableStateFlow<TelegramStep?>(null)
    private val endedElsewhere = MutableStateFlow(false)

    /** Whether this build has Telegram at all; [TelegramState.Unavailable] otherwise. */
    public val available: Boolean get() = host != null

    public val state: Flow<TelegramState> = combine(prefs.pref(TelegramKeyPref), prefs.pref(TelegramSessionPref), signing, endedElsewhere) { key, session, step, _ ->
        when {
            host == null -> TelegramState.Unavailable

            session != null -> TelegramState.SignedIn(session.account)

            step != null -> TelegramState.SigningIn(step)

            key == null -> TelegramState.NeedsKey

            // why: read now, since it is set before the session goes, and what it told this flow can come after the news of the session
            else -> TelegramState.SignedOut(endedElsewhere.value)
        }
    }.distinctUntilChanged()

    /** The channels the person picked in the account signed in, in the order they were picked; none with no account. */
    public val picks: Flow<List<TelegramPick>> = combine(prefs.pref(TelegramSessionPref), prefs.pref(TelegramPicksPref)) { session, picks ->
        picks?.takeIf { it.accountId == session?.account?.id }?.channels.orEmpty()
    }.distinctUntilChanged()

    /** What was picked last, also after a sign-out: another account takes them away. */
    internal val keptPicks: Flow<List<TelegramPick>> = prefs.pref(TelegramPicksPref).map { it?.channels.orEmpty() }.distinctUntilChanged()

    /** Stores the person's own API key, or removes it with null. Another key ends the sign-in made with the one before; returns what [signOut] did. */
    public suspend fun setKey(key: TelegramKey?): Boolean {
        if (key == prefs.prefValue(TelegramKeyPref)) return true
        val told = signOut()
        withContext(NonCancellable) {
            lock.withLock {
                run?.let { giveUp(it) }
                // why: a sign-in may have finished since, and no session may outlive the key it was made with
                if (prefs.prefValue(TelegramSessionPref) != null) forget(elsewhere = false)
                keep(TelegramKeyPref, key)
            }
        }
        return told
    }

    /**
     * Signs in, and returns once the account is connected. Meanwhile [state] says what Telegram waits for, and the functions below answer it.
     * Cancelling gives up and leaves nothing on the device.
     */
    public suspend fun signIn(): TelegramAccount = signInLock.withLock {
        prefs.prefValue(TelegramSessionPref)?.let { return@withLock it.account }
        val storageKey = secureRandom().nextBytes(STORAGE_KEY_BYTES)
        var now: Run? = null
        var connected = false
        try {
            signing.value = TelegramStep.Starting
            val started = lock.withLock {
                run?.let { end(it) }
                // why: a sign-in that a crash cut short leaves files whose key is gone
                clear()
                val key = prefs.prefValue(TelegramKeyPref) ?: throw TelegramException(TelegramRefusal.Key)
                start(key, storageKey).also { now = it }
            }
            val last = started.client.step.onEach { signing.value = it }.first { it == TelegramStep.SignedIn || it.isLast }
            if (last.isLast) throw TelegramSignedOutException()
            withContext(NonCancellable) {
                // why: nothing cancels this wait, and whoever changes the key or signs in again waits for this sign-in to end
                val account = answered { started.client.account() }
                lock.withLock {
                    // why: the key was changed or removed meanwhile, and no session may outlive the key it was made with
                    if (run !== started) throw TelegramSignedOutException()
                    // why: another account's channels mean nothing to this one, and are not this person's to see
                    picksLock.withLock { if (prefs.prefValue(TelegramPicksPref)?.accountId != account.id) prefs.set(TelegramPicksPref, null) }
                    keep(TelegramSessionPref, TelegramSession(account.id, account.name, Base64.encode(storageKey)))
                    connected = true
                }
                account
            }
        } finally {
            withContext(NonCancellable) {
                lock.withLock {
                    val mine = now?.takeIf { run === it }
                    when {
                        connected -> mine?.let(::lingerOn)

                        mine != null -> giveUp(mine)

                        // why: the run ended by itself, and what it stored is of no use
                        run == null -> clear()
                    }
                }
                endedElsewhere.value = false
                signing.value = null
            }
        }
    }

    /** Asks for the QR code another device of the person opens. */
    public suspend fun askQrCode(): Unit = answered { signingClient().askQrCode() }

    /** Sends the code to [number], written with its country code. */
    public suspend fun sendPhoneNumber(number: String): Unit = answered { signingClient().sendPhoneNumber(number) }

    /** See [TelegramClient.sendCodeAgain]. */
    public suspend fun sendCodeAgain(): Unit = answered { signingClient().sendCodeAgain() }

    public suspend fun checkCode(code: String): Unit = answered { signingClient().checkCode(code) }

    public suspend fun checkPassword(password: String): Unit = answered { signingClient().checkPassword(password) }

    /** Every channel the account follows, for the picker. */
    public suspend fun channels(): List<TelegramChannel> = answered { use { it.channels() } }

    /** What the picker shows of a channel. It waits for as long as the caller does. */
    public suspend fun channelDetails(id: Long): TelegramChannelDetails = use { it.channelDetails(id, picture = true) }

    /** What a channel's page shows of it, whose picture is asked for apart ([picture]). */
    public suspend fun channelPage(id: Long): TelegramChannelDetails = answered { use { it.channelDetails(id, picture = false) } }

    /** See [TelegramClient.media]. */
    public suspend fun media(channel: Long, kind: TelegramMediaKind, query: String, before: Long?, limit: Int): List<TelegramMedia> = answered { use { it.media(channel, kind, query, before, limit) } }

    /** See [TelegramClient.mediaAfter]. */
    public suspend fun mediaAfter(channel: Long, kind: TelegramMediaKind, after: Long, limit: Int): List<TelegramMedia> = answered { use { it.mediaAfter(channel, kind, after, limit) } }

    /** See [TelegramClient.album]. */
    public suspend fun album(channel: Long, message: Long): List<TelegramMedia> = answered { use { it.album(channel, message) } }

    /** See [TelegramClient.media]. */
    public suspend fun media(channel: Long, message: Long): TelegramMedia? = answered { listOf(use { it.media(channel, message) }) }.single()

    /** The picture an item of a picked channel names by [url], or null for another address or a channel not picked. */
    public suspend fun picture(url: String): ByteString? {
        val asked = telegramPictureOf(url) ?: return null
        // why: the address may come from sync or a backup, and only what the person chose is read (ADR 0029)
        if (picks.first().none { it.id == asked.channel }) return null
        return answered { listOf(use { it.picture(asked.channel, asked.message, asked.whole) }) }.single()
    }

    /** Picks a channel, or changes how a picked one is shown. */
    public suspend fun pick(channel: TelegramPick): Unit = changePicks { picks -> if (picks.any { it.id == channel.id }) picks.map { if (it.id == channel.id) channel else it } else picks + channel }

    /** Remembers [message] as the oldest one read for the series of a picked channel, unless one older than it is. */
    internal suspend fun setReadTo(id: Long, message: Long): Unit = changePicks { picks -> picks.map { if (it.id == id) it.copy(readTo = minOf(it.readTo ?: message, message)) else it } }

    public suspend fun unpick(id: Long): Unit = changePicks { picks -> picks.filterNot { it.id == id } }

    private suspend fun changePicks(change: (List<TelegramPick>) -> List<TelegramPick>) = picksLock.withLock {
        val account = prefs.prefValue(TelegramSessionPref)?.account?.id ?: throw TelegramSignedOutException()
        val now = prefs.prefValue(TelegramPicksPref)?.takeIf { it.accountId == account }?.channels.orEmpty()
        prefs.set(TelegramPicksPref, TelegramPicks(account, change(now)))
    }

    /** What [ask] answers, or a [TelegramException] when nothing comes in time. */
    internal suspend fun <T : Any> answered(ask: suspend () -> T): T = withTimeoutOrNull(answerWait) { ask() } ?: throw TelegramException(TelegramRefusal.NoAnswer)

    private suspend fun signingClient(): TelegramClient = lock.withLock { run }?.client ?: throw TelegramSignedOutException()

    /**
     * Ends the session and deletes what this device keeps of it. False when Telegram could not be told in time: the session is then still
     * listed among the person's devices, where they can end it.
     */
    public suspend fun signOut(): Boolean = withContext(NonCancellable) {
        if (prefs.prefValue(TelegramSessionPref) == null) return@withContext true
        val told = try {
            withTimeoutOrNull(signOutWait) {
                val now = hold()
                now.leaving = true
                val step = now.client.step.first { it != TelegramStep.Starting }
                if (step == TelegramStep.SignedIn) now.client.signOut()
                step != TelegramStep.Stopped
            }
        } catch (_: IOException) {
            false
        }
        lock.withLock {
            run?.let { end(it) }
            forget(elsewhere = false)
        }
        told == true
    }

    /** Runs [block] on the client, which starts for the first caller and stops some seconds after the last. Throws [TelegramSignedOutException] with no account. */
    internal suspend fun <T> use(block: suspend (TelegramClient) -> T): T {
        val now = hold()
        try {
            if (now.client.step.first { it != TelegramStep.Starting } != TelegramStep.SignedIn) {
                lose(now)
                // why: a run can also stop by itself, and the account is still connected then
                throw if (prefs.prefValue(TelegramSessionPref) == null) TelegramSignedOutException() else TelegramException(TelegramRefusal.Other)
            }
            return block(now.client)
        } finally {
            withContext(NonCancellable) {
                lock.withLock {
                    now.holders--
                    if (run === now && now.holders == 0) lingerOn(now)
                }
            }
        }
    }

    /** Stops the library now when nothing uses it, for a background job whose process may be frozen before the wait of a run is over. */
    public suspend fun rest(): Unit = lock.withLock { run?.let { if (it.holders == 0 && signing.value == null) end(it) } }

    private suspend fun hold(): Run = lock.withLock {
        val session = prefs.prefValue(TelegramSessionPref) ?: throw TelegramSignedOutException()
        val key = prefs.prefValue(TelegramKeyPref) ?: throw TelegramSignedOutException()
        // why: nobody noticed yet that this one stopped by itself
        run?.let { if (it.client.step.value == TelegramStep.Stopped) end(it) }
        val now = run ?: try {
            start(key, Base64.decode(session.storageKey))
        } catch (e: TelegramException) {
            if (e.refusal == TelegramRefusal.Storage) forget(elsewhere = true)
            throw e
        }
        now.lingering?.cancel()
        now.holders++
        now
    }

    private suspend fun start(key: TelegramKey, storageKey: ByteArray): Run {
        val here = host ?: throw TelegramSignedOutException()
        // why: the stored proxy or tunnel applies in a start-up coroutine, and the first connection must not leave before it (ADR 0009)
        network.awaitStored()
        // why: the first client of a process loads the library, which takes a second or two
        val client = withContext(ioDispatcher) {
            fileSystem.createDirectories(here.folder)
            here.clients.create()
        }
        val next = Run(client, TelegramWay.By(TelegramRoute.Blocked))
        var started = false
        try {
            next.client.start(TelegramSetup(key, here.folder, storageKey, here.device()), TelegramRoute.Blocked)
            // why: read only now, since a proxy or tunnel may have been turned on while the library started
            next.way = telegramWay(network.settings)
            next.client.changeRoute(route(next.way))
            started = true
        } finally {
            if (!started) end(next)
        }
        run = next
        next.following = scope.launch {
            launch { network.changes.collect { move(next, telegramWay(it)) } }
            next.client.step.first { it.isLast }
            lose(next)
        }
        return next
    }

    private suspend fun route(way: TelegramWay): TelegramRoute = when (way) {
        is TelegramWay.By -> way.route
        is TelegramWay.Loopback -> loopback?.open()?.let { TelegramRoute.Socks(it.host, it.port, it.user, it.password) } ?: TelegramRoute.Blocked
    }

    private suspend fun move(now: Run, way: TelegramWay) = lock.withLock {
        if (run !== now || way == now.way) return@withLock
        var moved = false
        try {
            if (now.way is TelegramWay.Loopback) {
                // why: what the server already dialed stays on the old proxy or resolver, so it closes with its connections before the next way opens (ADR 0009)
                now.client.changeRoute(TelegramRoute.Blocked)
                loopback?.close()
            }
            now.client.changeRoute(route(way))
            now.way = way
            moved = true
        } catch (_: IOException) {
            // why: a client that did not move may still use the old way, so it stops below instead
        } finally {
            if (!moved) end(now)
        }
    }

    /** The run ended by itself, and with it the session unless the client only stopped. */
    private suspend fun lose(now: Run) = withContext(NonCancellable) {
        lock.withLock {
            if (run !== now) return@withLock
            // why: a client that only stopped leaves the account connected, and the next use starts another
            val stopped = now.client.step.value == TelegramStep.Stopped
            end(now)
            if (stopped || prefs.prefValue(TelegramSessionPref) == null) return@withLock
            forget(elsewhere = !now.leaving)
        }
    }

    private fun lingerOn(now: Run) {
        now.lingering = scope.launch {
            delay(linger)
            lock.withLock { if (run === now && now.holders == 0) end(now) }
        }
    }

    /** Ends a sign-in that did not finish, and the session when Telegram had already opened it. */
    private suspend fun giveUp(now: Run) {
        try {
            if (now.client.step.value == TelegramStep.SignedIn) withTimeoutOrNull(signOutWait) { now.client.signOut() }
        } catch (_: IOException) {
            // why: nobody is left to tell, and the files go either way
        } finally {
            end(now)
            clear()
        }
    }

    private suspend fun end(now: Run) = withContext(NonCancellable) {
        if (run === now) run = null
        now.following?.cancel()
        now.lingering?.cancel()
        try {
            now.client.stop()
        } catch (_: IOException) {
            // why: the run is over even when the library complains while it stops
        } finally {
            loopback?.close()
        }
    }

    private suspend fun <T> keep(secret: Pref<T>, value: T) = try {
        prefs.set(secret, value)
    } catch (_: SecretVaultException) {
        throw TelegramException(TelegramRefusal.SecretStore)
    }

    private suspend fun forget(elsewhere: Boolean) {
        clear()
        endedElsewhere.value = elsewhere
        prefs.set(TelegramSessionPref, null)
    }

    private suspend fun clear() = withContext(ioDispatcher) {
        try {
            host?.let { fileSystem.deleteRecursively(it.folder) }
        } catch (_: IOException) {
            // why: a file still open on Windows; the next sign-in tries again. The database left behind does not open without its key
        }
    }
}
