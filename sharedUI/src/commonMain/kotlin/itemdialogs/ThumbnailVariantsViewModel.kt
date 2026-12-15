package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.SaveThumbnailVariantsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Loads a thumbnail variant's image by URL; null when it is missing or out of reach. */
internal fun interface ThumbnailFetcher {
    suspend fun fetch(url: String): ByteArray?
}

/** [ThumbnailFetcher] over the app's [http] client. */
internal fun httpThumbnailFetcher(http: HttpClient): ThumbnailFetcher = ThumbnailFetcher { url ->
    try {
        http.get(url).body<ByteArray>()
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
        // why: a missing or unreachable variant image is reported via notice or skipped on background save; CancellationException is rethrown above
        null
    }
}

/** What the thumbnail chooser shows of an item: the thumbnail the user [pinned], the variants' images [stored] on the device, and whether to [saveAll] of them. */
@Immutable
internal data class ThumbnailVariantsUiState(
    val pinned: PinnedThumbnail? = null,
    val stored: Map<String, ByteArray> = emptyMap(),
    val saveAll: Boolean = false,
)

/**
 * What the thumbnail chooser does: [fetch] a variant's image, [store] the images of every variant, [clearPin] to go back to the source's own, and
 * [pin] one variant's image, which returns once it is stored.
 */
@Stable
internal class ThumbnailVariantsEvents(
    val fetch: suspend (url: String) -> ByteArray?,
    val store: (images: Map<String, ByteArray>) -> Unit,
    val clearPin: () -> Unit,
    val pin: suspend (variantId: String?, image: ByteArray) -> Unit,
)

/**
 * The thumbnail chooser of [item] (docs/library.md) over [artwork]: the pinned thumbnail and the variants kept on the device, with the
 * "keep every thumbnail variant" setting of [prefs]; [fetcher] loads a variant's image.
 */
internal class ThumbnailVariantsViewModel(private val item: PlayItem, private val artwork: ArtworkRepository, prefs: PrefStore, private val fetcher: ThumbnailFetcher) : ViewModel() {
    // why: the stored setting on the first frame, so the chooser does not start without saving and then save
    private val saveAll = prefs.prefState(SaveThumbnailVariantsPref)

    val uiState: StateFlow<ThumbnailVariantsUiState> = combine(artwork.pinnedThumbnailRow(item.source, item.itemId), artwork.storedThumbnails(item.source, item.itemId), saveAll, ::ThumbnailVariantsUiState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), ThumbnailVariantsUiState(saveAll = saveAll.value))

    val events: ThumbnailVariantsEvents = ThumbnailVariantsEvents(fetcher::fetch, ::store, ::clearPin, ::pin)

    private fun store(images: Map<String, ByteArray>) {
        viewModelScope.launch { artwork.storeThumbnailVariants(item.source, item.itemId, images) }
    }

    private fun clearPin() {
        viewModelScope.launch { artwork.clearPinnedThumbnail(item.source, item.itemId) }
    }

    private suspend fun pin(variantId: String?, image: ByteArray) = artwork.setPinnedThumbnail(item.source, item.itemId, variantId, image)

    private companion object {
        // why: the chooser keeps reading through a configuration change, then stops once nothing reads it
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
