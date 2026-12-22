package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.MemberKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_kind_channel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_link_reference
import org.jetbrains.compose.resources.stringResource

private val WaveHeights = listOf(0.35f, 0.7f, 0.5f, 0.95f, 0.6f, 0.8f, 0.4f, 0.65f, 1f, 0.55f, 0.75f, 0.45f, 0.6f, 0.3f)

@Composable
fun CoverBesideWaveform(url: String, alpha: Float, onError: (Throwable?) -> Unit, modifier: Modifier = Modifier, source: String? = null) = Row(modifier.testTag("cover-beside-waveform").clearAndSetSemantics {}.aspectRatio(2.1f).alpha(alpha), horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
    val shape = MaterialTheme.shapes.medium
    Surface(Modifier.fillMaxHeight().aspectRatio(1f), shape = shape, shadowElevation = 6.dp) {
        AsyncImage(sourceImageModel(LocalPlatformContext.current, url, source), null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop, onError = { onError(it.result.throwable) })
    }
    Canvas(Modifier.fillMaxHeight(0.6f).weight(1f)) {
        val w = size.width / (WaveHeights.size * 2 - 1)
        WaveHeights.forEachIndexed { i, f ->
            val h = size.height * f
            drawRoundRect(OnScrim.copy(alpha = 0.85f), Offset(i * 2 * w, (size.height - h) / 2), Size(w, h), CornerRadius(w / 2))
        }
    }
}

@Composable
fun PulsingLiveDot() {
    val pulse = if (reduceMotion()) null else rememberInfiniteTransition().animateFloat(1f, 0.3f, infiniteRepeatable(tween(Motion.EXTRA_LONG3), RepeatMode.Reverse))
    // why: read in the layer, not in composition, so the pulse redraws the dot alone and recomposes nothing each frame (#434)
    Box(Modifier.clearAndSetSemantics {}.size(6.dp).graphicsLayer { alpha = pulse?.value ?: 1f }.background(OnScrim, CircleShape))
}

/** The icon of one item of this media family, beside its [itemLabel]. */
val FeedKind.itemIcon: ImageVector
    get() = when (this) {
        FeedKind.AUTOMATIC, FeedKind.DYNAMIC, FeedKind.VIDEOS -> Icons.Default.PlayArrow
        FeedKind.SERIES -> Icons.Outlined.VideoLibrary
        FeedKind.COMICS -> Icons.AutoMirrored.Filled.MenuBook
        FeedKind.MUSIC -> Icons.Default.MusicNote
        FeedKind.PODCASTS -> Icons.Default.Mic
        FeedKind.BOOKS -> Icons.Default.AutoStories
        FeedKind.AUDIOBOOKS -> Icons.Default.Headphones
    }

/** The icon for a media link member's kind and type: a person for a channel, the content type for a series. */
fun memberTypeIcon(kind: SubscriptionKind, type: ContentType?): ImageVector = when {
    kind == SubscriptionKind.CHANNEL -> Icons.Outlined.AccountCircle

    else -> when (type ?: ContentType.VIDEO) {
        ContentType.VIDEO -> Icons.Default.Movie
        ContentType.LIVE -> Icons.Default.Sensors
        ContentType.PODCAST -> Icons.Default.Mic
        ContentType.MUSIC -> Icons.Default.MusicNote
        ContentType.COMIC -> Icons.AutoMirrored.Filled.MenuBook
        ContentType.BOOK -> Icons.Default.AutoStories
        ContentType.AUDIOBOOK -> Icons.Default.Headphones
    }
}

/** What [memberTypeIcon] shows, in words: "Channel", or the series' content type. */
@Composable
fun memberTypeLabel(kind: SubscriptionKind, type: ContentType?): String = if (kind == SubscriptionKind.CHANNEL) stringResource(CoreRes.string.media_link_kind_channel) else stringResource(typeLabel(type ?: ContentType.VIDEO))

/** Each member's source icon with its type icon beside it, the icons and names from [sources]; a reference member (ADR 0006) shows a globe. Each icon is labelled. */
@Composable
fun MemberIcons(members: List<Pair<MemberKey, ContentType?>>, sources: InstalledSources, size: Dp = 16.dp) {
    val icons = sources.extensionIcons
    val extensions = sources.installed.orEmpty()
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        members.forEach { (key, type) ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (key.isReference) {
                    Icon(Icons.Default.Public, stringResource(CoreRes.string.media_link_reference), Modifier.size(size), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ExtensionIcon(sourceLabel(key.source, extensions), icons[key.source], size, label = true)
                }
                Icon(memberTypeIcon(key.kind, type), memberTypeLabel(key.kind, type), Modifier.size(size), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
