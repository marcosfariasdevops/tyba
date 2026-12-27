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
import dev.g000sha256.tdl.dto.FileTypeAudio
import dev.g000sha256.tdl.dto.FileTypeDocument
import dev.g000sha256.tdl.dto.FileTypeNone
import dev.g000sha256.tdl.dto.FileTypePhoto
import dev.g000sha256.tdl.dto.FileTypeProfilePhoto
import dev.g000sha256.tdl.dto.FileTypeThumbnail
import dev.g000sha256.tdl.dto.FileTypeVideo
import dev.g000sha256.tdl.dto.Message
import dev.g000sha256.tdl.dto.MessageAnimation
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageContent
import dev.g000sha256.tdl.dto.MessageDocument
import dev.g000sha256.tdl.dto.MessagePhoto
import dev.g000sha256.tdl.dto.MessageSourceChatHistory
import dev.g000sha256.tdl.dto.MessageText
import dev.g000sha256.tdl.dto.MessageVideo
import dev.g000sha256.tdl.dto.NetworkTypeNone
import dev.g000sha256.tdl.dto.NetworkTypeOther
import dev.g000sha256.tdl.dto.OptionValueBoolean
import dev.g000sha256.tdl.dto.OptionValueInteger
import dev.g000sha256.tdl.dto.Proxy
import dev.g000sha256.tdl.dto.ProxyTypeSocks5
import dev.g000sha256.tdl.dto.ReportSponsoredResult
import dev.g000sha256.tdl.dto.ReportSponsoredResultAdsHidden
import dev.g000sha256.tdl.dto.ReportSponsoredResultOk
import dev.g000sha256.tdl.dto.ReportSponsoredResultOptionRequired
import dev.g000sha256.tdl.dto.ReportSponsoredResultPremiumRequired
import dev.g000sha256.tdl.dto.ResendCodeReasonUserRequest
import dev.g000sha256.tdl.dto.SearchMessagesFilter
import dev.g000sha256.tdl.dto.SearchMessagesFilterAudio
import dev.g000sha256.tdl.dto.SearchMessagesFilterDocument
import dev.g000sha256.tdl.dto.SearchMessagesFilterPhoto
import dev.g000sha256.tdl.dto.SearchMessagesFilterVideo
import dev.g000sha256.tdl.dto.SponsoredMessage
import dev.g000sha256.tdl.dto.Thumbnail
import dev.g000sha256.tdl.dto.ThumbnailFormatJpeg
import dev.g000sha256.tdl.dto.ThumbnailFormatPng
import dev.g000sha256.tdl.dto.ThumbnailFormatWebp
import dev.g000sha256.tdl.dto.VideoMessageAdvertisement
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.Ad
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdReport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.AdReportOption
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.VideoAdBreaks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.ByteString
import okio.ByteString.Companion.toByteString
import okio.Path
import okio.Path.Companion.toPath
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

private val STOP_WAIT = 5.seconds
private val AD_PICTURE_WAIT = 10.seconds

// why: TDLib looks for Telegram's addresses at Google and others by itself, past the proxy, once it has been connecting for 5 seconds (measured with tdl-coroutines 20.0.0)
private val PROXY_PATIENCE = 4.seconds
private val OFFLINE_WAIT = 5.seconds
private const val UNAUTHORIZED = 401
private const val NOT_FOUND = 404
private const val FLOOD = 429
private const val CACHE_BYTES = 1024L * 1024 * 1024

// why: the option counts in kilobytes where the request counts in bytes (TDLib, FileGcParameters.cpp)
private const val BYTES_IN_OPTION = 1024L
private val CACHE_AGE = 7.days
private val LISTS = listOf(ChatListMain(), ChatListArchive())
private const val CHATS_AT_ONCE = 100
private const val MESSAGES_AT_ONCE = 100

// why: Telegram's limit, and an album's messages follow each other
private const val ALBUM_REACH = 9L

// why: a tile of a grid is about as wide on a phone, and the next size is several times the bytes
private const val TILE_PIXELS = 240

// why: TDLib keeps the number a message has at Telegram above 20 bits of its own
private const val SERVER_ID_SHIFT = 20

// why: TDLib counts the parts of a file that its own cleanup deleted until it is told to forget them (TDLib, FileManager.cpp)
private const val PARTS_GONE = "Failed to read the file"
private const val H264 = "h264"

// why: TDLib's highest, so what plays comes before the pictures of a list
private const val PLAYING = 32
private val NO_CHANNEL = setOf("Chat not found", "Can't access the chat")
private val ERROR_NAME = Regex("[A-Z][A-Z0-9_]*")
private val WAIT_SECONDS = Regex("""(?:retry after |FLOOD_WAIT_)(\d+)""")

/** [TelegramClient] on TDLib, through tdl-coroutines: the only file that knows either (ADR 0029). */
public class TdlTelegramClient private constructor(
    private val client: TdlClient,
    /** How many bytes still fit in a folder. */
    private val room: (Path) -> Long,
    dispatcher: CoroutineDispatcher,
    private val ioDispatcher: CoroutineDispatcher,
) : TelegramClient {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    override val step: MutableStateFlow<TelegramStep> = MutableStateFlow(TelegramStep.Starting)
    private var opened = false

    /** Where TDLib keeps the media. */
    @Volatile private var files = "".toPath()

    /** True once TDLib gives the session up, asked to or because Telegram ended it; it closes the same way when it only stops. */
    private var ending = false
    private val routing = Mutex()
    private val looking = Mutex()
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
        files = setup.folder / "files"
        client.setTdlibParameters(
            useTestDc = false,
            databaseDirectory = (setup.folder / "database").toString(),
            filesDirectory = files.toString(),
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
        // why: TDLib does not encrypt the media it caches, so it may keep only so much of it
        client.setOption("storage_max_files_size", OptionValueInteger(CACHE_BYTES / BYTES_IN_OPTION)).orThrow()
        client.setOption("use_storage_optimizer", OptionValueBoolean(true)).orThrow()
        changeRoute(route)
        scope.launch { stayBehindTheProxy() }
        firstTrim = scope.launch {
            // why: TDLib does this by itself only some minutes into a run and once a day, and most runs here are shorter
            step.first { it == TelegramStep.SignedIn }
            trimCache()
        }
    }

    /** The cut every run starts with. */
    @Volatile private var firstTrim: Job? = null

    override suspend fun trimCache() {
        client.optimizeStorage(
            size = CACHE_BYTES,
            ttl = CACHE_AGE.inWholeSeconds.toInt(),
            count = -1,
            immunityDelay = 0,
            // why: TDLib spares pictures unless they are named, and counts a file that is still in parts as of no type
            fileTypes = arrayOf(FileTypeNone(), FileTypeVideo(), FileTypeAudio(), FileTypeDocument(), FileTypePhoto(), FileTypeThumbnail(), FileTypeProfilePhoto()),
            chatIds = LongArray(0),
            excludeChatIds = LongArray(0),
            returnDeletedFileStatistics = false,
            chatLimit = 0,
        )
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

    override suspend fun channels(): List<TelegramChannel> = LISTS.flatMap { chatsOf(it) }.distinct()
        .mapNotNull { id -> client.getChat(id).orThrow().takeIf { it.channelId != null }?.let { TelegramChannel(it.id, it.title) } }

    private suspend fun chatsOf(list: ChatList): List<Long> {
        // why: TDLib hands out only the chats it has loaded, and answers 404 once there are no more
        do {
            val more = loadsMore(list)
        } while (more)
        return client.getChats(list, Int.MAX_VALUE).orThrow().chatIds.toList()
    }

    private suspend fun loadsMore(list: ChatList): Boolean {
        val loaded = client.loadChats(list, CHATS_AT_ONCE)
        if (loaded is TdlResult.Failure && loaded.code == NOT_FOUND) return false
        loaded.orThrow()
        return true
    }

    private suspend fun chat(id: Long): Chat {
        suspend fun known() = (client.getChat(id) as? TdlResult.Success)?.result
        // why: TDLib knows no chat in a new run until its lists are loaded, since none stays on the device, and it opens none by its id alone.
        // The requests of one page wait for the first one's load instead of each making its own
        return known()
            ?: looking.withLock { findWhileLoading(LISTS.map { list -> suspend { loadsMore(list) } }, ::known) }
            ?: throw TelegramException(TelegramRefusal.Channel)
    }

    private val Chat.channelId: Long? get() = (type as? ChatTypeSupergroup)?.takeIf { it.isChannel }?.supergroupId

    override suspend fun channelDetails(id: Long, picture: Boolean): TelegramChannelDetails {
        val chat = chat(id)
        val channel = chat.channelId ?: throw TelegramException(TelegramRefusal.Other)
        // why: the count of the short form is 0 for a channel not opened in this run
        val full = client.getSupergroupFullInfo(channel).orThrow()
        val handle = client.getSupergroup(channel).orThrow().usernames?.activeUsernames?.firstOrNull()
        return TelegramChannelDetails(full.memberCount.takeIf { it > 0 }, chat.photo?.small?.takeIf { picture }?.let { pictureOnce(it) }, full.description, handle)
    }

    override suspend fun media(channel: Long, kind: TelegramMediaKind, query: String, before: Long?, limit: Int): List<TelegramMedia> {
        val sensitive = isSensitive(chat(channel))
        return newestMedia(before?.let { it shl SERVER_ID_SHIFT } ?: 0, before, limit) { from ->
            val page = client.searchChatMessages(channel, query = query, fromMessageId = from, offset = 0, limit = MESSAGES_AT_ONCE, filter = kind.filter).orThrow()
            TelegramSearchPage(page.messages.mapNotNull { mediaOf(it, sensitive) }, page.nextFromMessageId)
        }
    }

    override suspend fun mediaAfter(channel: Long, kind: TelegramMediaKind, after: Long, limit: Int): List<TelegramMedia> {
        val sensitive = isSensitive(chat(channel))
        return oldestMedia(after, limit) { from ->
            // why: a negative offset goes that many matches up from the message, and TDLib wants the limit above it
            client.searchChatMessages(channel, query = "", fromMessageId = maxOf(from, 1) shl SERVER_ID_SHIFT, offset = 1 - MESSAGES_AT_ONCE, limit = MESSAGES_AT_ONCE, filter = kind.filter).orThrow()
                .messages.mapNotNull { mediaOf(it, sensitive) }
        }
    }

    private val TelegramMediaKind.filter: SearchMessagesFilter get() = when (this) {
        TelegramMediaKind.VIDEO -> SearchMessagesFilterVideo()
        TelegramMediaKind.AUDIO -> SearchMessagesFilterAudio()
        TelegramMediaKind.DOCUMENT -> SearchMessagesFilterDocument()
        TelegramMediaKind.PICTURE -> SearchMessagesFilterPhoto()
    }

    override suspend fun album(channel: Long, message: Long): List<TelegramMedia> {
        val sensitive = isSensitive(chat(channel))
        val album = message(channel, message)?.let { mediaOf(it, sensitive) } ?: return emptyList()
        if (album.album == null) return listOf(album)
        val around = (maxOf(message - ALBUM_REACH, 1)..message + ALBUM_REACH).map { it shl SERVER_ID_SHIFT }.toLongArray()
        // why: TDLib leaves a gap for each message that is gone, which the binding does not say
        val there: Array<out Message?> = client.getMessages(channel, around).orThrow().messages
        return there.mapNotNull { m -> m?.let { mediaOf(it, sensitive) } }.filter { it.album == album.album }.sortedBy { it.message }
    }

    private suspend fun isSensitive(chat: Chat): Boolean {
        val channel = chat.channelId ?: throw TelegramException(TelegramRefusal.Channel)
        return client.getSupergroup(channel).orThrow().restrictionInfo?.hasSensitiveContent == true
    }

    override suspend fun media(channel: Long, message: Long): TelegramMedia? {
        val sensitive = isSensitive(chat(channel))
        return message(channel, message)?.let { mediaOf(it, sensitive) }
    }

    private suspend fun message(channel: Long, message: Long): Message? {
        val answer = client.getMessage(channel, message shl SERVER_ID_SHIFT)
        return if (answer is TdlResult.Failure && answer.code == NOT_FOUND) null else answer.orThrow()
    }

    private fun mediaOf(message: Message, sensitive: Boolean): TelegramMedia? {
        val base = TelegramMedia(
            message.chatId,
            message.id shr SERVER_ID_SHIFT,
            TelegramMediaKind.DOCUMENT,
            publishedAtMillis = message.date * 1000L,
            sensitive = sensitive || message.restrictionInfo?.hasSensitiveContent == true,
            hasPicture = pictureFile(message.content) != null,
            files = filesOf(message.content).map { it.first },
            canBeSaved = message.canBeSaved,
            album = message.mediaAlbumId.takeIf { it != 0L },
        )
        return when (val content = message.content) {
            is MessageVideo -> content.video.run { base.copy(kind = TelegramMediaKind.VIDEO, caption = content.caption.text, fileName = fileName, mimeType = mimeType, durationSeconds = duration) }
            is MessageAudio -> content.audio.run { base.copy(kind = TelegramMediaKind.AUDIO, caption = content.caption.text, fileName = fileName, mimeType = mimeType, title = title, performer = performer, durationSeconds = duration) }
            is MessagePhoto -> base.copy(kind = TelegramMediaKind.PICTURE, caption = content.caption.text)
            is MessageDocument -> content.document.run { base.copy(caption = content.caption.text, fileName = fileName, mimeType = mimeType) }
            else -> null
        }
    }

    /** The files [content] can be played from, each with TDLib's: as it was sent, then one for each other height. */
    private fun filesOf(content: MessageContent): List<Pair<TelegramMediaFile, File>> = when (content) {
        is MessageVideo -> {
            val sent = content.video.run { TelegramMediaFile(TELEGRAM_SENT_FILE, video.size, minOf(width, height).takeIf { it > 0 }, mimeType) to video }
            // why: the same height comes in several codecs, and every device decodes H.264
            val others = content.alternativeVideos.sortedBy { it.codec != H264 }.map { TelegramMediaFile(it.id, it.video.size, minOf(it.width, it.height), "video/mp4") to it.video }
            (listOf(sent) + others).distinctBy { it.first.height }
        }

        is MessageAudio -> listOf(content.audio.run { TelegramMediaFile(TELEGRAM_SENT_FILE, audio.size, mimeType = mimeType) to audio })

        is MessageDocument -> listOf(content.document.run { TelegramMediaFile(TELEGRAM_SENT_FILE, document.size, mimeType = mimeType) to document })

        else -> emptyList()
    }.filter { it.first.size > 0 }

    override suspend fun file(channel: Long, message: Long, file: Long): TelegramFile? {
        // why: it could take a part of this file from an earlier watch while it is read
        if (step.value == TelegramStep.SignedIn) firstTrim?.join()
        chat(channel)
        return message(channel, message)?.let { filesOf(it.content) }?.firstOrNull { it.first.id == file }?.let { TdlFile(it.second) }
    }

    private inner class TdlFile(private val found: File) : TelegramFile {
        override val size: Long get() = found.size
        override val arrived: Flow<Long> = client.fileUpdates.map { it.file }.filter { it.id == found.id }.map { it.local.downloadedSize }.onStart { emit(found.local.downloadedSize) }

        override suspend fun ready(position: Long): Long = client.getFileDownloadedPrefixSize(found.id, position).orThrow().size

        override suspend fun read(position: Long, count: Int): ByteArray = client.readFilePart(found.id, position, count.toLong()).let {
            if (it is TdlResult.Failure && it.message == PARTS_GONE) forget(found)
            it.orThrow().data
        }

        override suspend fun fetch(range: LongRange) {
            val count = range.last - range.first + 1
            val answer = client.downloadFile(found.id, priority = PLAYING, offset = range.first, limit = count, synchronous = true)
            if (answer is TdlResult.Failure) throw downloadRefusal(answer.code, answer.message, withContext(ioDispatcher) { room(files) }, count)
        }

        override suspend fun stop() {
            client.cancelDownloadFile(found.id, onlyIfPending = false)
        }

        override suspend fun delete() {
            client.deleteFile(found.id).orThrow()
        }
    }

    private fun pictureFile(content: MessageContent, whole: Boolean = false): File? = when (content) {
        is MessagePhoto -> pictureOf(content, whole)
        is MessageVideo -> content.video.thumbnail?.shown
        is MessageAnimation -> content.animation.thumbnail?.shown
        is MessageAudio -> content.audio.albumCoverThumbnail?.shown
        is MessageDocument -> content.document.thumbnail?.shown
        else -> null
    }

    private fun pictureOf(content: MessagePhoto, whole: Boolean): File? {
        val sizes = content.photo.sizes.sortedBy { it.width * it.height }
        val size = if (whole) sizes.lastOrNull() else sizes.firstOrNull { minOf(it.width, it.height) >= TILE_PIXELS } ?: sizes.lastOrNull()
        return size?.photo
    }

    private val Thumbnail.shown: File? get() = takeIf { it.format is ThumbnailFormatJpeg || it.format is ThumbnailFormatPng || it.format is ThumbnailFormatWebp }?.file

    override suspend fun picture(channel: Long, message: Long?, whole: Boolean): ByteString? {
        val chat = chat(channel)
        val file = if (message == null) chat.photo?.small else message(channel, message)?.let { pictureFile(it.content, whole) }
        return file?.let { bytes(it) }
    }

    private suspend fun bytes(file: File): ByteString? {
        val here = client.downloadFile(file.id, priority = 1, offset = 0, limit = 0, synchronous = true).orThrow().local
        return if (here.isDownloadingCompleted) withContext(ioDispatcher) { systemFileSystem().read(here.path.toPath()) { readByteString() } } else null
    }

    /** The bytes of [file], which TDLib only downloads to its folder: it goes again at once, also when the row that asked is gone. */
    private suspend fun pictureOnce(file: File): ByteString? = try {
        bytes(file)
    } finally {
        withContext(NonCancellable) {
            // why: a library that closes meanwhile may never answer, and its files go with a sign-out
            withTimeoutOrNull(STOP_WAIT) {
                forget(file)
            }
        }
    }

    private suspend fun forget(file: File) {
        client.cancelDownloadFile(file.id, onlyIfPending = false)
        client.deleteFile(file.id)
    }

    // why: Telegram's list has more only for an app that shows several among the messages, which is not asked of any
    override suspend fun ad(channel: Long): Ad? {
        chat(channel)
        val message = client.getChatSponsoredMessages(channel).orThrow().messages.firstOrNull() ?: return null
        val picture = pictureFile(message.content, whole = true)?.let {
            try {
                withTimeoutOrNull(AD_PICTURE_WAIT) { bytes(it) }
            } catch (_: TelegramException) {
                // why: the words of an ad count without its picture
                null
            }
        }
        return TdlAd(channel, message, picture)
    }

    private inner class TdlAd(private val channel: Long, private val message: SponsoredMessage, override val picture: ByteString?) : Ad {
        override val title: String get() = message.title
        override val text: String get() = when (val content = message.content) {
            is MessageText -> content.text.text
            is MessagePhoto -> content.caption.text
            is MessageVideo -> content.caption.text
            is MessageAnimation -> content.caption.text
            else -> ""
        }
        override val button: String get() = message.buttonText
        override val url: String get() = message.sponsor.url
        override val ownPage: Boolean get() = isTelegramPage(url)
        override val recommended: Boolean get() = message.isRecommended
        override val shownBy: String get() = "Telegram"
        override val about: List<String> get() = listOf(message.sponsor.info, message.additionalInfo).filter { it.isNotBlank() }
        override val canBeReported: Boolean get() = message.canBeReported

        override suspend fun seen() {
            // why: TDLib counts a sponsored message as seen only in a chat's own history, and marks no other message as read with it (TDLib, MessagesManager.cpp)
            client.viewMessages(channel, longArrayOf(message.messageId), MessageSourceChatHistory(), forceRead = false).orThrow()
        }

        override suspend fun opened() {
            client.clickChatSponsoredMessage(channel, message.messageId, isMediaClick = false, fromFullscreen = false).orThrow()
        }

        override suspend fun report(option: AdReportOption?): AdReport = reportOf(client.reportChatSponsoredMessage(channel, message.messageId, option?.id?.toByteArray() ?: ByteArray(0)).orThrow())
    }

    override suspend fun videoAds(channel: Long, message: Long): VideoAdBreaks? {
        chat(channel)
        // why: TDLib says of a message only what it has loaded in this run, and a downloaded video plays without that
        val id = message(channel, message)?.id ?: return null
        if (!client.getMessageProperties(channel, id).orThrow().canGetVideoAdvertisements) return null
        val answer = client.getVideoMessageAdvertisements(channel, id).orThrow()
        return answer.advertisements.takeIf { it.isNotEmpty() }?.let { ads ->
            VideoAdBreaks(ads.map { VideoAd(TdlVideoAd(it), it.minDisplayDuration.seconds, it.maxDisplayDuration.seconds) }, answer.startDelay.seconds, answer.betweenDelay.seconds)
        }
    }

    private inner class TdlVideoAd(private val message: VideoMessageAdvertisement) : Ad {
        override val title: String get() = message.title
        override val text: String get() = message.text
        override val button: String get() = ""
        override val url: String get() = message.sponsor.url
        override val ownPage: Boolean get() = isTelegramPage(url)
        override val picture: ByteString? get() = null
        override val recommended: Boolean get() = false
        override val shownBy: String get() = "Telegram"
        override val about: List<String> get() = listOf(message.sponsor.info, message.additionalInfo).filter { it.isNotBlank() }
        override val canBeReported: Boolean get() = message.canBeReported

        override suspend fun seen() {
            client.viewVideoMessageAdvertisement(message.uniqueId).orThrow()
        }

        override suspend fun opened() {
            client.clickVideoMessageAdvertisement(message.uniqueId).orThrow()
        }

        override suspend fun report(option: AdReportOption?): AdReport = reportOf(client.reportVideoMessageAdvertisement(message.uniqueId, option?.id?.toByteArray() ?: ByteArray(0)).orThrow())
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

    /**
     * Makes the clients: [dispatcher] is where they follow what TDLib says and [ioDispatcher] where they touch files.
     * [room] says how many bytes still fit in a folder, which each platform asks in its own way.
     */
    public class Factory(
        private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
        private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
        private val room: (Path) -> Long,
    ) : TelegramClient.Factory {
        override fun create(): TelegramClient = try {
            TdlTelegramClient(TdlClient.create(), room, dispatcher, ioDispatcher)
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

/** Why a download of [needed] bytes failed with [room] bytes left on the device: TDLib says the same whatever the cause. */
internal fun downloadRefusal(code: Int, text: String, room: Long, needed: Long): TelegramException {
    val said = telegramRefusal(code, text)
    return if (said.refusal == TelegramRefusal.Other && room < needed) TelegramException(TelegramRefusal.Full, code) else said
}

/** TDLib's [code] and [text] in the app's words. Only an error's name goes on: a sentence of TDLib could quote what was sent. */
internal fun telegramRefusal(code: Int, text: String): TelegramException {
    val name = ERROR_NAME.matchEntire(text)?.value.orEmpty()
    val wait = WAIT_SECONDS.find(text)?.groupValues?.get(1)?.toLongOrNull()?.seconds
    val refusal = when {
        wait != null || code == FLOOD || name == "PHONE_NUMBER_FLOOD" || name == "PHONE_PASSWORD_FLOOD" -> TelegramRefusal.TooMany(wait)
        name.startsWith("CHANNEL_") || text in NO_CHANNEL -> TelegramRefusal.Channel
        name.startsWith("API_ID_") -> TelegramRefusal.Key
        name.startsWith("PHONE_NUMBER_") -> TelegramRefusal.PhoneNumber
        name == "PHONE_CODE_EXPIRED" -> TelegramRefusal.CodeExpired
        name.startsWith("PHONE_CODE_") -> TelegramRefusal.Code
        name == "PASSWORD_HASH_INVALID" -> TelegramRefusal.Password
        else -> TelegramRefusal.Other
    }
    return TelegramException(refusal, code, name)
}

/** What Telegram says to a report of a sponsored message, in the app's words. */
internal fun reportOf(result: ReportSponsoredResult): AdReport = when (result) {
    is ReportSponsoredResultOptionRequired -> AdReport.Ask(result.title, result.options.map { AdReportOption(it.id.toByteString(), it.text) })
    is ReportSponsoredResultOk -> AdReport.Done
    is ReportSponsoredResultAdsHidden -> AdReport.NoMoreAds
    is ReportSponsoredResultPremiumRequired -> AdReport.NeedsPayment
    else -> AdReport.TooOld
}
