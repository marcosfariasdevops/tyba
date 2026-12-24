package io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.AuthenticationCodeInfo
import dev.g000sha256.tdl.dto.AuthenticationCodeType
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeCall
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeSms
import dev.g000sha256.tdl.dto.AuthenticationCodeTypeTelegramMessage
import dev.g000sha256.tdl.dto.AuthorizationState
import dev.g000sha256.tdl.dto.AuthorizationStateClosed
import dev.g000sha256.tdl.dto.AuthorizationStateClosing
import dev.g000sha256.tdl.dto.AuthorizationStateLoggingOut
import dev.g000sha256.tdl.dto.AuthorizationStateReady
import dev.g000sha256.tdl.dto.AuthorizationStateWaitCode
import dev.g000sha256.tdl.dto.AuthorizationStateWaitOtherDeviceConfirmation
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPassword
import dev.g000sha256.tdl.dto.AuthorizationStateWaitPhoneNumber
import dev.g000sha256.tdl.dto.AuthorizationStateWaitTdlibParameters
import dev.g000sha256.tdl.dto.Chat
import dev.g000sha256.tdl.dto.ChatList
import dev.g000sha256.tdl.dto.ChatListArchive
import dev.g000sha256.tdl.dto.ChatListMain
import dev.g000sha256.tdl.dto.ChatTypeSupergroup
import dev.g000sha256.tdl.dto.ConnectionStateConnecting
import dev.g000sha256.tdl.dto.File
import dev.g000sha256.tdl.dto.NetworkTypeNone
import dev.g000sha256.tdl.dto.NetworkTypeOther
import dev.g000sha256.tdl.dto.OptionValueBoolean
import dev.g000sha256.tdl.dto.Proxy
import dev.g000sha256.tdl.dto.ProxyTypeSocks5
import dev.g000sha256.tdl.dto.ResendCodeReasonUserRequest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString
import okio.Path.Companion.toPath
import kotlin.time.Duration.Companion.seconds

private val STOP_WAIT = 5.seconds

// why: TDLib looks for Telegram's addresses at Google and others by itself, past the proxy, once it has been connecting for 5 seconds (measured with tdl-coroutines 20.0.0)
private val PROXY_PATIENCE = 4.seconds
private val OFFLINE_WAIT = 5.seconds
private const val UNAUTHORIZED = 401
private const val NOT_FOUND = 404
private const val FLOOD = 429
private const val CHATS_AT_ONCE = 100
private val ERROR_NAME = Regex("[A-Z][A-Z0-9_]*")
private val WAIT_SECONDS = Regex("""(?:retry after |FLOOD_WAIT_)(\d+)""")

/** [TelegramClient] on TDLib, through tdl-coroutines: the only file that knows either (ADR 0029). */
public class TdlTelegramClient private constructor(
    private val client: TdlClient,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : TelegramClient {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    override val step: MutableStateFlow<TelegramStep> = MutableStateFlow(TelegramStep.Starting)
    private var opened = false

    /** True once TDLib gives the session up, asked to or because Telegram ended it; it closes the same way when it only stops. */
    private var ending = false
    private val routing = Mutex()
    private var behindProxy = false

    /** Whether TDLib has reached the proxy, or the network when there is none, and waits for Telegram behind it. */
    private val connecting = MutableStateFlow(false)

    override suspend fun start(setup: TelegramSetup, route: TelegramRoute) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            client.authorizationStateUpdates.collect { step.value = stepOf(it.authorizationState) }
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            client.connectionStateUpdates.collect { connecting.value = it.state is ConnectionStateConnecting }
        }
        // why: the first request of a process starts the library's receiver, and those sent meanwhile may go in any order. This one is answered at once
        client.getAuthorizationState().orThrow()
        // why: TDLib takes a proxy only once it has its parameters, and connects as soon as it has them. It holds this request until then and
        // answers it first, so it goes before them and is not waited for: waiting never ends
        val offline = scope.async(start = CoroutineStart.UNDISPATCHED) { client.setNetworkType(NetworkTypeNone()) }
        opened = true
        client.setTdlibParameters(
            useTestDc = false,
            databaseDirectory = (setup.folder / "database").toString(),
            filesDirectory = (setup.folder / "files").toString(),
            databaseEncryptionKey = setup.storageKey,
            useFileDatabase = true,
            // why: it would keep every chat of the account on this device, and only the picked channels may stay (ADR 0029)
            useChatInfoDatabase = false,
            useMessageDatabase = false,
            useSecretChats = false,
            apiId = setup.key.id,
            apiHash = setup.key.hash,
            systemLanguageCode = "en",
            deviceModel = setup.device.model,
            systemVersion = setup.device.system,
            applicationVersion = setup.device.appVersion,
        ).let { if (it is TdlResult.Failure && it.code == UNAUTHORIZED) throw TelegramException(TelegramRefusal.Storage, it.code) else it.orThrow() }
        offline.await().orThrow()
        // why: reading a channel here must not show the person as online
        client.setOption("online", OptionValueBoolean(false)).orThrow()
        changeRoute(route)
        scope.launch { stayBehindTheProxy() }
    }

    override suspend fun changeRoute(route: TelegramRoute): Unit = routing.withLock {
        goOffline()
        behindProxy = route is TelegramRoute.Socks
        // why: TDLib keeps every proxy it was given in its files, and the login of a loopback server is new each time
        client.disableProxy().orThrow()
        client.getProxies().orThrow().proxies.forEach { client.removeProxy(it.id).orThrow() }
        when (route) {
            TelegramRoute.Blocked -> return@withLock
            TelegramRoute.Direct -> Unit
            is TelegramRoute.Socks -> client.addProxy(Proxy(route.host, route.port, ProxyTypeSocks5(route.user, route.password)), enable = true, comment = "").orThrow()
        }
        client.setNetworkType(NetworkTypeOther()).orThrow()
    }

    private suspend fun goOffline() {
        client.setNetworkType(NetworkTypeNone()).orThrow()
        // why: offline and online again in one breath is no change to TDLib, which then goes on counting the time it has been connecting
        withTimeoutOrNull(OFFLINE_WAIT) { connecting.first { !it } } ?: throw TelegramException(TelegramRefusal.Other)
    }

    /** Starts the connection over each time Telegram does not answer behind the proxy, before TDLib looks for another way (ADR 0009). */
    private suspend fun stayBehindTheProxy() {
        try {
            while (true) {
                connecting.first { it }
                if (withTimeoutOrNull(PROXY_PATIENCE) { connecting.first { !it } } == null) startOver()
            }
        } catch (_: TelegramException) {
            // why: a client that cannot be taken offline must not go on. The account stays connected, and the next use starts another
            client.close()
        }
    }

    private suspend fun startOver() = routing.withLock {
        if (!behindProxy || !connecting.value) return@withLock
        goOffline()
        client.setNetworkType(NetworkTypeOther()).orThrow()
    }

    override suspend fun askQrCode() {
        client.requestQrCodeAuthentication(LongArray(0)).orThrow()
    }

    override suspend fun sendPhoneNumber(number: String) {
        client.setAuthenticationPhoneNumber(number).orThrow()
    }

    override suspend fun sendCodeAgain() {
        client.resendAuthenticationCode(ResendCodeReasonUserRequest()).orThrow()
    }

    override suspend fun checkCode(code: String) {
        client.checkAuthenticationCode(code).orThrow()
    }

    override suspend fun checkPassword(password: String) {
        client.checkAuthenticationPassword(password).orThrow()
    }

    override suspend fun account(): TelegramAccount = client.getMe().orThrow().let { TelegramAccount(it.id, "${it.firstName} ${it.lastName}".trim()) }

    override suspend fun channels(): List<TelegramChannel> = listOf(ChatListMain(), ChatListArchive()).flatMap { chatsOf(it) }.distinct()
        .mapNotNull { id -> client.getChat(id).orThrow().takeIf { it.channelId != null }?.let { TelegramChannel(it.id, it.title) } }

    private suspend fun chatsOf(list: ChatList): List<Long> {
        // why: TDLib hands out only the chats it has loaded, and answers 404 once there are no more
        var more = true
        while (more) {
            val loaded = client.loadChats(list, CHATS_AT_ONCE)
            if (loaded is TdlResult.Failure && loaded.code == NOT_FOUND) more = false else loaded.orThrow()
        }
        return client.getChats(list, Int.MAX_VALUE).orThrow().chatIds.toList()
    }

    private suspend fun chat(id: Long): Chat {
        val known = client.getChat(id)
        if (known is TdlResult.Success) return known.result
        // why: TDLib knows no chat in a new run until its lists are loaded, since none stays on the device
        channels()
        return client.getChat(id).orThrow()
    }

    private val Chat.channelId: Long? get() = (type as? ChatTypeSupergroup)?.takeIf { it.isChannel }?.supergroupId

    override suspend fun channelDetails(id: Long): TelegramChannelDetails {
        val chat = chat(id)
        val channel = chat.channelId ?: throw TelegramException(TelegramRefusal.Other)
        // why: the count of the short form is 0 for a channel not opened in this run
        val subscribers = client.getSupergroupFullInfo(channel).orThrow().memberCount.takeIf { it > 0 }
        return TelegramChannelDetails(subscribers, chat.photo?.small?.let { picture(it) })
    }

    /** The bytes of [file], which TDLib only downloads to its folder: it goes again at once, also when the row that asked is gone. */
    private suspend fun picture(file: File): ByteString? = try {
        val here = client.downloadFile(file.id, priority = 1, offset = 0, limit = 0, synchronous = true).orThrow().local
        if (here.isDownloadingCompleted) withContext(ioDispatcher) { systemFileSystem().read(here.path.toPath()) { readByteString() } } else null
    } finally {
        withContext(NonCancellable) {
            // why: a library that closes meanwhile may never answer, and its files go with a sign-out
            withTimeoutOrNull(STOP_WAIT) {
                client.cancelDownloadFile(file.id, onlyIfPending = false)
                client.deleteFile(file.id)
            }
        }
    }

    override suspend fun signOut() {
        client.logOut().orThrow()
        step.first { it == TelegramStep.Over }
    }

    override suspend fun stop() {
        // why: TDLib answers a close with its last state, and only then are its files free. Before its parameters it has none open
        if (opened && !step.value.isLast) {
            client.close()
            withTimeoutOrNull(STOP_WAIT) { step.first { it.isLast } }
        }
        if (!step.value.isLast) step.value = TelegramStep.Stopped
        scope.cancel()
    }

    private fun stepOf(state: AuthorizationState): TelegramStep = when (state) {
        is AuthorizationStateWaitTdlibParameters -> TelegramStep.Starting

        is AuthorizationStateWaitPhoneNumber -> TelegramStep.PhoneOrQrCode

        is AuthorizationStateWaitOtherDeviceConfirmation -> TelegramStep.QrCode(state.link)

        is AuthorizationStateWaitCode -> codeStep(state.codeInfo)

        is AuthorizationStateWaitPassword -> TelegramStep.Password(state.passwordHint)

        is AuthorizationStateReady -> TelegramStep.SignedIn

        // why: the files are still in use until the closed state
        is AuthorizationStateLoggingOut -> step.value.also { ending = true }

        is AuthorizationStateClosing -> step.value

        is AuthorizationStateClosed -> if (ending) TelegramStep.Over else TelegramStep.Stopped

        else -> TelegramStep.Unsupported
    }

    private fun codeStep(info: AuthenticationCodeInfo): TelegramStep = TelegramStep.Code(way(info.type), digits(info.type), info.nextType?.let(::way))

    private fun way(type: AuthenticationCodeType): TelegramCodeWay = when (type) {
        is AuthenticationCodeTypeTelegramMessage -> TelegramCodeWay.TELEGRAM_APP
        is AuthenticationCodeTypeSms -> TelegramCodeWay.SMS
        is AuthenticationCodeTypeCall -> TelegramCodeWay.CALL
        else -> TelegramCodeWay.OTHER
    }

    private fun digits(type: AuthenticationCodeType): Int = when (type) {
        is AuthenticationCodeTypeTelegramMessage -> type.length
        is AuthenticationCodeTypeSms -> type.length
        is AuthenticationCodeTypeCall -> type.length
        else -> 0
    }

    public companion object Factory : TelegramClient.Factory {
        override fun create(): TelegramClient = try {
            TdlTelegramClient(TdlClient.create())
        } catch (e: LinkageError) {
            // why: a Linux without OpenSSL 3 or with an older glibc, or a system the library has no build for, must not take the app down
            throw TelegramException(TelegramRefusal.NoLibrary, name = e::class.simpleName.orEmpty())
        } catch (_: IllegalStateException) {
            throw TelegramException(TelegramRefusal.NoLibrary)
        }
    }
}

private fun <T> TdlResult<T>.orThrow(): T = when (this) {
    is TdlResult.Success -> result
    is TdlResult.Failure -> throw telegramRefusal(code, message)
}

/** TDLib's [code] and [text] in the app's words. Only an error's name goes on: a sentence of TDLib could quote what was sent. */
internal fun telegramRefusal(code: Int, text: String): TelegramException {
    val name = ERROR_NAME.matchEntire(text)?.value.orEmpty()
    val wait = WAIT_SECONDS.find(text)?.groupValues?.get(1)?.toLongOrNull()?.seconds
    val refusal = when {
        wait != null || code == FLOOD || name == "PHONE_NUMBER_FLOOD" || name == "PHONE_PASSWORD_FLOOD" -> TelegramRefusal.TooMany(wait)
        name.startsWith("API_ID_") -> TelegramRefusal.Key
        name.startsWith("PHONE_NUMBER_") -> TelegramRefusal.PhoneNumber
        name == "PHONE_CODE_EXPIRED" -> TelegramRefusal.CodeExpired
        name.startsWith("PHONE_CODE_") -> TelegramRefusal.Code
        name == "PASSWORD_HASH_INVALID" -> TelegramRefusal.Password
        else -> TelegramRefusal.Other
    }
    return TelegramException(refusal, code, name)
}
