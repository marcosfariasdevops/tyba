package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.shortMonthName
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ScoreScale
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmItemId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.WorkInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMarked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardIndicator
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ContextMenuBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MaskedArt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SfwCover
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ThumbnailSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.itemLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.keptImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.mediaCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberWorkText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceImageModel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lists_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_episodes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_heard
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_month
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_not_started
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_tracks
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_card_watched
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_edit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_progress_of
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.work_source_count
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** The most a larger font grows the covers and the Continue cards. */
private const val MAX_FONT_GROWTH = 1.5f

/** How much a larger font grows a card, so its words keep their room. */
@Composable
@ReadOnlyComposable
internal fun fontGrowth(): Float = LocalDensity.current.fontScale.coerceIn(1f, MAX_FONT_GROWTH)

/** The space between two cards of the collection, in the grid and in the Continue row. */
@Composable
@ReadOnlyComposable
internal fun cardGap(): Dp = if (LocalShell.current.window.atLeastMedium) Spacing.lg else Spacing.md

/**
 * The columns that [works] gives Library's works in a pane, which is the grid and the [margins] at its sides. A font [growth] times the usual one counts as a pane that much narrower.
 * It goes by the width the grid is given, which the filter editor's pane takes from when it opens beside it.
 */
private data class WorkCells(val works: FeedDensity, val growth: Float, val margins: Dp, val compact: Boolean) : GridCells {
    override fun Density.calculateCrossAxisCellSizes(availableSize: Int, spacing: Int): List<Int> {
        val pane = ((availableSize.toDp() + margins) / growth).value.roundToInt()
        val count = LayoutScreen.LIBRARY.columnsFor(works, pane, compact)
        // why: a pane being closed gets no width at all, and a cell cannot be narrower than nothing
        val room = (availableSize - spacing * (count - 1)).coerceAtLeast(0)
        return List(count) { i -> room / count + if (i < room % count) 1 else 0 }
    }
}

/** What a pane [width] wide counts as for the columns of [WorkGrid], as its cells count it: a larger font grows the covers, so the pane takes as many of them as a narrower one does. */
@Composable
@ReadOnlyComposable
internal fun worksWidth(width: Dp): Dp = (width / fontGrowth()).value.roundToInt().dp

/** The saved works in the layout [density] picks (docs/ui.md): posters, two across a phone and as many as fit elsewhere, or rows. Its cards and rows bring the space under them. */
@Composable
internal fun WorkGrid(density: FeedDensity, state: LazyGridState, content: LazyGridScope.() -> Unit) {
    val margin = LocalGridMargin.current
    LazyVerticalGrid(
        WorkCells(density, fontGrowth(), margin * 2, LocalCompactWindow.current),
        Modifier.fillMaxSize(),
        state,
        contentPadding = PaddingValues(start = margin, end = margin, top = Spacing.sm, bottom = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(cardGap()),
        content = content,
    )
}

/** How far a saved work is, as its card tells it. */
internal sealed interface WorkProgress {
    /** 0..1 of the work done, which the card draws a bar for while begun; null where that has no length. */
    val fraction: Float?

    data object Finished : WorkProgress {
        override val fraction: Float get() = 1f
    }

    /** [done] of [total] entries. */
    data class Entries(val done: Int, val total: Int) : WorkProgress {
        override val fraction: Float? get() = if (done > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
    }

    /** The one entry of the work, part way. */
    data class Part(override val fraction: Float) : WorkProgress

    /** [done] entries of a work whose length its source does not tell. */
    data class Count(val done: Int) : WorkProgress {
        override val fraction: Float? get() = null
    }

    /** No count to show, nothing being finished yet or the counts lagging behind unread entries: the status on the cover alone says where the work is. */
    data object None : WorkProgress {
        override val fraction: Float? get() = null
    }
}

/** This work's [WorkProgress]; [last] is the entry opened last, which tells how far a work of one entry is. */
internal fun TrackedWork.cardProgress(last: HistoryEntry?): WorkProgress {
    val entries = total?.takeIf { it > 0 }
    val part = last?.takeIf { entries == 1 && !it.finished }?.progress?.fraction?.takeIf { it > 0f }
    return when {
        part != null -> WorkProgress.Part(part)

        entries == 1 && progress > 0 -> WorkProgress.Finished

        // why: a work put in Completed by hand has no finished entry in history, and "0 of 12" would deny what the user said
        status == TrackStatus.COMPLETED && progress == 0 -> WorkProgress.Finished

        progress == 0 && (status == TrackStatus.PLANNED || entries == null) -> WorkProgress.None

        entries != null -> WorkProgress.Entries(progress, entries)

        else -> WorkProgress.Count(progress)
    }
}

/**
 * The line under the title of [work], which says what its cover does not: how far a work begun is, how much a completed one holds and when it ended, and
 * for the rest the word of their list, [label], before how far they got.
 */
@Composable
private fun cardWords(work: TrackedWork, status: TrackStatus, progress: WorkProgress, label: String): String = when (status) {
    TrackStatus.COMPLETED -> completedWords(work).ifEmpty { label }

    TrackStatus.PLANNED, TrackStatus.PAUSED, TrackStatus.DROPPED ->
        if (progress == WorkProgress.Finished || (work.progress == 0 && progress !is WorkProgress.Part)) label else "$label · ${progressWords(work, progress)}"

    TrackStatus.CURRENT, TrackStatus.REPEATING -> if (progress == WorkProgress.Finished) label else progressWords(work, progress)
}

/** "24 episodes · Mar 2026", as much of it as is known; a work of one entry has nothing to count. */
@Composable
private fun completedWords(work: TrackedWork): String {
    val entries = work.total?.takeIf { it > 0 } ?: work.progress
    val count = if (entries < 2) {
        null
    } else {
        val words = when (work.type) {
            ContentType.VIDEO, ContentType.LIVE, ContentType.PODCAST -> Res.plurals.tracking_card_episodes
            ContentType.COMIC, ContentType.BOOK, ContentType.AUDIOBOOK -> Res.plurals.tracking_card_chapters
            ContentType.MUSIC -> Res.plurals.tracking_card_tracks
        }
        pluralStringResource(words, entries, entries)
    }
    val date = work.finishedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val month = date?.let { stringResource(Res.string.tracking_card_month, shortMonthName(it.month), it.year.toString()) }
    return listOfNotNull(count, month).joinToString(" · ")
}

/** The words of how far [progress] is into [work]. */
@Composable
private fun progressWords(work: TrackedWork, progress: WorkProgress): String = when (progress) {
    WorkProgress.Finished, WorkProgress.None -> stringResource(Res.string.tracking_card_not_started)

    is WorkProgress.Entries -> stringResource(Res.string.tracking_progress_of, progress.done, progress.total)

    is WorkProgress.Part -> "${(progress.fraction * 100).roundToInt().coerceIn(1, 99)}%"

    is WorkProgress.Count -> {
        val words = when (work.type) {
            ContentType.COMIC, ContentType.BOOK -> Res.plurals.tracking_card_read
            ContentType.PODCAST, ContentType.MUSIC, ContentType.AUDIOBOOK -> Res.plurals.tracking_card_heard
            else -> Res.plurals.tracking_card_watched
        }
        pluralStringResource(words, progress.done, progress.done)
    }
}

/** The work's poster in the shape every series has unless told another ([aspect]), or the user's own cover ([custom]); [blurred] by the content gate, it says only that it is adult. */
@Composable
internal fun WorkPoster(w: TrackedWork, custom: KeptImage?, blurred: Boolean, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.medium, aspect: CardShape = CardShape.PORTRAIT, overlay: @Composable BoxScope.() -> Unit = {}) {
    val context = LocalPlatformContext.current
    Box(modifier.aspectRatio(aspect.aspect).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        (custom?.let { keptImageModel(context, it) } ?: w.poster?.let { sourceImageModel(context, it, w.source) })?.let { if (blurred) MaskedArt(it, Modifier.fillMaxSize().mediaCorrection()) else AsyncImage(it, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop) }
        if (blurred) SfwCover()
        overlay()
    }
}

/** The title of [work] as its card writes it. A film goes by the video it is, so it shares its translation with every other place that lists the video. */
@Composable
internal fun rememberSavedText(work: TrackedWork, info: WorkInfo, blurred: Boolean): CardText {
    val item = work.filmItemId
    return rememberWorkText(work.source, item ?: work.seriesId, work.title, info, visible = !blurred, kind = if (item == null) TextVariantKind.SERIES else TextVariantKind.ITEM)
}

/** What the card of a film does: opens its page, and its library editor, which a series has on its page alone. */
internal class FilmCardEvents(val onOpen: () -> Unit, val onEdit: () -> Unit)

/** What the card and the row of [work] draw: its title [name], its [status] and how far it is ([progress]), the [words] under the title, how many sources it has ([count]) and the button of its [menu]. */
private class WorkFace(
    val work: TrackedWork,
    val listType: ContentType?,
    val status: TrackStatus,
    val progress: WorkProgress,
    val scale: ScoreScale,
    val custom: KeptImage?,
    val blurred: Boolean,
    val shape: CardShape,
    val name: CardText,
    val words: String,
    val count: String?,
    val menu: @Composable (Modifier) -> Unit,
) {
    val title: String get() = if (blurred) name.title.masked() else name.title
}

/**
 * A saved work in the grid (docs/ui.md): its cover with the score and one signal of its status, its title, and a line with what the cover does not say and, for a work of several, its number of [sources]; in a [list] it is
 * a row, which says the same in words. A tap opens the work;
 * the menu, also on a right click, moves it to another status and picks its lists ([onLists]). [last] is the entry opened last. Its cover is a poster, as those of the grid are, unless [shape] says otherwise.
 * Its status words are those of a list of [listType], null being a mixed one. For a film, [film] says what its tap and its editor do.
 * [info] is what the history of translations keeps of the work.
 */
@Composable
internal fun TrackedCard(w: TrackedWork, listType: ContentType?, last: HistoryEntry?, scale: ScoreScale, custom: KeptImage?, blurred: Boolean, onLists: () -> Unit, shape: CardShape = CardShape.PORTRAIT, sources: Int = 1, film: FilmCardEvents? = null, list: Boolean = false, info: WorkInfo = WorkInfo(w.type, w.poster, w.url.ifEmpty { null }), onStatus: (TrackStatus) -> Unit) {
    val nav = LocalShell.current.nav
    var menu by remember { mutableStateOf(false) }
    val more = stringResource(CoreRes.string.common_more_options)
    val name = rememberSavedText(w, info, blurred)
    val label = if (blurred) stringResource(CoreRes.string.sfw_blurred) else name.title
    val byAi = stringResource(CoreRes.string.ai_text_done).takeIf { name.translated }
    val progress = w.cardProgress(last)
    val status = w.coverStatus(progress)
    val statusLabel = trackStatusLabel(status, listType)
    val words = cardWords(w, status, progress, statusLabel)
    val count = if (sources > 1) pluralStringResource(CoreRes.plurals.work_source_count, sources, sources) else null
    val state = listOfNotNull(statusLabel.takeUnless { words.startsWith(it) }, words, count, byAi).joinToString()
    val interaction = remember { MutableInteractionSource() }
    val statuses: @Composable ColumnScope.(() -> Unit) -> Unit = { close ->
        TrackStatus.entries.forEach { s ->
            DropdownMenuItem(
                { Text(trackStatusLabel(s, listType)) },
                {
                    close()
                    onStatus(s)
                },
                leadingIcon = { Icon(s.icon, null) },
                trailingIcon = { if (s == w.status) Icon(Icons.Default.Check, null) },
            )
        }
        HorizontalDivider()
        OverflowItem(stringResource(Res.string.lists_add), AddToListIcon) {
            close()
            onLists()
        }
        if (film != null) {
            OverflowItem(stringResource(Res.string.tracking_edit), Icons.Outlined.Edit) {
                close()
                film.onEdit()
            }
        }
    }
    val face = WorkFace(w, listType, status, progress, scale, custom, blurred, shape, name, words, count) { m ->
        IconAction(Icons.Default.MoreVert, more, { menu = true }, m, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        DropdownMenu(menu, { menu = false }) { statuses { menu = false } }
    }
    ContextMenuBox(statuses, Modifier.padding(bottom = if (list) Spacing.sm else Spacing.lg)) { right ->
        // why: the card has no clip, which would cut the menu button's target; its state layer is a node of its own
        Box(
            right.testTag(if (list) "tracked-row" else "tracked-card").clickable(interaction, null) { if (film == null) nav.openSeries(w.route()) else film.onOpen() }.semantics(mergeDescendants = true) {
                contentDescription = label
                stateDescription = state
            },
        ) {
            if (list) WorkRow(face) else WorkCover(face)
            // why: a card's pressed state reaches past its cover and words, while a row has a surface of its own to fill
            Box(Modifier.matchParentSize().spread(if (list) 0.dp else 6.dp).clip(MaterialTheme.shapes.large).indication(interaction, LocalIndication.current))
        }
    }
}

/** The work of [face] as a card of the grid: its cover over its title and its line. */
@Composable
private fun WorkCover(face: WorkFace) = Column {
    val scale = face.scale
    WorkPoster(face.work, face.custom, face.blurred, Modifier.fillMaxWidth(), aspect = face.shape) {
        face.work.score?.let { ScoreBadge(scoreText(it, scale), scale.hasStar, Modifier.align(Alignment.TopEnd)) }
        CoverStatus(face.work, face.progress, face.listType)
    }
    Row(Modifier.padding(top = Spacing.sm)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(face.title, Modifier.sfwBlur(face.blurred), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // why: a narrow cover leaves no room for both on one line, and the count then goes whole to the next
            val line = if (face.count == null) face.words else "${face.words} · ${face.count.replace(' ', '\u00A0')}"
            AiMarked(face.name.translated) { Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (face.count == null) 2 else 3, overflow = TextOverflow.Ellipsis) }
        }
        // why: the 48dp target is centred 12dp inside the card, so it ends in the gap and never covers the next card
        Box(Modifier.size(width = 24.dp, height = 20.dp), contentAlignment = Alignment.Center) { face.menu(Modifier.requiredSize(48.dp)) }
    }
}

/** The width of the cover that leads a row. */
private val ROW_COVER = 56.dp

/** The work of [face] as a row of the list: a small cover, then its title and score over a line of words and, while it is being gone through, how far it is. */
@Composable
private fun WorkRow(face: WorkFace) {
    val scheme = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    val label = trackStatusLabel(face.status, face.listType)
    // why: a list of one type says which in its title and in its words, so only a mixed one names it on each row
    val media = if (face.listType == null) stringResource(face.work.family.itemLabel) else null
    val line = listOfNotNull(media, label.takeUnless { face.words.startsWith(it) }, face.words, face.count).joinToString(" · ")
    Row(Modifier.fillMaxWidth().contrastOutline(shape).background(scheme.surfaceContainer, shape).padding(start = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        WorkPoster(face.work, face.custom, face.blurred, Modifier.width(ROW_COVER), aspect = face.shape)
        Column(Modifier.weight(1f).padding(start = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(face.title, Modifier.weight(1f).sfwBlur(face.blurred), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                face.work.score?.let { RowScore(scoreText(it, face.scale), face.scale.hasStar) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Icon(face.status.icon, null, Modifier.size(16.dp), tint = face.status.tint)
                AiMarked(face.name.translated) { Text(line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
            coverFraction(face.status, face.progress)?.let { CardIndicator(it, Modifier.fillMaxWidth().padding(top = Spacing.xs)) }
        }
        Box { face.menu(Modifier.size(48.dp)) }
    }
}

/** The colour of this status where its icon stands beside words and not on a cover. */
private val TrackStatus.tint: Color
    @Composable @ReadOnlyComposable
    get() = when (this) {
        TrackStatus.CURRENT, TrackStatus.REPEATING, TrackStatus.COMPLETED -> MaterialTheme.colorScheme.primary
        TrackStatus.PLANNED, TrackStatus.PAUSED -> MaterialTheme.colorScheme.onSurfaceVariant
        TrackStatus.DROPPED -> MaterialTheme.colorScheme.error
    }

/** Whether a score of this scale is a number, which a star tells apart from the other numbers; stars and faces tell it themselves. */
private val ScoreScale.hasStar: Boolean get() = this != ScoreScale.STARS_5 && this != ScoreScale.FACES_3

@Composable
private fun RowScore(text: String, star: Boolean) = Row(verticalAlignment = Alignment.CenterVertically) {
    if (star) Icon(Icons.Default.Star, null, Modifier.size(16.dp))
    Text(text, style = MaterialTheme.typography.labelLarge)
}

/** Draws what follows [by] larger on every side than the place it takes. */
private fun Modifier.spread(by: Dp): Modifier = layout { measurable, constraints ->
    val over = by.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth + 2 * over, constraints.maxHeight + 2 * over))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-over, -over) }
}

@Composable
private fun ScoreBadge(text: String, star: Boolean, modifier: Modifier) = BadgeBox(modifier.padding(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (star) Icon(Icons.Default.Star, null, Modifier.size(12.dp), tint = OnScrim)
        BadgeText(text)
    }
}

/** Measures like [TrackedCard], also in a [list]; keep in step when it changes. */
@Composable
internal fun TrackedCardSkeleton(list: Boolean = false) = if (list) RowSkeleton() else CoverSkeleton()

@Composable
private fun RowSkeleton() = Row(Modifier.padding(bottom = Spacing.sm).fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large).padding(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
    ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.width(ROW_COVER), CardShape.PORTRAIT.aspect)
    Column(Modifier.weight(1f).padding(start = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SkeletonLines(MaterialTheme.typography.titleMedium, Modifier, 0.6f)
        SkeletonLines(MaterialTheme.typography.bodyMedium, Modifier, 0.4f)
    }
}

@Composable
private fun CoverSkeleton() = Column(Modifier.padding(bottom = Spacing.lg)) {
    ThumbnailSkeleton(MaterialTheme.shapes.medium, Modifier.fillMaxWidth(), CardShape.PORTRAIT.aspect)
    SkeletonLines(MaterialTheme.typography.titleSmall, Modifier.padding(top = Spacing.sm), 0.8f)
    SkeletonLines(MaterialTheme.typography.bodySmall, Modifier.padding(top = 2.dp), 0.5f)
}
