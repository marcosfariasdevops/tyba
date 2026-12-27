package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.SizedImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageLadder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Branding
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.abs

/**
 * What the cards' DeArrow titles and thumbnails go through, built by `AppViewModel.branding`: [config] is null while DeArrow is off, [lookup]
 * asks DeArrow about an item, and [quality] and [qualityNow] are the thumbnail quality that applies to a source on the current network.
 */
class BrandingContext(
    val config: DeArrowConfig?,
    val lookup: suspend (DeArrowConfig, PlayItem) -> Branding?,
    val quality: (source: String) -> Flow<ImageQuality>,
    val qualityNow: (source: String) -> ImageQuality,
)

val LocalBranding = staticCompositionLocalOf<BrandingContext?> { null }

/** DeArrow's title and thumbnail for [item] once they load; null while DeArrow is off, has nothing or is still looking. */
@Composable
fun rememberBranding(item: PlayItem): Branding? {
    val ctx = LocalBranding.current
    val config = ctx?.config
    val b by produceState<Branding?>(null, config, item.url) {
        value = if (ctx != null && config != null) ctx.lookup(config, item) else null
    }
    return b
}

/** [item] with its DeArrow title and thumbnail once they load; the item itself while DeArrow is off or has nothing. For display only: actions keep the original. */
@Composable
fun rememberBranded(item: PlayItem): PlayItem {
    val got = rememberBranding(item) ?: return item
    return item.copy(title = got.title ?: item.title, thumbnail = got.thumbnail ?: item.thumbnail)
}

/** Whether this image's own proportions match [shape], so cropping would not cut its art. Unknown sizes cannot tell and do not match. */
private fun SizedImage.fits(shape: CardShape): Boolean {
    val w = width ?: return false
    val h = height ?: return false
    if (w <= 0 || h <= 0) return false
    val aspect = w.toFloat() / h
    return when (shape) {
        CardShape.LANDSCAPE -> aspect > 1.1f
        CardShape.PORTRAIT -> aspect < 0.9f
        CardShape.SQUARE -> abs(aspect - 1f) <= 0.1f
    }
}

// why: a portrait or square card prefers a variant whose own proportions fit its shape instead of cropping a landscape source (#1424)
private fun variantLadder(item: PlayItem, shape: CardShape, quality: ImageQuality): List<String> {
    if (shape == CardShape.LANDSCAPE) return emptyList()
    val variant = item.thumbnailVariants.firstOrNull { v -> v.images.any { it.fits(shape) } } ?: return emptyList()
    return imageLadder(variant.images.filter { it.fits(shape) }, ImageKind.THUMBNAIL, quality)
}

/** What [item]'s thumbnail tries, in order: a variant that fits [shape] (when portrait or square), DeArrow's (when on and found), the stored sizes for the quality that applies now, then the item's single URL (grill #213 Q3, #214 Q4). [art], the work's own cover, comes before all of them. */
@Composable
fun rememberThumbnailCandidates(item: PlayItem, shape: CardShape = item.cardShape, art: String? = null): List<String> {
    val branding = rememberBranding(item)
    val ctx = LocalBranding.current
    // why: the stored quality on the first frame, so a card does not start one image request with the default and then another (#434)
    val quality by remember(ctx, item.source) { ctx?.quality(item.source) ?: emptyFlow() }
        .collectAsStateWithLifecycle(remember(ctx, item.source) { ctx?.qualityNow(item.source) ?: ImageKind.THUMBNAIL.default })
    return remember(branding?.thumbnail, item.thumbnails, item.thumbnailVariants, quality, item.thumbnail, shape, art) {
        (listOfNotNull(art) + variantLadder(item, shape, quality) + listOfNotNull(branding?.thumbnail) + imageLadder(item.thumbnails, ImageKind.THUMBNAIL, quality) + listOfNotNull(item.thumbnail)).distinct()
    }
}
