package io.gitlab.marcosfariasdev.tyba.sharedui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.barInsets
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.paneSizeClass
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel

/** The creator whose banner is across the top of the page, or null: a page about something else, or about a creator without one. */
internal val DetailIdentity.bannered: DetailArt.Portrait? get() = (art as? DetailArt.Portrait)?.takeIf { it.banner != null }

/** A creator's avatar over the edge of the banner: its size, the ring of the page's colour around it, and how much of it is over the banner. */
private enum class CreatorArt(val size: Dp, val ring: Dp, val over: Dp) {
    COLUMN(88.dp, 4.dp, 40.dp),
    PANE(112.dp, 6.dp, 56.dp),
}

/** The banner of a supporting pane, below what the system draws over the top of the window. */
private val PaneBanner = 128.dp

/** How far the avatar in one column is under the bar, whose buttons it must not touch. */
private val UnderBar = Spacing.xs

/** What a wide column's banner adds to a phone's, so it does not turn into a strip. */
private fun bannerExtra(width: Dp): Dp = (width / BANNER_RATIO - BannerMin).coerceIn(0.dp, BannerExtraMax)

private const val BANNER_RATIO = 6
private val BannerMin = 120.dp
private val BannerExtraMax = 40.dp

/** The room the system takes at the top of the window, which a banner reaches under. */
@Composable
private fun systemTop(): Dp = TopAppBarDefaults.windowInsets.asPaddingValues().calculateTopPadding()

/** How tall the banner of a column [width] wide is, from the top of the page: its bar, which is over it, and what the avatar stands on. */
// why: the bar's height is worked out and not measured, or the banner and the header would meet a frame late
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun columnBannerHeight(width: Dp): Dp = barInsets().asPaddingValues().calculateTopPadding() + TopAppBarDefaults.TopAppBarExpandedHeight + UnderBar + CreatorArt.COLUMN.over + bannerExtra(width)

/** How tall the banner of a supporting pane is, from the top of the window. */
@Composable
internal fun paneBannerHeight(): Dp = systemTop() + PaneBanner

/**
 * A creator's [banner] across the top of a page or a pane, [height] tall whether its image is there or not. Without one, and while the page is [blurred],
 * it is a band of the page's [colour]. [onDrawn] says the image is there.
 */
@Composable
internal fun CreatorBanner(banner: DetailBanner, source: String?, blurred: Boolean, height: Dp, colour: () -> Color, modifier: Modifier = Modifier, onDrawn: (url: String) -> Unit = {}) {
    val url = banner.imageUrl.takeUnless { blurred }
    val system = systemTop()
    val surface = MaterialTheme.colorScheme.surface
    Box(modifier.fillMaxWidth().height(height).clipToBounds().background(MaterialTheme.colorScheme.surfaceContainerHigh).drawBehind { drawRect(colour()) }.testTag("detail-banner")) {
        if (url != null) {
            AsyncImage(
                sourceImageModel(LocalPlatformContext.current, url, source),
                null,
                Modifier.fillMaxSize().mediaCorrection().testTag("detail-banner-image"),
                onSuccess = { onDrawn(url) },
                contentScale = ContentScale.Crop,
            )
        }
        // why: the system's own icons go by the theme and not by the image under them
        if (system > 0.dp) Box(Modifier.fillMaxWidth().height(system * 2).background(Brush.verticalGradient(listOf(surface.copy(alpha = SYSTEM_VEIL), surface.copy(alpha = 0f)))))
    }
}

private const val SYSTEM_VEIL = 0.7f

/**
 * The header of a creator with a banner (docs/ui.md), below the bar of one column or at the top of a [pane]: the avatar over the banner's edge, the names under
 * that edge, then the actions, with [search] in one column. The banner itself is the page's ([CreatorBanner]), as it reaches behind the bar.
 */
@Composable
internal fun CreatorHeader(model: DetailModel, art: DetailArt.Portrait, width: Dp, inset: Dp, pane: Boolean, blurred: Boolean, search: DetailAction?, onArt: (url: String) -> Unit, modifier: Modifier = Modifier, end: @Composable () -> Unit) {
    val identity = model.identity
    val size = if (pane) CreatorArt.PANE else CreatorArt.COLUMN
    val wide = !pane && paneSizeClass(width).atLeastMedium
    val stacked = pane || (!wide && LocalDensity.current.fontScale >= LARGE_TEXT)
    val top = if (pane) paneBannerHeight() - size.over else UnderBar + bannerExtra(width)
    Column(
        modifier.fillMaxWidth().padding(start = inset, top = top, end = inset, bottom = Spacing.sm).testTag("detail-header"),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        horizontalAlignment = if (stacked) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (stacked) {
            CreatorAvatar(art, identity, size, blurred, onArt)
            DetailNames(identity, blurred, brief = false, centred = true, title = if (pane) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge, line = MaterialTheme.typography.bodyMedium)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
                CreatorAvatar(art, identity, size, blurred, onArt)
                DetailNames(identity, blurred, brief = false, Modifier.weight(1f).padding(top = size.over + Spacing.sm), title = MaterialTheme.typography.titleLarge, line = MaterialTheme.typography.bodySmall)
            }
        }
        DetailActionRow(model.actions, if (pane || wide) ActionsWidth else Modifier, more = pane, search = search.takeUnless { pane }, tall = pane)
        end()
    }
}

@Composable
private fun CreatorAvatar(art: DetailArt.Portrait, identity: DetailIdentity, size: CreatorArt, blurred: Boolean, onArt: (url: String) -> Unit) {
    val surface = MaterialTheme.colorScheme.surface
    Box(Modifier.testTag("detail-avatar").drawBehind { drawCircle(surface, size.size.toPx() / 2 + size.ring.toPx()) }) {
        // why: an initial or a face would name a blurred creator
        Avatar(if (blurred) "" else identity.title, art.imageUrl.takeUnless { blurred }, size = size.size, source = art.source ?: identity.source, onLoaded = onArt)
    }
}
