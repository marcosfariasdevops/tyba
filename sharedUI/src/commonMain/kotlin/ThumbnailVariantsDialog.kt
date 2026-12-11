package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SaveThumbnailVariantsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.clearPinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pinnedThumbnailRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setPinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.storeThumbnailVariants
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.storedThumbnails
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_pin_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_pinned
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_reset
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_title
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val OWN_VARIANT_KEY = "own"
private const val DEARROW_VARIANT_ID = "dearrow"

/** One image the viewer can pick: the source's own (id null), DeArrow, or one [ThumbnailVariant]. */
private class ThumbnailChoice(
    val id: String?,
    val images: List<SizedImage>,
    val label: String?,
    val localBytes: ByteArray? = null,
) {
    /** Key used in [storedThumbnails] and grid item keys; non-null even for the source's own image. */
    val storageKey: String get() = id ?: OWN_VARIANT_KEY

    /** The variant's largest image URL, fetched when no [localBytes] are on disk. */
    val best: String? get() = images.maxByOrNull { (it.width ?: 0).toLong() * (it.height ?: 0) }?.url

    /** Prefer locally persisted bytes so losing A/B variants remain viewable and pinnable offline. */
    val model: Any? get() = localBytes ?: best
}

private fun buildThumbnailChoices(
    item: PlayItem,
    deArrowThumbnail: String?,
    deArrowLabel: String,
    savedLabel: String,
    stored: Map<String, ByteArray>,
    pinned: PinnedThumbnail?,
): List<ThumbnailChoice> = buildList {
    val seenKeys = LinkedHashSet<String>()
    val own = item.thumbnails.ifEmpty { listOfNotNull(item.thumbnail?.let { SizedImage(it) }) }
    if (own.isNotEmpty() || OWN_VARIANT_KEY in stored) {
        seenKeys += OWN_VARIANT_KEY
        add(ThumbnailChoice(null, own, null, stored[OWN_VARIANT_KEY]))
    }
    if (deArrowThumbnail != null) {
        seenKeys += DEARROW_VARIANT_ID
        add(ThumbnailChoice(DEARROW_VARIANT_ID, listOf(SizedImage(deArrowThumbnail)), deArrowLabel, stored[DEARROW_VARIANT_ID]))
    }
    for (v in item.thumbnailVariants) {
        if (seenKeys.add(v.id)) {
            add(ThumbnailChoice(v.id, v.images, v.label, stored[v.id]))
        }
    }
    for ((variantId, bytes) in stored) {
        if (seenKeys.add(variantId)) {
            val id = if (variantId == OWN_VARIANT_KEY) null else variantId
            add(ThumbnailChoice(id, emptyList(), savedLabel, bytes))
        }
    }
    val pinnedKey = pinned?.variantId ?: OWN_VARIANT_KEY
    if (pinned != null && seenKeys.add(pinnedKey)) {
        add(ThumbnailChoice(pinned.variantId, emptyList(), savedLabel, pinned.image))
    }
}

private suspend fun fetchThumbnailBytes(library: Library, url: String): ByteArray? = try {
    library.http.get(url).body<ByteArray>()
} catch (e: CancellationException) {
    throw e
} catch (@Suppress("TooGenericExceptionCaught") _: Exception) {
    // why: a missing or unreachable variant image is reported via notice or skipped on background save; CancellationException is rethrown above
    null
}

/**
 * Browses an item's thumbnail variants (the source's own, DeArrow when enabled, each source variant, and any variants saved on disk,
 * docs/library.md) and lets the user pin one, keeping its image on the device, or go back to the source's own.
 */
@Composable
internal fun ThumbnailVariantsDialog(
    item: PlayItem,
    onDismiss: () -> Unit,
    deArrowThumbnail: String? = rememberBranding(item)?.thumbnail,
    fetchImage: (suspend (String) -> ByteArray?)? = null,
) {
    val library = LocalPlayerUi.current.library
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val fetch: suspend (String) -> ByteArray? = fetchImage ?: { url -> fetchThumbnailBytes(library, url) }
    val pinned by remember(item.source, item.itemId) { library.pinnedThumbnailRow(item.source, item.itemId) }.collectAsState(null)
    val stored by remember(item.source, item.itemId) { library.storedThumbnails(item.source, item.itemId) }.collectAsState(emptyMap())
    val deArrowLabel = stringResource(Res.string.dearrow_title)
    val savedLabel = stringResource(Res.string.thumbnails_saved)
    val choices = remember(item, deArrowThumbnail, deArrowLabel, savedLabel, stored, pinned) {
        buildThumbnailChoices(item, deArrowThumbnail, deArrowLabel, savedLabel, stored, pinned)
    }
    val saveAll = rememberPref(library, SaveThumbnailVariantsPref).value
    var pinningKey by remember { mutableStateOf<String?>(null) }

    // why: the opt-in setting keeps every variant's image on disk once the user opens the chooser, so a losing variant stays after the source drops it
    LaunchedEffect(saveAll, item, deArrowThumbnail, stored.keys) {
        if (!saveAll) return@LaunchedEffect
        val images = buildMap {
            for (choice in choices) {
                if (choice.storageKey in stored) continue
                val url = choice.best ?: continue
                fetch(url)?.let { put(choice.storageKey, it) }
            }
        }
        if (images.isNotEmpty()) library.storeThumbnailVariants(item.source, item.itemId, images)
    }

    AdaptiveDialog(
        title = stringResource(Res.string.thumbnails_title),
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(Res.string.common_close)) } },
        tag = "thumbnail-variants-dialog",
    ) {
        Column {
            if (pinned != null) {
                TextButton({ scope.launch { library.clearPinnedThumbnail(item.source, item.itemId) } }) {
                    Text(stringResource(Res.string.thumbnails_reset))
                }
            }
            LazyVerticalGrid(
                GridCells.Adaptive(140.dp),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(choices, key = { it.storageKey }) { choice ->
                    val isPinned = pinned != null && pinned?.variantId == choice.id
                    val shape = MaterialTheme.shapes.small
                    val thumbMod = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clip(shape)
                        .let { m -> if (isPinned) m.border(2.dp, MaterialTheme.colorScheme.primary, shape) else m }
                    Column(
                        Modifier.padding(bottom = Spacing.sm).clickable(enabled = pinningKey == null) {
                            scope.launch {
                                pinningKey = choice.storageKey
                                try {
                                    val bytes = choice.localBytes ?: choice.best?.let { fetch(it) }
                                    if (bytes != null) {
                                        library.setPinnedThumbnail(item.source, item.itemId, choice.id, bytes)
                                    } else {
                                        notices.show(getString(Res.string.thumbnails_pin_failed))
                                    }
                                } finally {
                                    pinningKey = null
                                }
                            }
                        },
                    ) {
                        choice.model?.let { model ->
                            AsyncImage(model, null, thumbMod, contentScale = ContentScale.Crop)
                        }
                        Text(
                            if (isPinned) stringResource(Res.string.thumbnails_pinned) else choice.label ?: stringResource(Res.string.thumbnails_pin),
                            Modifier.padding(top = Spacing.xs),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
