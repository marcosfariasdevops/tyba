package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import okio.ByteString.Companion.toByteString
import kotlin.concurrent.Volatile

/** The code, the password and the refusals a [FakeTelegram] starts with. */
public const val FAKE_TELEGRAM_CODE: String = "12345"
private const val SIGNED_IN = "signed in"

/** Telegram for tests: it makes the clients and plays the servers, so nothing leaves the test. What a client stores is one file in its folder. */
public class FakeTelegram(public val account: TelegramAccount = TelegramAccount(7, "Ana")) : TelegramClient.Factory {
    /** Every client made, in order. */
    public val clients: MutableList<FakeTelegramClient> = copyOnWriteList()

    /** The two-step password, or null when the account has none. */
    @Volatile public var password: String? = null

    /** What the next requests are refused with, until it is null again. */
    @Volatile public var refusal: TelegramRefusal? = null

    /** What a change of route is refused with. */
    @Volatile public var routeRefusal: TelegramRefusal? = null

    /** False when no answer comes. */
    @Volatile public var answers: Boolean = true

    /** The channels the account follows, and what their rows add. */
    @Volatile public var channels: Map<TelegramChannel, TelegramChannelDetails> = emptyMap()

    /** Whether the session of the account is still open at Telegram. */
    @Volatile public var sessionOpen: Boolean = false

    override fun create(): TelegramClient = FakeTelegramClient(this).also { clients += it }

    /** Another device of the person opens the QR code. */
    public fun openQrCode(): Unit = clients.last().finish()

    /** Another device of the person ends the session. */
    public fun endSession() {
        sessionOpen = false
        clients.filter { it.step.value == TelegramStep.SignedIn }.forEach { it.end() }
    }
}

/** One run over [telegram]. */
public class FakeTelegramClient(private val telegram: FakeTelegram) : TelegramClient {
    private val files = systemFileSystem()
    private var setup: TelegramSetup? = null
    override val step: MutableStateFlow<TelegramStep> = MutableStateFlow(TelegramStep.Starting)

    /** The routes it was given, in order. */
    public val routes: MutableList<TelegramRoute> = copyOnWriteList()

    override suspend fun start(setup: TelegramSetup, route: TelegramRoute) {
        this.setup = setup
        val key = setup.storageKey.toByteString().hex()
        val stored = if (files.exists(setup.folder / "database")) files.read(setup.folder / "database") { readUtf8() } else null
        if (stored != null && !stored.startsWith(key)) throw TelegramException(TelegramRefusal.Storage)
        if (stored == null) store("")
        changeRoute(route)
        step.value = when {
            stored?.endsWith(SIGNED_IN) != true -> TelegramStep.PhoneOrQrCode
            telegram.sessionOpen -> TelegramStep.SignedIn
            else -> TelegramStep.Over
        }
    }

    override suspend fun changeRoute(route: TelegramRoute) {
        telegram.routeRefusal?.let { throw TelegramException(it) }
        routes += route
    }

    override suspend fun askQrCode() {
        ask()
        step.value = TelegramStep.QrCode("tg://login?token=fake")
    }

    override suspend fun sendPhoneNumber(number: String) {
        ask()
        if (!number.startsWith('+')) throw TelegramException(TelegramRefusal.PhoneNumber)
        step.value = TelegramStep.Code(TelegramCodeWay.TELEGRAM_APP, FAKE_TELEGRAM_CODE.length, TelegramCodeWay.SMS)
    }

    override suspend fun sendCodeAgain() {
        ask()
        step.value = TelegramStep.Code(TelegramCodeWay.SMS, FAKE_TELEGRAM_CODE.length, null)
    }

    override suspend fun checkCode(code: String) {
        ask()
        if (code != FAKE_TELEGRAM_CODE) throw TelegramException(TelegramRefusal.Code)
        if (telegram.password == null) finish() else step.value = TelegramStep.Password("the usual")
    }

    override suspend fun checkPassword(password: String) {
        ask()
        if (password != telegram.password) throw TelegramException(TelegramRefusal.Password)
        finish()
    }

    override suspend fun account(): TelegramAccount {
        askSignedIn()
        return telegram.account
    }

    override suspend fun channels(): List<TelegramChannel> {
        askSignedIn()
        return telegram.channels.keys.toList()
    }

    override suspend fun channelDetails(id: Long): TelegramChannelDetails {
        askSignedIn()
        return telegram.channels.entries.firstOrNull { it.key.id == id }?.value ?: throw TelegramException(TelegramRefusal.Other)
    }

    override suspend fun signOut() {
        ask()
        telegram.sessionOpen = false
        end()
    }

    override suspend fun stop() {
        if (step.value != TelegramStep.Over) step.value = TelegramStep.Stopped
    }

    internal fun finish() {
        telegram.sessionOpen = true
        store(SIGNED_IN)
        step.value = TelegramStep.SignedIn
    }

    internal fun end() {
        setup?.let { files.delete(it.folder / "database") }
        step.value = TelegramStep.Over
    }

    private fun store(what: String) {
        val here = checkNotNull(setup) { "not started" }
        files.createDirectories(here.folder)
        files.write(here.folder / "database") { writeUtf8(here.storageKey.toByteString().hex() + what) }
    }

    private suspend fun askSignedIn() {
        ask()
        if (step.value != TelegramStep.SignedIn) throw TelegramException(TelegramRefusal.Other)
    }

    private suspend fun ask() {
        if (!telegram.answers) awaitCancellation()
        telegram.refusal?.let { throw TelegramException(it) }
    }
}
