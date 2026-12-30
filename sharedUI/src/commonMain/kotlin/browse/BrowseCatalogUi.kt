package io.gitlab.marcosfariasdev.tyba.sharedui.browse

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BROWSE_TYPE_ORDER
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.CatalogState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.FeedState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.ShelfPin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.BrowseSource
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.parseSourceKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.DragGrip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ExtensionIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.HorizontalScrollFrame
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemStatuses
import io.gitlab.marcosfariasdev.tyba.sharedui.core.JustifiedCell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalContentGate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalExtensionTexts
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ReorderableItems
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowReorder
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonCard
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.atLeastMedium
import io.gitlab.marcosfariasdev.tyba.sharedui.core.count
import io.gitlab.marcosfariasdev.tyba.sharedui.core.gridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import io.gitlab.marcosfariasdev.tyba.sharedui.core.icon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.lastCardShapePref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.majorityCardShape
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.sharedui.core.withoutHiddenSourced
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.MoreMediaMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_home_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage_collapse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage_empty
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage_expand
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_manage_pinned
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_more_sections_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_open_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_see_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_audiobook
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_book
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_comic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_live
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_podcast
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.browse_type_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_explore_hidden
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.explore_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_done
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_move_down
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_move_up
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_empty_age
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gate_empty_sfw
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the catalog gives the screens: its [state], the first page of a pin's section ([shelf]) and the two edits of the pinned shelves. Tests build one without a library. */
internal class CatalogView(
    val state: CatalogState,
    val shelf: (ShelfPin) -> StateFlow<FeedState>,
    val toggle: (ShelfPin) -> Unit,
    val move: (ShelfPin, Int) -> Unit,
    val labels: Map<ShelfPin, ShelfLabel> = emptyMap(),
    val provisional: Boolean = false,
    val retrySource: (String) -> Unit = {},
    val retryShelf: (ShelfPin) -> Unit = {},
) {
    /** Whether there are shelves to manage: not while the catalog loads, with Explore feeds hidden, or without a source that offers any. */
    val shelvesCanChange: Boolean get() = !provisional && !state.hidden && state.types.isNotEmpty()
}

// why: the edits run on the session scope, so a pin made as a page closes still lands; while loading the view is provisional (no edits).
@Composable
internal fun rememberCatalogView(session: BrowseViewModel, feedable: List<BrowseSource>): CatalogView {
    DisposableEffect(feedable) {
        session.catalog.show(feedable)
        onDispose {}
    }
    val ui = session.uiState.collectAsStateWithLifecycle().value
    val pins = ui.pins
    val labelList = ui.labels
    val hidden = ui.hideFeeds
    val labels = remember(labelList) { labelList.associateBy { it.pin } }
    val state = session.catalog.state.collectAsStateWithLifecycle().value
    return remember(state, feedable, pins, labelList, hidden) {
        if (state == null) {
            CatalogView(provisionalCatalog(feedable, pins, labelList, hidden), session.catalog::shelf, {}, { _, _ -> }, labels, provisional = true)
        } else {
            CatalogView(
                state,
                session.catalog::shelf,
                session::togglePin,
                session::movePin,
                labels,
                retrySource = session.catalog::retrySource,
                retryShelf = session.catalog::retryShelf,
            )
        }
    }
}

/** The sources Browse lists as feeds. */
internal fun List<BrowseSource>.feedable(): List<BrowseSource> = filter { Capability.FEED in it.capabilities }

/** What the shelf cards need to be drawn and acted on, the same as a search result's card. */
internal class ShelfEnv(
    val width: Dp,
    val subs: List<Subscription>,
    val names: Map<String, String>,
    val icons: Map<String, ByteArray>,
    val density: FeedDensity,
    /** What a card's item menu does. */
    val menu: ItemMenuEvents,
    /** Plays the card's item. */
    val onOpen: (PlayItem) -> Unit,
    /** The cards' watch status and pinned thumbnails. */
    val statuses: ItemStatuses,
    val onSubscribe: (SubscribeRequest) -> Unit,
    /** The device prefs, for a shelf's last-shape memory when its type is not known. */
    val prefs: PrefStore? = null,
    /** The language tags each source publishes in, by source key. */
    val languages: Map<String, List<String>> = emptyMap(),
)

internal fun typeIcon(t: ContentType): ImageVector = when (t) {
    ContentType.LIVE -> Icons.Default.LiveTv
    ContentType.MUSIC -> Icons.Default.MusicNote
    ContentType.COMIC -> Icons.AutoMirrored.Filled.MenuBook
    ContentType.BOOK -> Icons.Default.AutoStories
    ContentType.AUDIOBOOK -> Icons.Default.Headphones
    ContentType.PODCAST -> Icons.Default.Mic
    ContentType.VIDEO -> Icons.Default.VideoLibrary
}

/** The plural name of a type, as Browse's bar and hints say it. */
@Composable
internal fun browseTypeName(t: ContentType): String = stringResource(
    when (t) {
        ContentType.VIDEO -> Res.string.browse_type_video
        ContentType.LIVE -> Res.string.browse_type_live
        ContentType.MUSIC -> Res.string.browse_type_music
        ContentType.PODCAST -> Res.string.browse_type_podcast
        ContentType.COMIC -> Res.string.browse_type_comic
        ContentType.BOOK -> Res.string.browse_type_book
        ContentType.AUDIOBOOK -> Res.string.browse_type_audiobook
    },
)

/** The sources whose chosen channels Browse shows together, beside the types: their ids with their [names], and the [picked] one. */
@Immutable
internal class JointEntries(val names: Map<String, String> = emptyMap(), val picked: String? = null, val onPick: (String) -> Unit = {})

/**
 * The types the sources offer, as chips, and after them the [joint] entries; only types in [types] are shown. The ones that do not fit wait in the menu of a More
 * chip, and the [picked] one is always in the row.
 */
@Composable
internal fun BrowseTypeBar(types: List<ContentType>, picked: ContentType?, onPick: (ContentType) -> Unit, modifier: Modifier = Modifier, joint: JointEntries = JointEntries()) {
    if (types.isEmpty() && joint.names.isEmpty()) return
    OverflowChipRow(
        listOf(
            ChipSegment(
                types.map { t -> RowChip(t, picked == t) { EntryChip(browseTypeName(t), picked == t) { onPick(t) } } } +
                    joint.names.map { (source, name) -> RowChip(source, joint.picked == source) { EntryChip(name, joint.picked == source) { joint.onPick(source) } } },
                collapseRank = 0,
            ),
        ),
        modifier.padding(top = Spacing.xs),
        more = { hidden ->
            MoreMediaMenu("browse-type-more", hidden.isNotEmpty()) { close ->
                hidden.filterIsInstance<ContentType>().forEach { t ->
                    DropdownMenuItem(
                        { Text(browseTypeName(t)) },
                        {
                            close()
                            onPick(t)
                        },
                        leadingIcon = { Icon(typeIcon(t), null) },
                    )
                }
                joint.names.filterKeys { it in hidden }.forEach { (source, name) ->
                    DropdownMenuItem(
                        { Text(name) },
                        {
                            close()
                            joint.onPick(source)
                        },
                        leadingIcon = { Icon(Icons.Default.Forum, null) },
                    )
                }
            }
        },
    )
}

@Composable
private fun EntryChip(label: String, picked: Boolean, onPick: () -> Unit) = FilterChip(
    picked,
    onPick,
    { Text(label, maxLines = 1, softWrap = false) },
    leadingIcon = if (picked) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
)

/** A shelf's header: the title, the source beside it (a link to its page when [onSource] is given), under it when the line has no room, and [trailing] actions at the end. Without a [source] the title is the link. */
@Composable
internal fun ShelfHeader(title: String?, source: String?, onSource: (() -> Unit)?, trailing: @Composable () -> Unit) {
    val margin = LocalGridMargin.current
    // why: a text button draws its label inside its own padding, so the row ends that much later for the label to sit on the margin
    Row(Modifier.fillMaxWidth().heightIn(min = HEADER_HEIGHT).padding(start = margin, end = (margin - TEXT_BUTTON_INSET).coerceAtLeast(0.dp)), verticalAlignment = Alignment.CenterVertically) {
        FlowRow(Modifier.weight(1f), itemVerticalAlignment = Alignment.CenterVertically) {
            if (title == null) {
                SkeletonBlock(Modifier.size(width = 160.dp, height = 20.dp))
            } else {
                val link = onSource.takeIf { source == null }
                Box(Modifier.headerLink(title, link), contentAlignment = Alignment.CenterStart) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = if (link != null) MaterialTheme.colorScheme.primary else Color.Unspecified)
                }
            }
            if (source != null) {
                Box(Modifier.headerLink(source, onSource).padding(horizontal = Spacing.sm), contentAlignment = Alignment.CenterStart) {
                    Text(source, style = MaterialTheme.typography.labelMedium, color = if (onSource != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        trailing()
    }
}

/** Makes a part of a shelf's header a link to the page of [source] when [onOpen] is given. */
@Composable
private fun Modifier.headerLink(source: String, onOpen: (() -> Unit)?): Modifier = if (onOpen == null) {
    this
} else {
    clip(MaterialTheme.shapes.small)
        .clickable(onClickLabel = stringResource(Res.string.browse_open_source, source), role = Role.Button, onClick = onOpen)
        .sizeIn(minWidth = HEADER_HEIGHT, minHeight = HEADER_HEIGHT)
}

// why: the header's links and buttons are 48dp targets, so a loading header takes the same height
private val HEADER_HEIGHT = 48.dp

/** Material's horizontal padding of a text button. */
private val TEXT_BUTTON_INSET = 12.dp

/** The pin toggle of a section or a source, called [label]: filled and primary while pinned. */
@Composable
internal fun PinButton(pinned: Boolean, label: String, onToggle: () -> Unit) = IconAction(
    if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
    label,
    onToggle,
    tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
)

/** How many rows of a list shelf show before "See all" (per list column). */
internal const val LIST_SHELF_ROWS = 4

/** The space between two cards of a shelf. */
@Composable
@ReadOnlyComposable
internal fun shelfGap(): Dp = if (LocalShell.current.window.atLeastMedium) Spacing.lg else Spacing.md

/** How much a larger font grows a card, so its words keep their room. */
@Composable
@ReadOnlyComposable
internal fun shelfGrowth(): Float = LocalDensity.current.fontScale.coerceIn(1f, 1.5f)

/**
 * The width of a grid shelf's cards in [room], the page between its margins (docs/ui.md). Auto fits as many covers as keep their words readable (eight across an
 * expanded window, three across a phone; [growth] for a larger font), and videos of about 270dp, or on a phone one with the next in sight; a chosen column count makes that many cards fit.
 */
internal fun shelfCardWidth(shape: CardShape, columns: Int?, room: Dp, gap: Dp, compactWindow: Boolean, growth: Float = 1f): Dp {
    if (columns != null) return ((room - gap * (columns - 1)) / columns).coerceIn(MIN_CARD, 480.dp)
    val least = if (shape == CardShape.LANDSCAPE) {
        VIDEO_CARD
    } else if (compactWindow) {
        MIN_CARD
    } else {
        120.dp
    }
    return fitWidth(room, least * growth, gap) ?: (least * growth).coerceAtMost(room.coerceAtLeast(MIN_CARD))
}

/** The width that makes cards of at least [least] fill [room] with [gap] between them; null when fewer than two fit. */
internal fun fitWidth(room: Dp, least: Dp, gap: Dp): Dp? {
    val n = ((room + gap) / (least + gap)).toInt()
    return if (n < 2) null else (room - gap * (n - 1)) / n
}

private val MIN_CARD = 96.dp

// why: four fill an expanded window, and on a phone the next one shows
private val VIDEO_CARD = 260.dp

/** Keeps a row as tall as the tallest of its cards so far ([tallest] holds one value), so the page under a shelf does not move up and down as titles of one and two lines scroll by. */
private fun Modifier.keepTallest(tallest: IntArray): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minHeight = constraints.constrainHeight(tallest[0])))
    tallest[0] = p.height
    layout(p.width, p.height) { p.place(0, 0) }
}

/** A shelf's items: a scrolling row of cards, or a few list rows when Browse's View is a list. */
@Composable
internal fun ShelfRow(feed: FeedState, type: ContentType?, env: ShelfEnv, fallbackShape: CardShape = CardShape.LANDSCAPE) {
    val density = env.density
    if (density.list) {
        ListShelf(feed, type, env, density, fallbackShape)
        return
    }
    val margin = LocalGridMargin.current
    val shown = feed.items.withoutHiddenSourced()
    // why: the shelf's width follows what its cards are, so a video shelf of series gets cover widths; the section type stands in until items arrive
    val shape = majorityCardShape(shown.map { it.item.cardShape }) ?: type?.let { cardShape(it) } ?: fallbackShape
    val tellKinds = shown.tellKinds()
    val gap = shelfGap()
    val compactWindow = !LocalShell.current.window.atLeastMedium
    val cardW = shelfCardWidth(shape, density.columns, env.width - margin * 2, gap, compactWindow, shelfGrowth())
    // why: at a video's width a cover would tower over the row, so among videos it has the width of a shelf of covers
    val coverW = if (shape == CardShape.LANDSCAPE) minOf(cardW, shelfCardWidth(CardShape.PORTRAIT, null, env.width - margin * 2, gap, compactWindow, shelfGrowth())) else cardW
    val fontScale = LocalDensity.current.fontScale
    // why: the skeletons are gone once the items arrive, so the row must not stay as tall as they were
    val tallest = remember(cardW, fontScale, shape, shown.isEmpty()) { IntArray(1) }
    val rowState = rememberLazyListState()
    HorizontalScrollFrame(rowState) {
        LazyRow(Modifier.keepTallest(tallest), rowState, contentPadding = PaddingValues(horizontal = (margin - gap / 2).coerceAtLeast(0.dp))) {
            if (feed.items.isEmpty() && feed.loading) {
                val skeletonShape = type?.let { cardShape(it) } ?: fallbackShape
                items(SKELETON_CARDS) { Box(Modifier.width(cardW + gap)) { SkeletonCard(shape = skeletonShape, cell = shelfCell(cardW, skeletonShape, gap)) } }
            } else {
                items(shown, key = { "${it.key}/${it.item.id}" }) { sourced ->
                    val own = sourced.item.cardShape
                    val w = if (own == CardShape.LANDSCAPE) cardW else coverW
                    val layout = remember(w, gap) { GridLayout(FeedDensity(columns = 1), w + gap, fixedColumns = 1) }
                    Box(Modifier.width(w + gap)) { SourcedEntry(sourced, layout, env, showSource = false, cell = shelfCell(w, own, gap), kindBadge = tellKinds) }
                }
            }
        }
    }
}

/** As many skeleton cards as a wide window shows of a loading shelf. */
private const val SKELETON_CARDS = 8

/** The place of a [shape] card [width] wide in a shelf's row, half a [gap] on each side of it. */
internal fun shelfCell(width: Dp, shape: CardShape, gap: Dp) = JustifiedCell(width, width / shape.aspect, gap / 2, 0f, 1f)

/** A shelf in list form: the first [LIST_SHELF_ROWS] rows of the Browse list layout, loading rows while the feed is empty. */
@Composable
private fun ListShelf(feed: FeedState, type: ContentType?, env: ShelfEnv, density: FeedDensity, fallbackShape: CardShape = CardShape.LANDSCAPE) {
    val layout = gridLayout(density, env.width)
    val shape = type?.let { cardShape(it) } ?: fallbackShape
    val pad = if (layout.cardRows) maxOf(0.dp, LocalGridMargin.current - Spacing.sm) else 0.dp
    Column(Modifier.fillMaxWidth().padding(horizontal = pad)) {
        if (feed.items.isEmpty() && feed.loading) {
            repeat(LIST_SHELF_ROWS) {
                Row(Modifier.fillMaxWidth()) {
                    repeat(layout.columns) { Box(Modifier.weight(1f)) { SkeletonRow(layout.thumbnail, layout.cardRows, shape) } }
                }
            }
        } else {
            val shown = feed.items.withoutHiddenSourced()
            val tellKinds = shown.tellKinds()
            shown.take(LIST_SHELF_ROWS * layout.columns).chunked(layout.columns).forEach { chunk ->
                Row(Modifier.fillMaxWidth()) {
                    chunk.forEach { sourced ->
                        Box(Modifier.weight(1f)) { SourcedEntry(sourced, layout, env, showSource = false, kindBadge = tellKinds) }
                    }
                    repeat(layout.columns - chunk.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * One pinned section as a shelf: header, its first page as a row of cards (a few list rows when Browse's View is a list), loading skeletons and errors in place. [onOpenSource] makes the source beside the title
 * a link to its page.
 */
@Composable
internal fun Shelf(
    view: CatalogView,
    pin: ShelfPin,
    env: ShelfEnv,
    onOpenSection: () -> Unit,
    onOpenSource: (() -> Unit)? = null,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
) {
    val texts = LocalExtensionTexts.current
    val shell = LocalShell.current
    val section = view.state.sectionOf(pin)
    val feed by remember(view, pin) { view.shelf(pin) }.collectAsStateWithLifecycle()
    val sourceName = env.names[pin.sourceKey] ?: pin.sourceKey
    // why: a source with one feed may give it no name, and a header without one reads as still loading
    val named = (section?.title ?: view.labels[pin]?.title)?.let { texts.of(parseSourceKey(pin.sourceKey).first, it).trim() }
    val title = named?.ifEmpty { sourceName }
    val type = view.state.shelfType(pin, view.labels)
    val shapeKey = "shelf/${pin.sourceKey}/${pin.sectionId}"
    val lastShape = if (env.prefs != null) rememberPref(env.prefs, lastCardShapePref(shapeKey)) else null
    val fallbackShape = type?.let { cardShape(it) } ?: lastShape?.value ?: CardShape.LANDSCAPE
    // why: the home's loading shelves have no section yet, so an untyped shelf also keeps the home's last shape
    val homeShape = if (env.prefs != null) rememberPref(env.prefs, lastCardShapePref(HOME_SHAPE_KEY)) else null
    val written = remember(pin) { mutableStateOf(false) }
    LaunchedEffect(feed.items, feed.loading) {
        val list = feed.items
        // why: a typed shelf already knows its shape, so only an untyped one is remembered
        if (type != null || feed.loading || list.isEmpty() || lastShape == null || written.value) return@LaunchedEffect
        val majority = majorityCardShape(list.map { it.item.cardShape }) ?: return@LaunchedEffect
        written.value = true
        val prefs = env.prefs ?: return@LaunchedEffect
        if (lastShape.value != majority) prefs.set(lastCardShapePref(shapeKey), majority)
        if (homeShape != null && homeShape.value != majority) prefs.set(lastCardShapePref(HOME_SHAPE_KEY), majority)
    }
    Column(Modifier.fillMaxWidth()) {
        ShelfHeader(
            title,
            sourceName.takeIf { it != title },
            onOpenSource,
        ) {
            TextButton(onOpenSection) { Text(stringResource(Res.string.browse_see_all)) }
        }
        feed.error?.let { msg ->
            BrowseInlineError(
                msg,
                sourceName = env.names[pin.sourceKey],
                onOpenSettings = { openExtensionSettings(shell, pin.sourceKey) },
                onRetry = { view.retryShelf(pin) },
                tag = "shelf-error-${pin.sourceKey}-${pin.sectionId}",
                errorCause = feed.errorCause,
                extensions = extensions,
                device = device,
            )
        }
        val gateHid = LocalContentGate.current.emptiedBy(feed.items, { it.source }, { it.item.contentRating }, { it.item.creator?.id })
        if (gateHid != null) {
            // why: a shelf is a row, not a screen: the reason is a line of text, and the way out is in Settings and the SFW switch
            GateHidNote(gateHid)
        } else if (!feed.loading && feed.error == null && feed.items.isEmpty()) {
            Text(stringResource(Res.string.explore_empty), Modifier.padding(horizontal = LocalGridMargin.current, vertical = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            ShelfRow(feed, type, env, fallbackShape)
        }
    }
}

/** The last-shape key of Browse home shelves whose section is not known yet. */
private const val HOME_SHAPE_KEY = "browse"

/** A shelf before its section is known: the header of a loading shelf and a row of skeleton cards, as a loading shelf shows them; [type] shapes the cards when the page's type is known, else [key]'s last shape. */
@Composable
internal fun SkeletonShelf(env: ShelfEnv, type: ContentType? = null, key: String = HOME_SHAPE_KEY) {
    val lastShape = if (env.prefs != null) rememberPref(env.prefs, lastCardShapePref(key)) else null
    val shape = type?.let { cardShape(it) } ?: lastShape?.value ?: CardShape.LANDSCAPE
    Column(Modifier.fillMaxWidth()) {
        ShelfHeader(null, null, null) {}
        ShelfRow(FeedState(), type, env, shape)
    }
}

/** The sources whose sections could not be listed, shown as compact setup/error cards. */
@Composable
internal fun SourceErrors(
    sources: List<CatalogSource>,
    env: ShelfEnv,
    onRetry: ((String) -> Unit)? = null,
    expandedByDefault: Boolean = false,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
) {
    val texts = LocalExtensionTexts.current
    val shell = LocalShell.current
    val issues = sources.mapNotNull { s ->
        val msg = s.error ?: return@mapNotNull null
        val name = env.names[s.key] ?: texts.of(parseSourceKey(s.key).first, s.key)
        BrowseIssue(s.key, name, env.icons[s.key], msg, s.needsSetup, s.errorCause)
    }
    BrowseSourceNotices(
        issues,
        onOpenSettings = { openExtensionSettings(shell, it) },
        onRetry = onRetry,
        expandedByDefault = expandedByDefault,
        extensions = extensions,
        device = device,
    )
}

/** Browse's home before any type is known: skeleton shelves while the catalog loads, the sources that failed, then "nothing to explore" once all has settled. */
@Composable
internal fun HomeLoading(
    state: CatalogState,
    env: ShelfEnv,
    onRetry: ((String) -> Unit)? = null,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
    onNone: @Composable () -> Unit,
) = Column(Modifier.fillMaxWidth()) {
    SourceErrors(state.sources, env, onRetry = onRetry, expandedByDefault = true, extensions = extensions, device = device)
    if (state.loading) repeat(2) { SkeletonShelf(env) } else onNone()
}

/** A type's home: the sources that could not be listed, then a shelf for each pinned section of the type. With Explore feeds hidden a line says so in place of the shelves. */
@Composable
internal fun TypeHome(
    view: CatalogView,
    type: ContentType,
    grid: LazyGridState,
    env: ShelfEnv,
    onOpenSource: (String) -> Unit,
    onOpenSection: (ShelfPin) -> Unit,
    extensions: ExtensionRepository? = null,
    device: DeviceState? = null,
    onManage: (() -> Unit)? = null,
) {
    val shelves = view.state.shelvesOf(type, view.labels)
    val failed = typeFailedSources(type, view.state.sources)
    if (onManage != null && shelves.isEmpty() && failed.isEmpty() && !view.state.loading) {
        EmptyState(Icons.Default.Explore, stringResource(Res.string.browse_home_empty), actionLabel = stringResource(Res.string.browse_manage), onAction = onManage)
        return
    }
    Box(Modifier.fillMaxWidth()) {
        LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxWidth(), grid, contentPadding = PaddingValues(bottom = Spacing.xxl)) {
            if (failed.isNotEmpty()) item(key = "errors", contentType = "errors") { SourceErrors(failed, env, onRetry = view.retrySource, extensions = extensions, device = device) }
            if (view.state.hidden) {
                item(key = "hidden", contentType = "note") {
                    Text(stringResource(Res.string.distractions_explore_hidden), Modifier.padding(LocalGridMargin.current), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                return@LazyVerticalGrid
            }
            items(shelves, key = { "${it.sourceKey}/${it.sectionId}" }, contentType = { "shelf" }) { pin ->
                Shelf(view, pin, env, { onOpenSection(pin) }, { onOpenSource(pin.sourceKey) }, extensions = extensions, device = device)
            }
            // why: a pinned section whose type is not known yet has no shelf; until the catalog settles one more may still come
            if (view.state.loading && view.labels.isEmpty()) item(key = "loading", contentType = "shelf") { SkeletonShelf(env, type) }
        }
        ListScrollbar(grid, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** [ManageShelves] over the sources of [ui], opening on [initial]; nothing while the catalog loads. */
@Composable
internal fun ManageShelves(ui: BrowseUiState, view: CatalogView, initial: ContentType?, onDismiss: () -> Unit) {
    val texts = LocalExtensionTexts.current
    if (!view.provisional) ManageShelves(view, ui.sources.browseSources.orEmpty().associate { it.key to texts.of(it.extensionId, it.name) }, ui.sources.sourceIcons, initial, onDismiss)
}

/**
 * Manage shelves: the type chips of Browse, opening on [initial], then the picked type's pinned sections first and draggable, and its other sections grouped by
 * source under a header that folds them away. A dialog from medium width, a bottom sheet on compact.
 */
@Composable
internal fun ManageShelves(view: CatalogView, names: Map<String, String>, icons: Map<String, ByteArray>, initial: ContentType?, onDismiss: () -> Unit) = AdaptiveDialog(onDismiss, tag = "manage-shelves") { modifier ->
    Column(modifier) {
        Text(stringResource(Res.string.browse_manage), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(Res.string.browse_manage_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val types = BROWSE_TYPE_ORDER.filter { t -> view.state.pinsOfType(t).isNotEmpty() }
        var picked by remember { mutableStateOf(initial) }
        val type = pickedType(types, picked)
        // why: the chip row pads itself by the grid margin, which the dialog's own padding already gives
        if (types.size > 1) CompositionLocalProvider(LocalGridMargin provides 0.dp) { BrowseTypeBar(types, type, { picked = it }, Modifier.padding(top = Spacing.sm)) }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(top = Spacing.xs)) {
            if (type == null) {
                Text(stringResource(Res.string.browse_manage_empty), Modifier.padding(vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium)
            } else {
                ManageType(view, type, names, icons)
            }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), horizontalArrangement = Arrangement.End) { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_done)) } }
    }
}

@Composable
private fun ManageType(view: CatalogView, type: ContentType, names: Map<String, String>, icons: Map<String, ByteArray>) {
    val all = view.state.pinsOfType(type)
    val pinned = view.state.pins.filter { it in all }
    // why: kept per type and source so a group stays open while its rows are pinned and unpinned
    val open = remember(type) { mutableStateMapOf<String, Boolean>() }
    if (pinned.isNotEmpty()) {
        SectionHeader(stringResource(Res.string.browse_manage_pinned), inset = 0.dp)
        ReorderableItems(pinned, onCommit = { order -> reorderBy(view.state.pins, order)?.let { (pin, by) -> view.move(pin, by) } }) { pin, reorder ->
            ShelfRowItem(view, pin, true, names, icons, reorder)
        }
    }
    val rest = all.filter { it !in pinned }.groupBy { it.sourceKey }
    if (rest.isEmpty()) return
    SectionHeader(stringResource(Res.string.browse_more_sections_title), inset = 0.dp)
    rest.forEach { (key, pins) ->
        val expanded = open[key] ?: (rest.size == 1)
        SourceGroupHeader(names[key] ?: key, icons[key], pins.size, expanded) { open[key] = !expanded }
        if (expanded) pins.forEach { pin -> ShelfRowItem(view, pin, false, names, icons, null, grouped = true) }
    }
}

@Composable
private fun SourceGroupHeader(name: String, icon: ByteArray?, count: Int, expanded: Boolean, onToggle: () -> Unit) {
    val label = stringResource(if (expanded) Res.string.browse_manage_collapse else Res.string.browse_manage_expand, name)
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = label, role = Role.Button, onClick = onToggle)
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExtensionIcon(name, icon, 32.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall)
            Text(pluralStringResource(Res.plurals.browse_sections, count, count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One section in Manage shelves; [grouped] rows sit under their source's header, so they drop the icon and source name and line up with the header's text. */
@Composable
private fun ShelfRowItem(
    view: CatalogView,
    pin: ShelfPin,
    pinned: Boolean,
    names: Map<String, String>,
    icons: Map<String, ByteArray>,
    reorder: RowReorder?,
    grouped: Boolean = false,
) {
    val texts = LocalExtensionTexts.current
    val section = view.state.sectionOf(pin) ?: return
    val source = names[pin.sourceKey] ?: pin.sourceKey
    val up = stringResource(CoreRes.string.common_move_up)
    val down = stringResource(CoreRes.string.common_move_down)
    Row(
        Modifier.fillMaxWidth()
            .toggleable(pinned, role = Role.Switch, onValueChange = { view.toggle(pin) })
            .semantics {
                // why: dragging is not possible with a screen reader or a keyboard, so the same move is an action of the row
                if (reorder != null) {
                    customActions = listOfNotNull(
                        if (reorder.index > 0) {
                            CustomAccessibilityAction(up) {
                                reorder.move(-1)
                                true
                            }
                        } else {
                            null
                        },
                        if (reorder.index < reorder.last) {
                            CustomAccessibilityAction(down) {
                                reorder.move(1)
                                true
                            }
                        } else {
                            null
                        },
                    )
                }
            }
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (grouped) {
            Spacer(Modifier.width(32.dp + Spacing.md))
        } else {
            ExtensionIcon(source, icons[pin.sourceKey], 32.dp)
            Spacer(Modifier.width(Spacing.md))
        }
        Column(Modifier.weight(1f)) {
            Text(texts.of(parseSourceKey(pin.sourceKey).first, section.title), style = MaterialTheme.typography.bodyLarge)
            if (!grouped) Text(source, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            if (pinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
            null,
            tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (reorder != null) DragGrip(reorder)
    }
}

/** Why a shelf has a title and nothing under it. */
@Composable
internal fun GateHidNote(by: HiddenBy) = Text(stringResource(if (by == HiddenBy.SFW_MODE) CoreRes.string.gate_empty_sfw else CoreRes.string.gate_empty_age), Modifier.padding(horizontal = LocalGridMargin.current, vertical = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
