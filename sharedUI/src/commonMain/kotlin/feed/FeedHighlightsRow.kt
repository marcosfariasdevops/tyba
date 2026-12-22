package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.carousel.HorizontalUncontainedCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UploadFrequency
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_also_new_label
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_biweekly
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_daily
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_few_per_week
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_monthly
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_rarely
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_frequency_weekly
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_audiobooks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_counts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_podcasts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_series
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_works
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlights_label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val CARD_WIDTH = 176.dp
private val COVER_HEIGHT = 60.dp
private val COVER_OVERLAP = 20.dp
private val PORTRAIT_WIDTH = 40.dp
private val SQUARE_SIZE = 48.dp
private val VIDEO_SIZE = 44.dp

/**
 * The Feed's highlights row (docs/ui.md): a carousel of one card per [HighlightGroup], each with up to three stacked covers, the group's label and its
 * counts. A tap on a card calls [onOpen] with its kind. The caller shows it only below the expanded width class.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FeedHighlightsRow(groups: List<HighlightGroup>, onOpen: (HighlightKind) -> Unit, modifier: Modifier = Modifier, alsoNew: Boolean = false) {
    val label = stringResource(if (alsoNew) Res.string.feed_also_new_label else Res.string.feed_highlights_label)
    // why: an uncontained carousel keeps every card at its own width, so the small cards are not stretched or masked as a multi-browse one would
    HorizontalUncontainedCarousel(
        state = rememberCarouselState { groups.size },
        itemWidth = CARD_WIDTH,
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.xs).testTag("feed-highlights").semantics { contentDescription = label },
        itemSpacing = 8.dp,
        contentPadding = PaddingValues(horizontal = LocalGridMargin.current),
    ) { i ->
        val group = groups[i]
        // why: the carousel's own mask keeps every card's corners rounded as it scrolls under the edge, so the card is not clipped by hand
        HighlightCard(group, Modifier.maskClip(MaterialTheme.shapes.extraLarge)) { onOpen(group.kind) }
    }
}

@Composable
private fun HighlightCard(group: HighlightGroup, modifier: Modifier, onClick: () -> Unit) {
    val counts = highlightCounts(group)
    Surface(
        onClick,
        modifier.width(CARD_WIDTH).semantics { role = Role.Button }.testTag("feed-highlight-${group.kind}"),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(Modifier.padding(Spacing.md)) {
            CoverStack(group)
            Text(
                stringResource(group.kind.label),
                Modifier.padding(top = Spacing.sm),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(counts, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// why: the covers lean on one another from the left, the first on top, so up to three read as a stack; a group with none keeps the stack's height, so the cards match
@Composable
private fun CoverStack(group: HighlightGroup) {
    val context = LocalPlatformContext.current
    val art = group.entries.mapNotNull { e ->
        (if (group.kind == HighlightKind.VIDEOS) e.avatar ?: e.cover else e.cover)?.let { it to e.key.source }
    }.take(3)
    Box(Modifier.fillMaxWidth().height(COVER_HEIGHT)) {
        // why: later children draw on top, so the covers are laid down from the last to the first
        art.indices.reversed().forEach { i ->
            val shape = if (group.kind == HighlightKind.VIDEOS) CircleShape else MaterialTheme.shapes.small
            val sizing = when (group.kind) {
                HighlightKind.SERIES, HighlightKind.COMICS, HighlightKind.BOOKS -> Modifier.width(PORTRAIT_WIDTH).aspectRatio(CardShape.PORTRAIT.aspect)
                HighlightKind.MUSIC, HighlightKind.PODCASTS, HighlightKind.AUDIOBOOKS -> Modifier.size(SQUARE_SIZE)
                HighlightKind.VIDEOS -> Modifier.size(VIDEO_SIZE)
            }
            AsyncImage(
                sourceImageModel(context, art[i].first, art[i].second),
                null,
                Modifier.offset(COVER_OVERLAP * i).then(sizing).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant).mediaCorrection(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}

/** The group's counts as the row's cards and the pane's sections say them: "3 works · 7 new". */
@Composable
internal fun highlightCounts(group: HighlightGroup): String = stringResource(
    Res.string.feed_highlight_counts,
    pluralStringResource(Res.plurals.feed_highlight_works, group.works, group.works),
    pluralStringResource(Res.plurals.feed_highlight_new, group.items, group.items),
)

internal val HighlightKind.label: StringResource
    get() = when (this) {
        HighlightKind.SERIES -> Res.string.feed_highlight_series
        HighlightKind.COMICS -> Res.string.feed_highlight_comics
        HighlightKind.BOOKS -> Res.string.feed_highlight_books
        HighlightKind.AUDIOBOOKS -> Res.string.feed_highlight_audiobooks
        HighlightKind.PODCASTS -> Res.string.feed_highlight_podcasts
        HighlightKind.MUSIC -> Res.string.feed_highlight_music
        HighlightKind.VIDEOS -> Res.string.feed_highlight_videos
    }

internal val UploadFrequency.label: StringResource
    get() = when (this) {
        UploadFrequency.DAILY -> Res.string.feed_frequency_daily
        UploadFrequency.FEW_PER_WEEK -> Res.string.feed_frequency_few_per_week
        UploadFrequency.WEEKLY -> Res.string.feed_frequency_weekly
        UploadFrequency.BIWEEKLY -> Res.string.feed_frequency_biweekly
        UploadFrequency.MONTHLY -> Res.string.feed_frequency_monthly
        UploadFrequency.RARELY -> Res.string.feed_frequency_rarely
    }
