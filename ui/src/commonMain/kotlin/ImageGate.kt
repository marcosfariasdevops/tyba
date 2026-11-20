package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.core.network.appHttpClient
import coil3.network.ktor3.KtorNetworkFetcherFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import coil3.memory.MemoryCache
import coil3.intercept.Interceptor
import coil3.request.CachePolicy
import coil3.request.ImageResult
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.networkImagesBlocked
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

// why: images come from stored URLs all over the app, so the data saver's "don't load images" is enforced in the loader, not at each AsyncImage
private class CacheOnlyWhileBlocked(private val blocked: StateFlow<Boolean>) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult =
        if (!blocked.value) chain.proceed()
        else chain.withRequest(chain.request.newBuilder().networkCachePolicy(CachePolicy.DISABLED).build()).proceed()
}

@Composable
internal fun DataSaverImageLoader(library: Library) {
    val blocked = remember(library) { library.networkImagesBlocked().stateIn(library.scope, SharingStarted.Eagerly, false) }
    setSingletonImageLoaderFactory { context -> ImageLoader.Builder(context)
            .components {
                add(CacheOnlyWhileBlocked(blocked))
                add(KtorNetworkFetcherFactory(httpClient = { appHttpClient() }))
            }
            // why: the default sizes the cache from available memory, and full-size decodes filled the desktop heap (#8)
            .memoryCache { MemoryCache.Builder().maxSizeBytes(IMAGE_MEMORY_BYTES).build() }
            .build() }
}

private const val IMAGE_MEMORY_BYTES = 96L * 1024 * 1024
