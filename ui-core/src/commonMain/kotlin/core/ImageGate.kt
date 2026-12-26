package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import coil3.Extras
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import coil3.getExtra
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.NetworkFetcher
import coil3.network.httpHeaders
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionIdOfSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okio.Path
import okio.Path.Companion.toPath

/** Marks an image that is the content itself (a comic page), which the data saver's "don't load images" leaves alone, as it leaves video alone. */
val ContentImage: Extras.Key<Boolean> = Extras.Key(default = false)

/** Coil extra naming the extension that owns an image URL; only that extension's allowlisted WebView session headers are attached. */
val ExtensionImageId: Extras.Key<String?> = Extras.Key(default = null)

/** Session-derived header names the [ExtensionSessionHeaders] interceptor added, so the network client can re-resolve them per hop. */
val ExtensionSessionKeys: Extras.Key<List<String>> = Extras.Key(default = emptyList())

private fun isRemoteImageUrl(url: String): Boolean {
    val trimmed = url.trimStart()
    return trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
}

/** The extension id owning an image for [url] from [source], or null for local/offline URLs and non-extension sources. */
fun imageExtensionId(source: String?, url: String): String? = extensionIdOfSource(source)?.takeIf { isRemoteImageUrl(url) }

/** Tags an image request with the extension that owns [url] from [source]; local/offline and non-extension images stay untagged. */
fun ImageRequest.Builder.extensionSource(source: String?, url: String): ImageRequest.Builder = apply {
    imageExtensionId(source, url)?.let { extras[ExtensionImageId] = it }
}

/** The Coil model for [url] from [source]: an [ImageRequest] carrying [ExtensionImageId] for extension web images, else the plain URL. */
fun sourceImageModel(context: PlatformContext, url: String, source: String?): Any = imageExtensionId(source, url)?.let { id -> ImageRequest.Builder(context).data(url).apply { extras[ExtensionImageId] = id }.build() } ?: url

private const val EXTENSION_CACHE_OWNER = "extensionId"

private fun extensionCacheKey(extensionId: String, key: String): String = "extension:${extensionId.length}:$extensionId:$key"

/** Applies the owning extension's allowlisted WebView session headers to a tagged image request; explicit headers win case-insensitively. */
class ExtensionSessionHeaders(
    private val lookup: suspend (extensionId: String, url: String, existingHeaders: Collection<String>) -> Map<String, String>,
) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val extensionId = request.getExtra(ExtensionImageId) ?: return chain.proceed()
        val url = request.data as? String ?: return chain.proceed()
        if (!isRemoteImageUrl(url)) return chain.proceed()
        val current = request.httpHeaders
        val present = current.asMap().keys
        val added = lookup(extensionId, url, present).filterKeys { name -> present.none { it.equals(name, ignoreCase = true) } }
        val owned = request.newBuilder().apply {
            diskCacheKey(extensionCacheKey(extensionId, request.diskCacheKey ?: url))
            request.memoryCacheKey?.let { memoryCacheKey(extensionCacheKey(extensionId, it)) }
            memoryCacheKeyExtra(EXTENSION_CACHE_OWNER, extensionId)
            if (added.isNotEmpty()) {
                val builder = current.newBuilder()
                added.forEach { (name, value) -> builder.set(name, value) }
                httpHeaders(builder.build())
                extras[ExtensionSessionKeys] = (request.getExtra(ExtensionSessionKeys) + added.keys).distinct()
            }
        }.build()
        return chain.withRequest(owned).proceed()
    }
}

// why: images come from stored URLs all over the app, so the data saver's "don't load images" is enforced in the loader, not at each AsyncImage
private class CacheOnlyWhileBlocked(private val blocked: StateFlow<Boolean>) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult = if (!blocked.value || chain.request.getExtra(ContentImage)) {
        chain.proceed()
    } else {
        chain.withRequest(chain.request.newBuilder().networkCachePolicy(CachePolicy.DISABLED).build()).proceed()
    }
}

/** Refuses an image URL that is not http(s) or a file under [roots]; the result is a [BlockedImageUrl] error, shown as a broken image. */
class OnlyAllowedImages(private val roots: () -> List<Path>) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult = if (imageAllowed(chain.request.data, roots())) {
        chain.proceed()
    } else {
        ErrorResult(null, chain.request, BlockedImageUrl(chain.request.data.toString()))
    }
}

/**
 * Sets the app's image loader, which keeps its disk cache in [cacheDir], decodes on [scope] and fetches through [appNetwork], and the pictures of Telegram channels through [telegram]. Local files load only
 * from the download folders of [downloads] and [cacheDir]; [network] says when the data saver keeps images off the network.
 */
@OptIn(DelicateCoilApi::class, ExperimentalCoilApi::class)
@Composable
fun DataSaverImageLoader(network: NetworkPolicy, cacheDir: Path, scope: CoroutineScope, downloads: DownloadManager, appNetwork: AppNetwork, extensions: ExtensionRepository, telegram: Telegram) {
    val blocked = remember(network) { MutableStateFlow(false) }
    // why: the collection belongs to this composition, so leaving it cancels the flow instead of leaving an eager stateIn running on the app scope
    LaunchedEffect(network, blocked) {
        network.networkImagesBlocked().collect { blocked.value = it }
    }
    // why: setSingletonImageLoaderFactory throws once any earlier AsyncImage created the default singleton (process-wide, so in the test JVM); setUnsafe replaces it, and in the app this is the first call anyway; remember and not an effect, so it is set before the first AsyncImage composes
    @Suppress("RememberReturnType")
    remember(network, cacheDir, scope, downloads, appNetwork, blocked, extensions, telegram) {
        SingletonImageLoader.setUnsafe { context ->
            val memory by lazy { imageMemoryCache(context) }
            ImageLoader.Builder(context)
                .components {
                    // why: an extension must not show local files (ADR 0004, #199), so every request is checked here, before any fetcher
                    add(OnlyAllowedImages { downloads.locations().map { it.path.toPath() } + cacheDir })
                    add(ExtensionSessionHeaders { id, url, existing -> extensions.webViewSessionHeaders(id, listOf(url), existing) })
                    add(CacheOnlyWhileBlocked(blocked))
                    add(DrawnPagesFirst())
                    add(TelegramPictures(telegram::picture))
                    add(
                        NetworkFetcher.Factory(
                            networkClient = {
                                SessionSafeNetworkClient(appNetwork.httpClient()) { id, url, existing -> extensions.webViewSessionHeaders(id, listOf(url), existing) }
                            },
                            concurrentRequestStrategy = { SharedDownloads() },
                        ),
                    )
                    addPlatformDecoders(scope)
                    // why: last, so a slice waits for another's decode only once everything before let both through, and its key has the owning extension
                    add(OneStripDecode(scope) { memory })
                }
                .memoryCache { memory }
                // why: Coil's default disk cache is in the temp dir, which is RAM on a tmpfs and wiped with the Flatpak sandbox, so every session downloaded every image again (#134)
                .diskCache { DiskCache.Builder().directory(cacheDir / "images").maxSizeBytes(IMAGE_DISK_BYTES).build() }
                .build()
        }
    }
}

/** Decoded images kept in memory; sized per platform. */
expect fun imageMemoryCache(context: PlatformContext): MemoryCache

private const val IMAGE_DISK_BYTES = 256L * 1024 * 1024
