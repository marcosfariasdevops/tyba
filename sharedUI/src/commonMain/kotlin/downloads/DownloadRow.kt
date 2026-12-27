package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toSize
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.DownloadStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.SeriesDownloads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.downloadKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.rowActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.seriesInfo
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AiMarked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaItemUi
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonLines
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ThumbnailSkeleton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.contrastOutline
import io.gitlab.marcosfariasdev.tyba.sharedui.core.creatorLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.onSecondaryClick
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberBranded
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberCardText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberThumbnailCandidates
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberVisibility
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberWorkText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.titleRes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_again
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_cancel_count
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_delete_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pause
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pause_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_pin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_resume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_resume_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_retry
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_unpin
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_text_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.detail_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_show
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the rows of Downloads share: the width decides whether one has room for a [labelled] state and a bar of its own beside its text; [selected] is the series whose page is open beside the list. */
internal class RowLayout(val labelled: Boolean, val selected: String? = null)

/** From this width a row names its state beside the text and gives its bar a place of its own. */
private val LABELLED_ROW = 640.dp

/** The [RowLayout] of rows [width] wide; a larger font needs the more room. */
@Composable
internal fun rowLayout(width: Dp, selected: String? = null): RowLayout = RowLayout(width / LocalDensity.current.fontScale > LABELLED_ROW, selected)

/** The row of [shown]: a series, whose tap goes to [onOpen], or one item, which a tap plays once it is done. */
@Composable
internal fun DownloadRow(shown: ShownDownload, items: Map<String, MediaItemUi>, layout: RowLayout, events: DownloadsEvents, onPlay: (PlayItem) -> Unit, onOpen: (SeriesDownloads) -> Unit, modifier: Modifier = Modifier) = when (shown) {
    is ShownDownload.Item -> ItemDownloadRow(shown.entry, items[shown.entry.key], layout, events.row, onPlay, modifier)
    is ShownDownload.Series -> SeriesDownloadRow(shown.series, items, layout, events, onPlay, onOpen, modifier)
}

/** One download that is in no series; in the page of its series ([inSeries]) it says which entry it is and not whose, and is blurred with it ([seriesBlurred]). */
@Composable
internal fun ItemDownloadRow(e: DownloadEntry, shown: MediaItemUi?, layout: RowLayout, events: RowEvents, onPlay: (PlayItem) -> Unit, modifier: Modifier = Modifier, inSeries: Boolean = false, seriesBlurred: Boolean = false) {
    val ui = remember(e, shown) { shown ?: MediaItemUi(e.toPlayItem()) }
    val item = ui.item
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = seriesBlurred || visibility == ContentVisibility.BLUR
    val done = e.status == DownloadStatus.DONE
    val who = if (inSeries) e.entry?.let { entryLabel(Terms.of(e.type), it.section, it.number) } else creatorLine(item)
    val play = playAction(e.type.readable) { onPlay(item) }
    val text = rememberCardText(item, rememberBranded(item).title)
    RowCard(
        cover = { RowCover(rememberThumbnailCandidates(item), e.type, item.cardShape, e.source, blurred, ui.pinnedThumbnail) },
        title = text.title,
        translated = text.translated,
        meta = itemMeta(e, who.takeUnless { blurred }, layout.labelled),
        state = rowState(listOf(e)),
        progress = RowProgress.of(e),
        layout = layout,
        blurred = blurred,
        primary = if (done) play else rowActions(e).primary?.let { rowAction(it, e, events) },
        onClick = play.takeIf { done },
        menu = { open, close -> ItemDownloadMenu(e, item, events, open, close, blurred) },
        modifier = modifier,
    )
}

/** How the gate shows a series: blurred as soon as one of its rows is, as a source may rate only some of them. */
@Composable
internal fun rememberVisibility(s: SeriesDownloads): ContentVisibility {
    val gate = LocalContentGate.current
    return remember(s, gate) {
        val rows = s.rows.map { gate.visibility(it) }
        when {
            ContentVisibility.BLUR in rows -> ContentVisibility.BLUR
            ContentVisibility.SHOW in rows -> ContentVisibility.SHOW
            else -> ContentVisibility.HIDE
        }
    }
}

/** A title that reads as dots while it is [blurred]. */
@Composable
internal fun GatedTitle(title: String, blurred: Boolean, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 2) {
    val label = stringResource(CoreRes.string.sfw_blurred)
    Text(
        if (blurred) title.masked() else title,
        modifier.sfwBlur(blurred).then(if (blurred) Modifier.semantics { contentDescription = label } else Modifier),
        style = style,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The downloads of a series as one row: how many are there, what is still going on, and one button for all of them, which plays the first one left to see once nothing is. */
@Composable
private fun SeriesDownloadRow(s: SeriesDownloads, items: Map<String, MediaItemUi>, layout: RowLayout, events: DownloadsEvents, onPlay: (PlayItem) -> Unit, onOpen: (SeriesDownloads) -> Unit, modifier: Modifier) {
    val first = s.rows.first()
    val item = remember(first) { first.toPlayItem() }
    val visibility = rememberVisibility(s)
    if (visibility == ContentVisibility.HIDE) return
    val alone = s.rows.singleOrNull()
    val state = rowState(s.rows)
    val next = remember(s, items) { s.next { items[it.key]?.status?.watched == true } }
    val play = next?.let { e -> playAction(s.type.readable) { onPlay(e.toPlayItem()) } }
    val open = ItemAction(stringResource(CoreRes.string.entries_show, stringResource(Terms.of(s.type).entry.titleRes())), Icons.AutoMirrored.Filled.List) { onOpen(s) }
    val name = rememberWorkText(s.source, first.entry?.seriesId, s.title, item.seriesInfo(s.cover), visible = visibility == ContentVisibility.SHOW)
    RowCard(
        cover = { RowCover(listOfNotNull(s.cover), s.type, cardShape(s.type, ItemKind.SERIES), s.source, visibility == ContentVisibility.BLUR) },
        title = name.title,
        translated = name.translated,
        meta = if (alone == null) seriesMeta(s, state, layout.labelled) else itemMeta(alone, alone.entry?.let { entryLabel(Terms.of(s.type), it.section, it.number) }, layout.labelled),
        state = state,
        progress = if (alone == null) s.arrived?.let { RowProgress(it) } else RowProgress.of(alone),
        layout = layout,
        blurred = visibility == ContentVisibility.BLUR,
        primary = if (alone == null) bulkRowAction(s.rows, events.series) ?: play else rowActions(alone).primary?.let { rowAction(it, alone, events.row) } ?: play,
        onClick = open,
        menu = { expanded, close ->
            if (alone == null) {
                DropdownMenu(expanded, close) { SeriesMenu(s, play.takeIf { bulkAction(s.rows) != null }, open, events, onOpen, close) }
            } else {
                ItemDownloadMenu(alone, item, events.row, expanded, close)
            }
        },
        modifier = modifier,
        selected = s.key == layout.selected,
    )
}

/** What to play of a series: its first done entry that is not [watched], else the first done one; null when none is done. */
internal fun SeriesDownloads.next(watched: (DownloadEntry) -> Boolean): DownloadEntry? {
    val done = rows.filter { it.status == DownloadStatus.DONE }
    return done.firstOrNull { !watched(it) } ?: done.firstOrNull()
}

private val DownloadEntry.key: String get() = downloadKey(source, itemId)

@Composable
private fun playAction(readable: Boolean, onClick: () -> Unit) = if (readable) {
    ItemAction(stringResource(CoreRes.string.detail_read), Icons.AutoMirrored.Outlined.MenuBook, onClick = onClick)
} else {
    ItemAction(stringResource(CoreRes.string.player_play), Icons.Outlined.PlayArrow, onClick = onClick)
}

/** The one button for all of [rows] ([bulkAction]); null when nothing is left to do. */
@Composable
internal fun bulkRowAction(rows: List<DownloadEntry>, events: SeriesEvents): ItemAction? = when (bulkAction(rows)) {
    DownloadAction.PAUSE -> ItemAction(stringResource(Res.string.downloads_pause_all), Icons.Default.Pause) { events.onPauseAll(rows.filter { it.running }) }
    DownloadAction.RESUME -> ItemAction(stringResource(Res.string.downloads_resume_all), Icons.Default.Download) { events.onResumeAll(rows) }
    else -> null
}

/** What [a] is called on a row and does to [e]. */
@Composable
internal fun rowAction(a: DownloadAction, e: DownloadEntry, events: RowEvents): ItemAction {
    val resume = { events.onResume(e) }
    return when (a) {
        DownloadAction.PAUSE -> ItemAction(stringResource(Res.string.downloads_pause), Icons.Default.Pause) { events.onPause(e) }
        DownloadAction.RESUME -> ItemAction(stringResource(Res.string.downloads_resume), Icons.Default.Download, onClick = resume)
        DownloadAction.RETRY -> ItemAction(stringResource(Res.string.downloads_retry), Icons.Default.Refresh, onClick = resume)
        DownloadAction.DOWNLOAD_AGAIN -> ItemAction(stringResource(Res.string.downloads_again), Icons.Default.Refresh, onClick = resume)
        DownloadAction.CANCEL -> ItemAction(stringResource(CoreRes.string.common_cancel), Icons.Default.Close) { events.onCancel(e) }
        DownloadAction.DELETE -> ItemAction(stringResource(CoreRes.string.common_delete), Icons.Default.Delete) { events.onAskDelete(e) }
        DownloadAction.PIN -> ItemAction(stringResource(Res.string.downloads_pin), Icons.Default.PushPin) { events.onPin(e, true) }
        DownloadAction.UNPIN -> ItemAction(stringResource(Res.string.downloads_unpin), Icons.Outlined.PushPin) { events.onPin(e, false) }
    }
}

@Composable
private fun ItemDownloadMenu(e: DownloadEntry, item: PlayItem, events: RowEvents, open: Boolean, onDismiss: () -> Unit, blurred: Boolean = false) {
    // why: queueing needs the file
    ItemMenu(open, onDismiss, item, events.menu, rowActions(e).menu.map { rowAction(it, e, events) }, queueActions = e.status == DownloadStatus.DONE, blurred = blurred)
}

/** The menu of a series' row; [play] is there while the row's button does something else. */
@Composable
private fun SeriesMenu(s: SeriesDownloads, play: ItemAction?, open: ItemAction, events: DownloadsEvents, onOpen: (SeriesDownloads) -> Unit, close: () -> Unit) {
    val nav = LocalShell.current.nav
    for (a in listOfNotNull(play, open)) {
        OverflowItem(a.label, a.icon) {
            close()
            a.onClick()
        }
    }
    OverflowItem(stringResource(CoreRes.string.series_open), Icons.AutoMirrored.Filled.OpenInNew) {
        close()
        nav.openSeries(s.route())
    }
    if (s.active > 0) {
        OverflowItem(pluralStringResource(Res.plurals.downloads_cancel_count, s.active, s.active), Icons.Default.Close) {
            close()
            events.series.onCancelAll(s.rows.filter { it.inProgress })
        }
    }
    OverflowItem(stringResource(Res.string.downloads_delete_all), Icons.Default.Delete) {
        close()
        // why: the question is about the open series, so it opens first and says which one goes
        onOpen(s)
        events.series.onAskAll()
    }
}

/** How far a row's bar is; null [fraction] is a download whose size is not known. */
private class RowProgress(val fraction: Float?) {
    companion object {
        fun of(e: DownloadEntry): RowProgress? = when (e.status) {
            DownloadStatus.RUNNING -> RowProgress(e.fraction)
            DownloadStatus.PAUSED -> e.fraction?.let { RowProgress(it) }
            else -> null
        }
    }
}

private val COVER = 64.dp
private val BAR = 140.dp
private val LABEL = 100.dp

/** The card every row of Downloads is: a [cover], a [title] over its [meta], how far it is, its [state], one button and the menu, which a long press and a right click open too. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RowCard(
    cover: @Composable () -> Unit,
    title: String,
    meta: RowMeta,
    state: RowState,
    progress: RowProgress?,
    layout: RowLayout,
    blurred: Boolean,
    primary: ItemAction?,
    onClick: ItemAction?,
    menu: @Composable (open: Boolean, onDismiss: () -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    /** AI translated the [title]. */
    translated: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val shape = MaterialTheme.shapes.large
    val label = stringResource(state.label)
    val byAi = stringResource(CoreRes.string.ai_text_done).takeIf { translated }
    val more = stringResource(CoreRes.string.common_more)
    var open by remember { mutableStateOf(false) }
    // why: kept once the menu closes, which fades out where it stood
    var anchor by remember { mutableStateOf(IntRect.Zero) }
    val places = remember { RowPlaces() }
    val openAt = { at: IntRect ->
        anchor = at
        open = true
    }
    val quiet = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    val tone = when {
        state.problem -> colors.error
        state == RowState.DOWNLOADING && !selected -> colors.primary
        else -> quiet
    }
    // why: a row that nothing plays yet still opens its menu on a long press
    val press = if (onClick != null) {
        Modifier.combinedClickable(onClickLabel = onClick.label, onLongClickLabel = more, onLongClick = { openAt(places.press) }, role = Role.Button, onClick = onClick.onClick)
    } else {
        Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { openAt(it.point()) }) }
    }
    Surface(modifier.fillMaxWidth().contrastOutline(shape), shape, if (selected) colors.secondaryContainer else colors.surfaceContainer, contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface) {
        Box(
            Modifier.onPlaced { places.row = it }.onSecondaryClick { openAt(it.point()) }.track(places).then(press).testTag("download-row").semantics(mergeDescendants = true) {
                stateDescription = listOfNotNull(label, byAi).joinToString(", ")
                if (selected) this.selected = true
            },
        ) {
            Row(Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(start = Spacing.md, top = Spacing.sm, end = Spacing.xs, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(COVER)) { cover() }
                Column(Modifier.weight(1f).padding(horizontal = Spacing.md)) {
                    GatedTitle(title, blurred, type.titleSmall)
                    val line = buildAnnotatedString {
                        meta.problem?.let { withStyle(SpanStyle(colors.error)) { append(it) } }
                        if (meta.problem != null && meta.facts.isNotEmpty()) append(" · ")
                        append(meta.facts)
                    }
                    if (line.isNotEmpty()) Box(Modifier.padding(top = 2.dp)) { AiMarked(translated) { Text(line, style = type.bodySmall, color = quiet, maxLines = 2, overflow = TextOverflow.Ellipsis) } }
                    if (progress != null && !layout.labelled) RowBar(progress, Modifier.padding(top = Spacing.sm).fillMaxWidth())
                }
                if (layout.labelled) {
                    if (progress != null) RowBar(progress, Modifier.padding(end = 20.dp).width(BAR))
                    // why: the row's state description says it already
                    Text(label, Modifier.width(LABEL * LocalDensity.current.fontScale).clearAndSetSemantics {}, style = type.labelMedium, color = tone, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                primary?.let { IconAction(it.icon, it.label, it.onClick, enabled = it.enabled) }
                IconAction(Icons.Default.MoreVert, more, { openAt(places.menuButton()) }, Modifier.onPlaced { places.button = it }, tint = quiet)
            }
            // why: the anchor is the button, or the point pressed, so the popup opens there instead of under the whole row; both are measured from the left in any layout direction
            Box(Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset { anchor.topLeft }.size(with(LocalDensity.current) { anchor.size.toSize().toDpSize() })) { menu(open) { open = false } }
        }
    }
}

/** Where a row's menu can open, within the row: at the last [press], for a long press, or at its menu button. */
private class RowPlaces {
    var press = IntRect.Zero
    var row: LayoutCoordinates? = null
    var button: LayoutCoordinates? = null

    fun menuButton(): IntRect = button?.let { row?.localBoundingBoxOf(it) }?.roundToIntRect() ?: IntRect.Zero
}

private fun Offset.point() = IntRect(round(), IntSize.Zero)

private fun Modifier.track(places: RowPlaces): Modifier = pointerInput(places) {
    awaitEachGesture { places.press = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position.point() }
}

/** A row's cover as tall as every other: a portrait one whole, anything else cut to a square. */
@Composable
private fun RowCover(candidates: List<String>, type: ContentType, shape: CardShape, source: String, blurred: Boolean, pinned: KeptImage? = null) = Thumbnail(
    candidates,
    type,
    Modifier.height(COVER),
    shape = MaterialTheme.shapes.small,
    aspect = if (shape == CardShape.PORTRAIT) shape.aspect else CardShape.SQUARE.aspect,
    itemSource = source,
    decorative = true,
    pinned = pinned,
    blurred = blurred,
    typeBadge = false,
)

@Composable
private fun RowBar(progress: RowProgress, modifier: Modifier) {
    val f = progress.fraction
    if (f == null) {
        LinearProgressIndicator(modifier.height(4.dp))
    } else {
        LinearProgressIndicator({ f }, modifier.fillMaxWidth().height(4.dp), trackColor = MaterialTheme.colorScheme.surfaceContainerHighest, gapSize = 0.dp, drawStopIndicator = {})
    }
}

/** Measures like a [DownloadRow]; keep in step when it changes. */
@Composable
internal fun DownloadRowSkeleton(modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().heightIn(min = 80.dp).background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large).padding(horizontal = Spacing.md, vertical = Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
) {
    ThumbnailSkeleton(Modifier.width(COVER), MaterialTheme.shapes.small, CardShape.SQUARE.aspect)
    Column(Modifier.weight(1f).padding(start = Spacing.md)) {
        SkeletonLines(MaterialTheme.typography.titleSmall, Modifier, 0.5f)
        SkeletonLines(MaterialTheme.typography.bodySmall, Modifier.padding(top = 2.dp), 0.3f)
    }
}
