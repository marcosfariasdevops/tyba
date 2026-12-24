package tdl

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthorizationStateClosed
import dev.g000sha256.tdl.dto.AuthorizationStateClosing
import dev.g000sha256.tdl.dto.AuthorizationStateLoggingOut
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitOtherDeviceConfirmation
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.ConnectionStateConnecting
import dev.g000sha256.tdl.dto.ConnectionStateConnectingToProxy
import dev.g000sha256.tdl.dto.ConnectionStateReady
import dev.g000sha256.tdl.dto.ConnectionStateUpdating
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.NetworkTypeNone
import dev.g000sha256.tdl.dto.NetworkTypeOther
import dev.g000sha256.tdl.dto.Proxy
import dev.g000sha256.tdl.dto.ProxyTypeSocks5
import dev.g000sha256.tdl.dto.SearchMessagesFilterVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import layer.ApiKey
import layer.Channel
import layer.Link
import layer.MediaFile
import layer.Page
import layer.RangeReader
import layer.Route
import layer.SignIn
import layer.Storage
import layer.Telegram
import layer.TelegramException
import layer.VideoItem

/** The only file that knows TDLib, through tdl-coroutines. [guarded] off shows what a start without the offline step sends. */
class TdlTelegram(private val guarded: Boolean = true) : Telegram {
    private val client = TdlClient.create()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    override val signIn = MutableStateFlow<SignIn>(SignIn.Starting)
    override val link = MutableStateFlow(Link.OFFLINE)
    private val fileChanges = MutableStateFlow(0L)

    override suspend fun start(key: ApiKey, storage: Storage, route: Route) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            client.authorizationStateUpdates.collect { update ->
                signIn.value = when (val state = update.authorizationState) {
                    is AuthorizationStateWaitTdlibParameters -> SignIn.Starting
                    is AuthorizationStateWaitPhoneNumber -> SignIn.NeedsPhoneOrQr
                    is AuthorizationStateWaitOtherDeviceConfirmation -> SignIn.ShowsQr(state.link)
                    is AuthorizationStateWaitCode -> SignIn.NeedsCode
                    is AuthorizationStateWaitPassword -> SignIn.NeedsPassword(state.passwordHint)
                    is AuthorizationStateReady -> SignIn.Done
                    is AuthorizationStateLoggingOut, is AuthorizationStateClosing, is AuthorizationStateClosed -> SignIn.SignedOut
                    else -> SignIn.Unsupported(state::class.simpleName.orEmpty())
                }
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            client.connectionStateUpdates.collect { update ->
                link.value = when (update.state) {
                    is ConnectionStateConnecting -> Link.CONNECTING
                    is ConnectionStateConnectingToProxy -> Link.CONNECTING_TO_PROXY
                    is ConnectionStateUpdating -> Link.UPDATING
                    is ConnectionStateReady -> Link.READY
                    else -> Link.OFFLINE
                }
            }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { client.fileUpdates.collect { fileChanges.value++ } }

        // why: TDLib takes a proxy only after its parameters, and connects as soon as it has them. It holds this request until then
        // and answers it first, so it must be sent before them and not waited for
        val offline = if (guarded) scope.async(start = CoroutineStart.UNDISPATCHED) { client.setNetworkType(NetworkTypeNone()).ok() } else null
        client.setTdlibParameters(
            useTestDc = false,
            databaseDirectory = storage.folder.resolve("database").toString(),
            filesDirectory = storage.folder.resolve("files").toString(),
            databaseEncryptionKey = storage.encryptionKey,
            useFileDatabase = true,
            useChatInfoDatabase = true,
            useMessageDatabase = false,
            useSecretChats = false,
            apiId = key.id,
            apiHash = key.hash,
            systemLanguageCode = "en",
            deviceModel = "Tyba spike",
            systemVersion = System.getProperty("os.name"),
            applicationVersion = "0",
        ).ok()
        offline?.await()
        changeRoute(route)
    }

    override suspend fun changeRoute(route: Route) {
        if (guarded) client.setNetworkType(NetworkTypeNone()).ok()
        when (route) {
            Route.Blocked -> return
            Route.Direct -> client.disableProxy().ok()
            is Route.Socks -> client.addProxy(Proxy(route.host, route.port, ProxyTypeSocks5(route.user, route.password)), enable = true, comment = "").ok()
        }
        client.setNetworkType(NetworkTypeOther()).ok()
    }

    override suspend fun askQrCode() {
        client.requestQrCodeAuthentication(LongArray(0)).ok()
    }

    override suspend fun sendPhoneNumber(number: String) {
        client.setAuthenticationPhoneNumber(number).ok()
    }

    override suspend fun sendCode(code: String) {
        client.checkAuthenticationCode(code).ok()
    }

    override suspend fun sendPassword(password: String) {
        client.checkAuthenticationPassword(password).ok()
    }

    override suspend fun channels(): List<Channel> {
        while (client.loadChats(limit = 100) is TdlResult.Success) Unit
        return client.getChats(limit = 1000).ok().chatIds.map { client.getChat(it).ok() }
            .filter { (it.type as? ChatTypeSupergroup)?.isChannel == true }
            .map { Channel(it.id, it.title, it.hasProtectedContent) }
    }

    override suspend fun videos(channel: Channel, after: Long?): Page {
        val found = client.searchChatMessages(
            chatId = channel.id,
            query = "",
            fromMessageId = after ?: 0,
            offset = 0,
            limit = 50,
            filter = SearchMessagesFilterVideo(),
        ).ok()
        return Page(found.messages.mapNotNull(::video), found.nextFromMessageId.takeIf { it != 0L })
    }

    private fun video(message: Message): VideoItem? {
        val content = message.content as? MessageVideo ?: return null
        val video = content.video
        val title = content.caption.text.lineSequence().first().ifBlank { video.fileName }.ifBlank { "Video ${message.id}" }
        return VideoItem(message.chatId, message.id, title, video.duration, MediaFile(video.video.id, video.video.size, video.mimeType))
    }

    override suspend fun open(file: MediaFile): RangeReader = Reader(file)

    private inner class Reader(private val file: MediaFile) : RangeReader {
        override val size get() = file.size
        private var asked = -1L

        override suspend fun read(position: Long, into: ByteArray): Int {
            if (position >= size) return -1
            while (true) {
                val seen = fileChanges.value
                val ready = client.getFileDownloadedPrefixSize(file.handle, position).ok().size
                if (ready > 0) {
                    val part = client.readFilePart(file.handle, position, minOf(ready, into.size.toLong())).ok().data
                    if (part.isNotEmpty()) {
                        part.copyInto(into)
                        return part.size
                    }
                }
                // why: a new offset replaces the one TDLib is fetching, so it is asked again only when the reading outran or left it
                val state = client.getFile(file.handle).ok().local
                val covered = state.isDownloadingActive && position in state.downloadOffset..state.downloadOffset + state.downloadedPrefixSize
                if (!covered || asked < 0) {
                    client.downloadFile(file.handle, priority = 32, offset = position, limit = 0, synchronous = false).ok()
                    asked = position
                }
                withTimeoutOrNull(500) { fileChanges.first { it != seen } }
            }
        }

        // why: a player opens the next range before it closes the last one, so closing must not cancel a download another reader needs
        override fun close() = Unit
    }

    override suspend fun signOut() {
        client.logOut().ok()
        client.authorizationStateUpdates.first { it.authorizationState is AuthorizationStateClosed }
        scope.cancel()
    }

    override suspend fun stop() {
        client.close().ok()
        withTimeoutOrNull(5000) { signIn.first { it == SignIn.SignedOut } }
        scope.cancel()
    }

    private fun <T> TdlResult<T>.ok(): T = when (this) {
        is TdlResult.Success -> result
        is TdlResult.Failure -> throw TelegramException(code, message)
    }
}
