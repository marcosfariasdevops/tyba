package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import io.gitlab.marcosfariasdev.tyba.extensionapi.PageImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.pageRequest
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookImage as LoadedBookImage

private sealed interface ImageLoad {
    data object Pending : ImageLoad

    data object Missing : ImageLoad

    class Ready(val bytes: ByteArray?, val url: String?, val headers: Map<String, String>) : ImageLoad
}

private fun LoadedBookImage?.toLoad(): ImageLoad = when (this) {
    null -> ImageLoad.Missing
    is LoadedBookImage.Bytes -> ImageLoad.Ready(bytes, null, emptyMap())
    is LoadedBookImage.Url -> ImageLoad.Ready(null, url, headers)
}

/**
 * A book's image, drawn within [width] and [maxHeight] with its own proportions; its place is kept while it loads. The image is read off the main thread
 * on [dispatcher]. When it cannot be read or decoded, its alt text shows, or nothing.
 */
@Composable
fun BookImage(
    book: OpenedBook,
    block: Block.Image,
    width: Dp,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    source: String? = null,
) {
    val density = LocalDensity.current
    val (wPx, hPx) = remember(block, width, maxHeight, density) {
        with(density) { bookImageSize(block, width.toPx(), maxHeight.toPx(), density) }
    }
    val load by produceState<ImageLoad>(ImageLoad.Pending, book, block.src) {
        value = withContext(dispatcher) { runCatching { book.image(block.src) }.getOrNull().toLoad() }
    }
    var failed by remember(block.src) { mutableStateOf(false) }
    val context = LocalPlatformContext.current
    val described = if (block.alt == null) Modifier else Modifier.semantics { contentDescription = block.alt.orEmpty() }
    Box(modifier.size(density.toDpOf(wPx), density.toDpOf(hPx)).then(described)) {
        val ready = load as? ImageLoad.Ready
        val model = remember(ready, block.src, source) { ready?.let { imageModel(context, block.src, it, source) } }
        if (model != null && !failed) {
            AsyncImage(model, null, Modifier.size(density.toDpOf(wPx), density.toDpOf(hPx)), contentScale = ContentScale.Fit, onError = { failed = true })
        } else if (load == ImageLoad.Missing || failed) {
            block.alt?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun imageModel(context: coil3.PlatformContext, src: String, ready: ImageLoad.Ready, source: String?): ImageRequest {
    val url = ready.url
    if (url != null) return pageRequest(context, PageImage(url), ready.headers, source = source)
    // why: the cache key names the bytes and the src, so a recomposition or a second book with the same src does not decode the wrong image
    return ImageRequest.Builder(context).data(ready.bytes).memoryCacheKey("book-image:${ready.bytes.contentHashCode()}:$src").build()
}
