package io.gitlab.marcosfariasdev.tyba.sharedui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HighlightKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMarked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberWorkText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.comics_new_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_audiobooks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_counts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_paused
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_podcasts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_see_all_named
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_series
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_highlight_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_new_episodes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_new_parts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_new_releases
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_new_videos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_new_volumes
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The most works of one kind the pane and the row show; See all leads to the rest. */
internal const val MAX_GROUP_WORKS = 6

private val COVER_HEIGHT = 80.dp
private val PORTRAIT_WIDTH = 56.dp

/** One work of Also new (docs/ui.md), the same card in the pane and in the row: its cover, its name, what is new and a chevron; a tap opens the Inbox on it. */
@Composable
internal fun HighlightCard(kind: HighlightKind, work: HighlightEntry, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fresh = pluralStringResource(kind.newItems, work.newItems, work.newItems)
    val type = work.workType
    val name = if (type == null) CardText(work.name) else rememberWorkText(work.key.source, work.key.creatorId, work.name, WorkInfo(type, work.avatar, rating = work.rating), visible = !work.blurred)
    Card(
        onClick,
        modifier.semantics { role = Role.Button }.testTag("feed-highlight-work-${work.key.source}-${work.key.creatorId}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer, contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Row(
            Modifier.heightIn(min = COVER_HEIGHT + Spacing.sm * 2).padding(start = Spacing.sm, top = Spacing.sm, end = Spacing.md, bottom = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HighlightCover(kind, work, Modifier.testTag("feed-highlight-art-${work.key.source}-${work.key.creatorId}"))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                // why: the name is masked where the content gate blurs every new item, as the Comics card masks it
                Text(if (work.blurred) name.title.masked() else name.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                AiMarked(name.translated, spoken = true) {
                    Text(
                        if (work.paused) stringResource(Res.string.feed_highlight_counts, fresh, stringResource(Res.string.feed_highlight_paused)) else fresh,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The way to every work of a kind in the Inbox, for each of [groups] with several, whether or not all of them have a card. */
@Composable
internal fun HighlightSeeAll(groups: List<HighlightGroup>, onOpen: (HighlightKind) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    groups.filter { it.entries.size > 1 }.forEach { group ->
        AssistChip({ onOpen(group.kind) }, { Text(stringResource(Res.string.feed_highlight_see_all_named, stringResource(group.kind.label), group.entries.size)) }, Modifier.testTag("feed-highlight-see-all-${group.kind}"))
    }
}

@Composable
private fun HighlightCover(kind: HighlightKind, work: HighlightEntry, modifier: Modifier) {
    // why: a drowned video channel is no work with a cover, so its own picture stands for it, unless the gate blurs all it has
    if (kind == HighlightKind.VIDEOS && !work.blurred) {
        return Box(modifier.size(COVER_HEIGHT).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { Avatar(work.name, work.avatar, size = PORTRAIT_WIDTH, source = work.key.source) }
    }
    val portrait = kind == HighlightKind.SERIES || kind == HighlightKind.COMICS || kind == HighlightKind.BOOKS
    val context = LocalPlatformContext.current
    AsyncImage(
        work.cover?.let { sourceImageModel(context, it, work.key.source) },
        null,
        modifier.height(COVER_HEIGHT).width(if (portrait) PORTRAIT_WIDTH else COVER_HEIGHT).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest).mediaCorrection(),
        contentScale = ContentScale.Crop,
    )
}

/** What this kind calls its new items. */
private val HighlightKind.newItems: PluralStringResource
    get() = when (this) {
        HighlightKind.SERIES, HighlightKind.PODCASTS -> Res.plurals.feed_new_episodes
        HighlightKind.COMICS -> Res.plurals.comics_new_chapters
        HighlightKind.MUSIC -> Res.plurals.feed_new_releases
        HighlightKind.BOOKS -> Res.plurals.feed_new_volumes
        HighlightKind.AUDIOBOOKS -> Res.plurals.feed_new_parts
        HighlightKind.VIDEOS -> Res.plurals.feed_new_videos
    }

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
