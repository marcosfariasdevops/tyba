package io.gitlab.marcosfariasdev.tyba.sharedui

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SaveThumbnailVariantsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.clearPinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pinnedThumbnailRow
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.setPinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.storeThumbnailVariants
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.appHttpClient
import io.gitlab.marcosfariasdev.tyba.sharedui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.sharedui.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_pinned
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_reset
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.thumbnails_title
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** One image the viewer can pick: the source's own (id null) or one [ThumbnailVariant]. */
private class ThumbnailChoice(val id: String?, val images: List<SizedImage>, val label: String?) {
    /** The variant's largest image, the one pinned and shown large. */
    val best: String? get() = images.maxByOrNull { (it.width ?: 0).toLong() * (it.height ?: 0) }?.url
}

private fun PlayItem.thumbnailChoices(): List<ThumbnailChoice> = buildList {
    val own = thumbnails.ifEmpty { listOfNotNull(thumbnail?.let { SizedImage(it) }) }
    if (own.isNotEmpty()) add(ThumbnailChoice(null, own, null))
    for (v in thumbnailVariants) add(ThumbnailChoice(v.id, v.images, v.label))
}

/**
 * Browses an item's thumbnail variants (the source's own plus each variant, ADR 0156) and lets the user pin one, keeping its image
 * on the device, or go back to the source's own.
 */
@Composable
internal fun ThumbnailVariantsDialog(item: PlayItem, onDismiss: () -> Unit) {
    val library = LocalPlayerUi.current.library
    val scope = rememberCoroutineScope()
    val pinned by remember(item.source, item.itemId) { library.pinnedThumbnailRow(item.source, item.itemId) }.collectAsState(null)
    val choices = remember(item) { item.thumbnailChoices() }
    val saveAll = rememberPref(library, SaveThumbnailVariantsPref).value
    // why: the opt-in setting keeps every variant's image on disk once the user opens the chooser, so a losing variant stays after the source drops it
    LaunchedEffect(saveAll, item) {
        if (!saveAll) return@LaunchedEffect
        val images = buildMap {
            for (choice in choices) {
                val url = choice.best ?: continue
                runCatching { appHttpClient().get(url).body<ByteArray>() }.getOrNull()?.let { put(choice.id ?: "own", it) }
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
                items(choices, key = { it.id ?: "own" }) { choice ->
                    val isPinned = pinned?.variantId == choice.id
                    Column(Modifier.padding(bottom = Spacing.sm).clickable { scope.launch { pin(library, item, choice) } }) {
                        AsyncImage(choice.best, null, Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MaterialTheme.shapes.small), contentScale = ContentScale.Crop)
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

/** Fetches the chosen variant's largest image and pins its bytes for this item. */
private suspend fun pin(library: Library, item: PlayItem, choice: ThumbnailChoice) {
    val url = choice.best ?: return
    val bytes = runCatching { appHttpClient().get(url).body<ByteArray>() }.getOrNull() ?: return
    library.setPinnedThumbnail(item.source, item.itemId, choice.id, bytes)
}
