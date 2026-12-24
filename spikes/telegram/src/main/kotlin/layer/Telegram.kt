package layer

import kotlinx.coroutines.flow.StateFlow
import java.nio.file.Path

/** What the rest of the app knows about Telegram. Nothing here names the library behind it. */
interface Telegram {
    val signIn: StateFlow<SignIn>
    val link: StateFlow<Link>

    /** Nothing leaves the device before [route] is in force. */
    suspend fun start(key: ApiKey, storage: Storage, route: Route)

    suspend fun changeRoute(route: Route)

    suspend fun askQrCode()

    suspend fun sendPhoneNumber(number: String)

    suspend fun sendCode(code: String)

    suspend fun sendPassword(password: String)

    /** Every channel of the account, for the picker. */
    suspend fun channels(): List<Channel>

    /** Newest first; [Page.next] asks for older ones, null at the end. */
    suspend fun videos(channel: Channel, after: Long? = null): Page

    suspend fun open(file: MediaFile): RangeReader

    /** Ends the session at Telegram and deletes what is stored. */
    suspend fun signOut()

    /** Keeps the session. */
    suspend fun stop()
}

/** The person's own, never written to a log. */
class ApiKey(val id: Int, val hash: String) {
    override fun toString() = "ApiKey(hidden)"
}

class Storage(val folder: Path, val encryptionKey: ByteArray)

sealed interface Route {
    data object Direct : Route

    class Socks(val host: String, val port: Int, val user: String = "", val password: String = "") : Route

    /** The proxy or tunnel the person chose is down. */
    data object Blocked : Route
}

sealed interface SignIn {
    data object Starting : SignIn

    data object NeedsPhoneOrQr : SignIn

    class ShowsQr(val link: String) : SignIn

    data object NeedsCode : SignIn

    class NeedsPassword(val hint: String) : SignIn

    data object Done : SignIn

    data object SignedOut : SignIn

    class Unsupported(val what: String) : SignIn
}

enum class Link { OFFLINE, CONNECTING, CONNECTING_TO_PROXY, UPDATING, READY }

class TelegramException(val code: Int, message: String) : Exception(message)

data class Channel(val id: Long, val title: String, val savingForbidden: Boolean)

/** The channel and the message name an item on every device; a library's own file ids do not. */
data class VideoItem(val channel: Long, val message: Long, val title: String, val seconds: Int, val file: MediaFile)

class Page(val items: List<VideoItem>, val next: Long?)

/** [handle] is the library's and lasts only while it runs. */
data class MediaFile(val handle: Int, val size: Long, val mime: String)

/** Reads a file that is still arriving. The place being read says what to fetch first. */
interface RangeReader : AutoCloseable {
    val size: Long

    /** Waits for bytes at [position] and returns how many were put in [into], or -1 at the end. */
    suspend fun read(position: Long, into: ByteArray): Int
}
