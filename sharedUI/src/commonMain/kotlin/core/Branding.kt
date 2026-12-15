package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageQuality
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageLadder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.Branding
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedui.AppViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * What the cards' DeArrow titles and thumbnails go through, built by [AppViewModel.branding]: [config] is null while DeArrow is off, [lookup]
 * asks DeArrow about an item, and [quality] and [qualityNow] are the thumbnail quality that applies to a source on the current network.
 */
internal class BrandingContext(
    val config: DeArrowConfig?,
    val lookup: suspend (DeArrowConfig, PlayItem) -> Branding?,
    val quality: (source: String) -> Flow<ImageQuality>,
    val qualityNow: (source: String) -> ImageQuality,
)

internal val LocalBranding = staticCompositionLocalOf<BrandingContext?> { null }

/** DeArrow's title and thumbnail for [item] once they load; null while DeArrow is off, has nothing or is still looking. */
@Composable
internal fun rememberBranding(item: PlayItem): Branding? {
    val ctx = LocalBranding.current
    val config = ctx?.config
    val b by produceState<Branding?>(null, config, item.url) {
        value = if (ctx != null && config != null) ctx.lookup(config, item) else null
    }
    return b
}

/** [item] with its DeArrow title and thumbnail once they load; the item itself while DeArrow is off or has nothing. For display only: actions keep the original. */
@Composable
internal fun rememberBranded(item: PlayItem): PlayItem {
    val got = rememberBranding(item) ?: return item
    return item.copy(title = got.title ?: item.title, thumbnail = got.thumbnail ?: item.thumbnail)
}

/** What [item]'s thumbnail tries, in order: DeArrow's (when on and found), the stored sizes for the quality that applies now, then the item's single URL (grill #213 Q3, #214 Q4). */
@Composable
internal fun rememberThumbnailCandidates(item: PlayItem): List<String> {
    val branding = rememberBranding(item)
    val ctx = LocalBranding.current
    // why: the stored quality on the first frame, so a card does not start one image request with the default and then another (#434)
    val quality by remember(ctx, item.source) { ctx?.quality(item.source) ?: emptyFlow() }
        .collectAsStateWithLifecycle(remember(ctx, item.source) { ctx?.qualityNow(item.source) ?: ImageKind.THUMBNAIL.default })
    return remember(branding?.thumbnail, item.thumbnails, quality, item.thumbnail) {
        (listOfNotNull(branding?.thumbnail) + imageLadder(item.thumbnails, ImageKind.THUMBNAIL, quality) + listOfNotNull(item.thumbnail)).distinct()
    }
}
