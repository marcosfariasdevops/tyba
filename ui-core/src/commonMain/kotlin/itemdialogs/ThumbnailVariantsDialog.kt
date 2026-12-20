package io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PinnedThumbnail
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranding
import io.gitlab.marcosfariasdev.tyba.sharedui.core.show
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.thumbnails_pin
import io.gitlab.marcosfariasdev.tyba.uicore.resources.thumbnails_pin_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.thumbnails_pinned
import io.gitlab.marcosfariasdev.tyba.uicore.resources.thumbnails_reset
import io.gitlab.marcosfariasdev.tyba.uicore.resources.thumbnails_saved
import io.gitlab.marcosfariasdev.tyba.uicore.resources.thumbnails_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.ParametersDefinition
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

private const val OWN_VARIANT_KEY = "own"
private const val DEARROW_VARIANT_ID = "dearrow"

/** One image the viewer can pick: the source's own (id null), DeArrow, or one [ThumbnailVariant]. */
private class ThumbnailChoice(
    val id: String?,
    val images: List<SizedImage>,
    val label: String?,
    val localBytes: ByteArray? = null,
) {
    /** Key used in [ArtworkRepository.storedThumbnails] and grid item keys; non-null even for the source's own image. */
    val storageKey: String get() = id ?: OWN_VARIANT_KEY

    /** The variant's largest image URL, fetched when no [localBytes] are on disk. */
    val best: String? get() = images.maxByOrNull { (it.width ?: 0).toLong() * (it.height ?: 0) }?.url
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

/**
 * Browses an item's thumbnail variants (the source's own, DeArrow when enabled, each source variant, and any variants saved on disk,
 * docs/library.md) and lets the user pin one, keeping its image on the device, or go back to the source's own.
 */
@Composable
fun ThumbnailVariantsScreen(item: PlayItem, onDismiss: () -> Unit, deArrowThumbnail: String? = rememberBranding(item)?.thumbnail) {
    // why: Koin keeps a ViewModel under its key until the owner is cleared, so each opening of the chooser takes a key of its own
    val session = rememberSaveable { Random.nextLong() }
    val viewModel: ThumbnailVariantsViewModel = koinViewModel(key = "thumbnail-variants-$session", parameters = thumbnailParameters(item))
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ThumbnailVariantsDialog(item, state, viewModel.events, deArrowThumbnail, onDismiss)
}

private fun thumbnailParameters(item: PlayItem): ParametersDefinition = { parametersOf(item) }

/** The chooser's dialog of [item] in [state], doing what [events] say; [deArrowThumbnail] is DeArrow's thumbnail while DeArrow is on. */
@Composable
fun ThumbnailVariantsDialog(item: PlayItem, state: ThumbnailVariantsUiState, events: ThumbnailVariantsEvents, deArrowThumbnail: String?, onDismiss: () -> Unit) {
    val notices = LocalNotices.current
    val scope = rememberCoroutineScope()
    val pinned = state.pinned
    val stored = state.stored
    val deArrowLabel = stringResource(CoreRes.string.dearrow_title)
    val savedLabel = stringResource(CoreRes.string.thumbnails_saved)
    val choices = remember(item, deArrowThumbnail, deArrowLabel, savedLabel, stored, pinned) {
        buildThumbnailChoices(item, deArrowThumbnail, deArrowLabel, savedLabel, stored, pinned)
    }
    val saveAll = state.saveAll
    var pinningKey by remember { mutableStateOf<String?>(null) }

    // why: the opt-in setting keeps every variant's image on disk once the user opens the chooser, so a losing variant stays after the source drops it
    LaunchedEffect(saveAll, item, deArrowThumbnail, stored.keys) {
        if (!saveAll) return@LaunchedEffect
        val images = buildMap {
            for (choice in choices) {
                if (choice.storageKey in stored) continue
                val url = choice.best ?: continue
                events.fetch(url)?.let { put(choice.storageKey, it) }
            }
        }
        if (images.isNotEmpty()) events.store(images)
    }

    AdaptiveDialog(
        title = stringResource(CoreRes.string.thumbnails_title),
        onDismiss = onDismiss,
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
        tag = "thumbnail-variants-dialog",
    ) {
        Column {
            if (pinned != null) {
                TextButton(events.clearPin) {
                    Text(stringResource(CoreRes.string.thumbnails_reset))
                }
            }
            LazyVerticalGrid(
                GridCells.Adaptive(140.dp),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                items(choices, key = { it.storageKey }) { choice ->
                    val isPinned = pinned != null && pinned.variantId == choice.id
                    val shape = MaterialTheme.shapes.small
                    val thumbMod = Modifier
                        .fillMaxWidth()
                        .aspectRatio(CardShape.LANDSCAPE.aspect)
                        .clip(shape)
                        .let { m -> if (isPinned) m.border(2.dp, MaterialTheme.colorScheme.primary, shape) else m }
                    Column(
                        Modifier.padding(bottom = Spacing.sm).clickable(enabled = pinningKey == null) {
                            scope.launch {
                                pinningKey = choice.storageKey
                                try {
                                    val bytes = choice.localBytes ?: choice.best?.let { events.fetch(it) }
                                    if (bytes != null) {
                                        events.pin(choice.id, bytes)
                                    } else {
                                        notices.show(getString(CoreRes.string.thumbnails_pin_failed))
                                    }
                                } finally {
                                    pinningKey = null
                                }
                            }
                        },
                    ) {
                        val shown = choice.localBytes ?: choice.best?.let { sourceImageModel(LocalPlatformContext.current, it, item.source) }
                        if (shown != null) AsyncImage(shown, null, thumbMod, contentScale = ContentScale.Crop)
                        Text(
                            if (isPinned) stringResource(CoreRes.string.thumbnails_pinned) else choice.label ?: stringResource(CoreRes.string.thumbnails_pin),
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
