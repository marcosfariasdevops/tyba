package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.Ad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAdBreaks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.concurrent.copyOnWriteList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okio.ByteString
import okio.ByteString.Companion.encodeUtf8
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

    /** The messages with media of every channel, in any order. */
    @Volatile public var media: List<TelegramMedia> = emptyList()

    /** The files of the messages: by channel, message and [TelegramMediaFile.id]. */
    @Volatile public var files: Map<Triple<Long, Long, Long>, FakeTelegramFile> = emptyMap()

    /** The sponsored message of each channel that has one, and how often one was asked for. */
    @Volatile public var ads: Map<Long, Ad> = emptyMap()
    public val adAsks: MutableStateFlow<Int> = MutableStateFlow(0)

    /** The ads over a video, by its channel and message; each asking counts in [adAsks] too. */
    @Volatile public var videoAds: Map<Pair<Long, Long>, VideoAdBreaks> = emptyMap()

    /** How many more lists of messages it answers before the connection fails; null for all. */
    @Volatile public var listsLeft: Int? = null

    /** How often the media kept on the device was cut. */
    public val trims: MutableStateFlow<Int> = MutableStateFlow(0)

    /** The picture of every channel and message that has one. */
    @Volatile public var picture: ByteString = "picture".encodeUtf8()

    /** What a message that is a picture answers with when the whole of it is asked for. */
    @Volatile public var wholePicture: ByteString = "whole picture".encodeUtf8()

    /** Channels that are private now, or that the account left. */
    @Volatile public var gone: Set<Long> = emptySet()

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

    override suspend fun channelDetails(id: Long, picture: Boolean): TelegramChannelDetails {
        askSignedIn()
        val details = telegram.channels.entries.firstOrNull { it.key.id == id && id !in telegram.gone }?.value
        return details?.let { if (picture) it else it.copy(photo = null) } ?: throw TelegramException(TelegramRefusal.Channel)
    }

    override suspend fun media(channel: Long, kind: TelegramMediaKind, query: String, before: Long?, limit: Int): List<TelegramMedia> = list(channel)
        .filter { it.kind == kind && (before == null || it.message < before) && (query in it.caption || query in it.fileName || query in it.title) }
        .sortedByDescending { it.message }
        .take(limit)

    override suspend fun media(channel: Long, message: Long): TelegramMedia? = inside(channel).firstOrNull { it.message == message }

    override suspend fun mediaAfter(channel: Long, kind: TelegramMediaKind, after: Long, limit: Int): List<TelegramMedia> = inside(channel).filter { it.kind == kind && it.message > after }.sortedBy { it.message }.take(limit)

    override suspend fun album(channel: Long, message: Long): List<TelegramMedia> {
        val all = inside(channel)
        val asked = all.firstOrNull { it.message == message } ?: return emptyList()
        return if (asked.album == null) listOf(asked) else all.filter { it.album == asked.album }.sortedBy { it.message }
    }

    override suspend fun picture(channel: Long, message: Long?, whole: Boolean): ByteString? = inside(channel).let { all -> (if (whole) telegram.wholePicture else telegram.picture).takeIf { message == null || all.any { it.message == message && it.hasPicture } } }

    private suspend fun list(channel: Long): List<TelegramMedia> {
        telegram.listsLeft?.let { if (it > 0) telegram.listsLeft = it - 1 else throw TelegramException(TelegramRefusal.NoAnswer) }
        return inside(channel)
    }

    private suspend fun inside(channel: Long): List<TelegramMedia> {
        askSignedIn()
        if (channel in telegram.gone || telegram.channels.keys.none { it.id == channel }) throw TelegramException(TelegramRefusal.Channel)
        return telegram.media.filter { it.channel == channel }
    }

    override suspend fun file(channel: Long, message: Long, file: Long): TelegramFile? {
        inside(channel)
        return telegram.files[Triple(channel, message, file)]?.inRun()
    }

    override suspend fun ad(channel: Long): Ad? {
        telegram.adAsks.update { it + 1 }
        inside(channel)
        return telegram.ads[channel]
    }

    override suspend fun videoAds(channel: Long, message: Long): VideoAdBreaks? {
        telegram.adAsks.update { it + 1 }
        inside(channel)
        return telegram.videoAds[channel to message]
    }

    override suspend fun trimCache() = telegram.trims.update { it + 1 }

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
