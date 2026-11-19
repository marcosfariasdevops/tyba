package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.core.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.KtorChatConnector
import io.gitlab.marcosfariasdev.tyba.core.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.core.extension.KtorFetcher
import io.gitlab.marcosfariasdev.tyba.core.extension.Pacers
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

public class Library(
    internal val db: TybaDatabase,
    public val http: HttpClient = HttpClient {
        expectSuccess = true
        install(HttpTimeout) { requestTimeoutMillis = 30_000 }
    },
    public val extensionHttp: HttpFetcher = KtorFetcher(),
    public val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    public val clock: () -> Long = { System.currentTimeMillis() },
    public val chatConnector: ChatConnector = KtorChatConnector(),
) {
    public val subscriptions: Subscriptions by lazy { Subscriptions(this) }
    public val branding: BrandingCache by lazy { BrandingCache(this) }
    public val playlistThumbs: PlaylistThumbnailCache by lazy { PlaylistThumbnailCache() }
    internal val categorizing: Mutex = Mutex()
    @Volatile internal var avatarJob: Job? = null
    public val pacers: Pacers = Pacers()
    // why: the platform sets it (Android's ConnectivityManager, the desktop's network portal); unknown counts as unmetered
    public val metered: MutableStateFlow<Boolean> = MutableStateFlow(false)
}
