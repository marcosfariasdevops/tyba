package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.Ad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAdBreaks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BuiltInFailure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceErrorKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import okio.ByteString
import okio.IOException
import okio.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** How long to leave Telegram alone when it asks for a pause and does not say for how long. */
private val UNSAID_WAIT = 1.minutes

/** Where a [TelegramClient] stands with the account. */
public sealed interface TelegramStep {
    /** Not ready to be asked for anything yet. */
    public data object Starting : TelegramStep

    /** Waits for a phone number, or to be asked for a QR code. */
    public data object PhoneOrQrCode : TelegramStep

    /** Another device of the person has to open [link], shown as a QR code. Telegram renews it, which comes as a new step. */
    public data class QrCode(val link: String) : TelegramStep {
        // why: whoever opens the link is signed in, so it must not reach a log line or a crash report
        override fun toString(): String = "QrCode"
    }

    /** Waits for the code sent [by] this way; [digits] is 0 when Telegram does not say how long it is, [again] how it can be sent next, if at all. */
    public data class Code(val by: TelegramCodeWay, val digits: Int, val again: TelegramCodeWay?) : TelegramStep

    /** Waits for the two-step password; [hint] is the person's own, often empty. */
    public data class Password(val hint: String) : TelegramStep {
        override fun toString(): String = "Password"
    }

    /** Telegram asks for something this app does not do: a new account, an e-mail address or a payment. */
    public data object Unsupported : TelegramStep

    public data object SignedIn : TelegramStep

    /** The session was ended, here or from another device, and the run with it. */
    public data object Over : TelegramStep

    /** The run is over and the session, if there is one, is not: this device stopped it, or it could not go on. */
    public data object Stopped : TelegramStep

    /** Whether the run is over, so nothing can be asked of it. */
    public val isLast: Boolean get() = this == Over || this == Stopped
}

/** How a sign-in code travels. */
public enum class TelegramCodeWay { TELEGRAM_APP, SMS, CALL, OTHER }

/** What Telegram refused, for the screen to say. */
public sealed interface TelegramRefusal {
    /** The `api_id` or `api_hash` is not one Telegram gave out, or it no longer takes it. */
    public data object Key : TelegramRefusal

    public data object PhoneNumber : TelegramRefusal

    public data object Code : TelegramRefusal

    /** The code was right once; a new one has to be sent. */
    public data object CodeExpired : TelegramRefusal

    public data object Password : TelegramRefusal

    /** Too many tries: the next one after [wait], or null when Telegram does not say. */
    public data class TooMany(val wait: Duration?) : TelegramRefusal

    /** The channel is private now, or the account is not in it. */
    public data object Channel : TelegramRefusal

    /** This device has no room for what arrives. */
    public data object Full : TelegramRefusal

    /** What is stored does not open with the key it was given. */
    public data object Storage : TelegramRefusal

    /** No answer came in time. */
    public data object NoAnswer : TelegramRefusal

    /** The library does not load on this system. */
    public data object NoLibrary : TelegramRefusal

    /** This device's secret store did not take the key or the session, so neither is kept (ADR 0023). */
    public data object SecretStore : TelegramRefusal

    public data object Other : TelegramRefusal
}

/** Telegram refused a request. The message holds only its [code] and [name], never what was sent. */
public class TelegramException(public val refusal: TelegramRefusal, code: Int = 0, name: String = "") :
    IOException(if (refusal == TelegramRefusal.NoAnswer) "Telegram did not answer" else "Telegram refused: $code $name".trimEnd()),
    BuiltInFailure {
    override val pause: Duration? get() = (refusal as? TelegramRefusal.TooMany)?.let { it.wait ?: UNSAID_WAIT }
    override val noAnswer: Boolean get() = refusal == TelegramRefusal.NoAnswer
}

/** Nobody is signed in to Telegram on this device. */
public class TelegramSignedOutException :
    IOException("No Telegram account is connected"),
    BuiltInFailure {
    override val kind: SourceErrorKind get() = SourceErrorKind.ACCOUNT
}

/** The way a client leaves the device. */
public sealed interface TelegramRoute {
    public data object Direct : TelegramRoute

    /** Through this SOCKS5 server only. */
    public data class Socks(val host: String, val port: Int, val user: String, val password: String) : TelegramRoute {
        override fun toString(): String = "Socks"
    }

    /** Nothing leaves. */
    public data object Blocked : TelegramRoute
}

/** The person signed in, as this device keeps it. */
public data class TelegramAccount(val id: Long, val name: String) {
    override fun toString(): String = "TelegramAccount"
}

/** What a [TelegramClient] starts with: what it stores in [folder] is encrypted with [storageKey], but for the media it caches. */
public class TelegramSetup(public val key: TelegramKey, public val folder: Path, public val storageKey: ByteArray, public val device: TelegramDevice)

/** How this device is listed among the person's sessions. */
public class TelegramDevice(public val model: String, public val system: String, public val appVersion: String)

/**
 * One run of a Telegram library, in the app's own words (ADR 0029): only its adapter knows which library it is. It reads, and never sends,
 * joins, leaves, deletes or marks as read; only what becomes of an [Ad] is told. Every request throws [TelegramException] when Telegram refuses it.
 */
public interface TelegramClient {
    public val step: StateFlow<TelegramStep>

    /** Opens what is stored and connects by [route]. Nothing leaves the device before the route applies, nor when this throws. */
    public suspend fun start(setup: TelegramSetup, route: TelegramRoute)

    /** Drops every connection before it goes by [route]. */
    public suspend fun changeRoute(route: TelegramRoute)

    /** Leads to [TelegramStep.QrCode]. */
    public suspend fun askQrCode()

    /** Leads to [TelegramStep.Code]; also from there and from the QR code, to try another number. */
    public suspend fun sendPhoneNumber(number: String)

    /** Sends the code by [TelegramStep.Code.again]. */
    public suspend fun sendCodeAgain()

    public suspend fun checkCode(code: String)

    public suspend fun checkPassword(password: String)

    /** The person signed in. */
    public suspend fun account(): TelegramAccount

    /** Every channel the account follows, its archive included, in Telegram's order. Groups and chats are left out here. */
    public suspend fun channels(): List<TelegramChannel>

    /** With its [picture] only when asked, of which none stays on the device, since the person may not pick the channel. */
    public suspend fun channelDetails(id: Long, picture: Boolean): TelegramChannelDetails

    /**
     * The newest messages of [channel] with media of [kind] that match [query], newest first and older than the message [before]. Fewer than
     * [limit] means that there are no more. A channel that is not there for the account throws [TelegramRefusal.Channel], here and below.
     */
    public suspend fun media(channel: Long, kind: TelegramMediaKind, query: String, before: Long?, limit: Int): List<TelegramMedia>

    /** As above, but the oldest ones newer than the message [after], oldest first. */
    public suspend fun mediaAfter(channel: Long, kind: TelegramMediaKind, after: Long, limit: Int): List<TelegramMedia>

    /** The messages sent together with [message], itself among them, oldest first; only itself for one sent alone, and none when it is gone. */
    public suspend fun album(channel: Long, message: Long): List<TelegramMedia>

    /** One message, or null when it is gone or carries no media. */
    public suspend fun media(channel: Long, message: Long): TelegramMedia?

    /**
     * The small picture of a message, or the channel's own without one; null when there is none. With [whole] a message that is a picture
     * answers with it as it was sent. It may stay on the device.
     */
    public suspend fun picture(channel: Long, message: Long?, whole: Boolean): ByteString?

    /**
     * The file [file] of a message, one of [TelegramMedia.files], as this run has it; null when it is gone. It stays on the device until
     * [trimCache] takes it.
     */
    public suspend fun file(channel: Long, message: Long, file: Long): TelegramFile?

    /** The sponsored message that Telegram has shown after the last one of [channel], with its picture; null for none. It is told of it in this run only. */
    public suspend fun ad(channel: Long): Ad?

    /** The ads that Telegram has shown over the video of [message] in [channel], and when; null for none. It is told of them in this run only. */
    public suspend fun videoAds(channel: Long, message: Long): VideoAdBreaks?

    /** Deletes the media kept on this device that is too old or too much, the least recently used first. */
    public suspend fun trimCache()

    /** Ends the session at Telegram and returns once it has; the run is over then. */
    public suspend fun signOut()

    /** Ends the run and keeps the session. The folder is free once it returns. */
    public suspend fun stop()

    /** Makes the client of one run; throws [TelegramException] with [TelegramRefusal.NoLibrary] where it cannot. */
    public fun interface Factory {
        public fun create(): TelegramClient
    }
}

/** A file of a [TelegramClient]'s run, some of which is on this device. Every request throws [TelegramException] when it is refused or the run is over. */
public interface TelegramFile {
    public val size: Long

    /** How many bytes of it are here, now and on each change. */
    public val arrived: Flow<Long>

    /** How many bytes are here from [position] on without a gap. */
    public suspend fun ready(position: Long): Long

    /** [count] bytes that are [ready] at [position]. When they are gone from the device after all, it throws and none count as [ready] any more. */
    public suspend fun read(position: Long, count: Int): ByteArray

    /** Downloads [range] in order and returns once it is here. It ends early, or throws, when another call or [stop] takes its place. It waits for a lost connection. */
    public suspend fun fetch(range: LongRange)

    /** Stops downloading; what is here stays. */
    public suspend fun stop()

    /** Deletes what is here; it can be fetched again. */
    public suspend fun delete()
}

/** What the platform brings: the clients, how the device is listed, and the [folder] of the session, which no backup of the system may copy. */
public class TelegramHost(public val clients: TelegramClient.Factory, public val folder: Path, public val device: suspend () -> TelegramDevice)
