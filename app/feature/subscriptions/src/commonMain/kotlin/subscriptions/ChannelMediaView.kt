package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentRating
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.Item
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_album
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_all
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_audio
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_closed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_closed_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_downloads
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_empty
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_empty_hint
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_file
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_files
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_grid
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_items
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_picture
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_pictures
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_sound
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_timeline
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_media_videos
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.channel_post_show_more
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelMedia
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaFilter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaLayout
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPiece
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaPost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HiddenBy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.toPlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Avatar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeBox
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.BadgeText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ChipSegment
import io.gitlab.marcosfariasdev.tyba.sharedui.core.EmptyState
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ErrorDetailsButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GateOrEmpty
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GridLayout
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LinkedText
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalCompactWindow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OnScrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowChipRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.RowChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Scrim
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SkeletonBlock
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SortChoice
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.duration
import io.gitlab.marcosfariasdev.tyba.sharedui.core.errorSummary
import io.gitlab.marcosfariasdev.tyba.sharedui.core.loadFailed
import io.gitlab.marcosfariasdev.tyba.sharedui.core.localized
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.onSecondaryClick
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pagedFooter
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.sharedui.core.shows
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_load_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_tab_empty
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.error_try_again
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_open_in_browser
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_newest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_entries_oldest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.type_video
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

private const val COMPACT_COLUMNS = 3
private val TILE_WIDTH = 160.dp
private val TIMELINE_MAX = 560.dp
private const val COLLAGE = 5
private const val WHOLE_ASPECT = 16f / 9f
private const val PART_ASPECT = 1.1f

/** What the taps of a channel's media do; [menu] and [links] as on its other tabs. */
@Immutable
class ChannelMediaEvents(
    val menu: ItemMenuEvents,
    val links: LinkEvents,
    val onPlay: (PlayItem) -> Unit,
    /** Opens the viewer on this picture or video. */
    val onView: (MediaPost, MediaPiece) -> Unit,
    val onLayout: (MediaLayout) -> Unit,
    val onDownloads: () -> Unit,
    val onSfwOff: () -> Unit,
    /** Opens a post's channel from a list of several; null on the page of the one that has them all. */
    val onChannel: ((MediaChannel) -> Unit)? = null,
)

/** Whose a post is; [blurred] where the gate blurs the channel itself, so that nothing names it. */
@Immutable
class MediaChannel(val id: String, val name: String, val avatar: String?, val blurred: Boolean)

/** [creator] of [source] as this gate shows it. */
fun ContentGate.mediaChannel(source: String, creator: CreatorRef): MediaChannel = MediaChannel(creator.id, creator.name, creator.avatar, creatorRating(source, creator.id)?.let { visibility(source, it) } == ContentVisibility.BLUR)

/** The *Media* section of a channel's page (docs/ui.md), or that of several together: the posts of [list] that the gate and [search] leave, by day. */
@Immutable
class ChannelMediaView(
    val source: String,
    /** The channel whose page it is; null for a list of several, whose posts say whose they are. */
    val channel: MediaChannel?,
    val list: ChannelMedia,
    val state: MediaState,
    val end: ListEnd,
    val more: Boolean,
    val layout: MediaLayout,
    val gate: ContentGate,
    val search: ChannelSearch?,
    val days: List<Pair<HistoryDay, List<MediaPost>>>,
    /** Why the gate emptied it, or null. */
    val hiddenBy: HiddenBy?,
    val events: ChannelMediaEvents,
) {
    /** All of it is there and shown. */
    val over: Boolean get() = !state.closed && !state.loading && !more && state.error == null && hiddenBy == null && !state.posts.isNullOrEmpty()

    /** Its last row is the oldest of the channel's messages. */
    val reachesFirst: Boolean get() = over && !state.oldestFirst && state.filter == MediaFilter.ALL

    fun channelOf(post: MediaPost): MediaChannel = channel ?: gate.mediaChannel(source, post.creator ?: CreatorRef("", ""))

    fun blurs(post: MediaPost, piece: MediaPiece): Boolean = blurs(post, piece.contentRating)

    /** Whether what is written with [post] is blurred, as is all that it names. */
    fun blurs(post: MediaPost): Boolean = post.pieces.any { blurs(post, it) } || post.chapter?.contentRating?.let { blurs(post, it) } == true

    private fun blurs(post: MediaPost, rating: ContentRating) = gate.visibility(source, rating, post.by(channel?.id)) == ContentVisibility.BLUR
}

/** Who published this post: the one channel of the page, else its own. */
internal fun MediaPost.by(creatorId: String?): String? = creatorId ?: creator?.id

/** Whether the viewer goes through [piece] of this post: a chapter opens in the reader instead. */
internal fun MediaPost.views(piece: MediaPiece): Boolean = chapter == null && (piece.kind == MediaKind.PICTURE || (piece.kind == MediaKind.VIDEO && piece.item != null))

/** What a tap on [piece] of this post plays or reads: a picture of a chapter opens the chapter. */
private fun MediaPost.itemOf(piece: MediaPiece): Item? = chapter?.takeIf { piece.kind == MediaKind.PICTURE } ?: piece.item

/** The view of [list], which holds the media of [channel], or with null of several channels of [source]. */
@Composable
fun rememberMediaView(source: String, channel: MediaChannel?, list: ChannelMedia, layout: MediaLayout, gate: ContentGate, search: ChannelSearch?, events: ChannelMediaEvents): ChannelMediaView {
    val state by list.state.collectAsStateWithLifecycle()
    val end by list.end.collectAsStateWithLifecycle()
    val more by list.more.collectAsStateWithLifecycle()
    val creatorId = channel?.id
    val hiddenBy = remember(state.posts, source, creatorId, gate) {
        gate.emptiedBy(state.posts.orEmpty().flatMap { post -> post.pieces.map { post to it } }, { source }, { it.second.contentRating }, { it.first.by(creatorId) })
    }
    return ChannelMediaView(source, channel, list, state, end, more, layout, gate, search, rememberMediaDays(state.posts, source, creatorId, gate, search), hiddenBy, events)
}

/** The days of [posts] with what [gate] and [search] leave of them; a post none of whose pieces shows is not there. */
@Composable
private fun rememberMediaDays(posts: List<MediaPost>?, source: String, creatorId: String?, gate: ContentGate, search: ChannelSearch?): List<Pair<HistoryDay, List<MediaPost>>> {
    val zone = remember { systemTimeZone() }
    val today = remember(posts) { Clock.System.todayIn(zone) }
    return remember(posts, source, creatorId, gate, search, today) {
        groupByDay(shownPosts(posts.orEmpty(), source, creatorId, gate, search), today, zone) { it.publishedAtMillis }
    }
}

/** What [gate] and [search] leave of [posts] of [source], by [creatorId] or, where it is null, by whoever each one says. */
internal fun shownPosts(posts: List<MediaPost>, source: String, creatorId: String?, gate: ContentGate, search: ChannelSearch?): List<MediaPost> = posts.mapNotNull { post ->
    val pieces = post.pieces.filter { gate.shows(source, it.contentRating, post.by(creatorId)) }
    val whole = pieces.size == post.pieces.size
    // why: the text may be that of a piece the gate hides, and a chapter has all of its pages
    val left = post.copy(pieces = pieces, text = if (whole) post.text else "", chapter = post.chapter?.takeIf { whole && gate.shows(source, it.contentRating, post.by(creatorId)) })
    left.takeIf { pieces.isNotEmpty() && (search == null || search.finds(left.text, pieces.joinToString(" ") { it.title })) }
}

/** The grid that the tiles and the cards of the media are rows of, [width] wide. */
@Composable
@ReadOnlyComposable
internal fun mediaGridLayout(width: Dp): GridLayout {
    val compact = LocalCompactWindow.current
    return GridLayout(FeedDensity.AUTO, width, margin = LocalGridMargin.current, fixedColumns = if (compact) COMPACT_COLUMNS else (width / TILE_WIDTH).toInt().coerceIn(COMPACT_COLUMNS, 8), compactWindow = compact)
}

/** The rows of [view]: what narrows and orders it, then each day's tiles or whole posts. */
fun LazyGridScope.channelMedia(view: ChannelMediaView, layout: GridLayout) {
    val state = view.state
    val posts = state.posts
    val error = state.error
    val events = view.events
    if (state.closed) {
        wide("media-closed", "empty") {
            EmptyRoom {
                EmptyState(
                    Icons.Default.Lock,
                    stringResource(SubscriptionsRes.string.channel_media_closed_hint),
                    Modifier.testTag("media-closed"),
                    actionLabel = stringResource(SubscriptionsRes.string.channel_media_downloads),
                    onAction = events.onDownloads,
                    actionIcon = Icons.Default.Download,
                    title = stringResource(SubscriptionsRes.string.channel_media_closed),
                )
            }
        }
        return
    }
    if (posts != null && posts.isEmpty() && state.filter == MediaFilter.ALL && error == null && !view.more) {
        wide("media-empty", "empty") {
            EmptyRoom { EmptyState(Icons.Default.FilterNone, stringResource(SubscriptionsRes.string.channel_media_empty_hint), Modifier.testTag("media-empty"), title = stringResource(SubscriptionsRes.string.channel_media_empty)) }
        }
        return
    }
    // why: a phone's chips take the row, so the layout and the order go beside the first day
    val beside = layout.width >= TOOLS_BESIDE
    wide("media-filters", "media-filters") { MediaFilters(view, layout, tools = beside) }
    if (error != null && posts != null && !state.moreFailed) loadFailed("media-error", layout, error, view.list::refresh)
    when {
        posts == null && error != null -> wide("media-error", "empty") { MediaFailed(error, view.list::refresh) }

        posts == null -> {
            if (!beside) wide("media-tools", "header") { MediaHeader("", layout) { MediaTools(view) } }
            mediaSkeletons(view.layout, layout, rows = 4, key = "media-skeleton")
        }

        view.hiddenBy != null -> wide("media-hidden", "empty") { EmptyRoom { GateOrEmpty(view.hiddenBy, events.onSfwOff) {} } }

        view.days.isEmpty() -> {
            if (!beside) wide("media-tools", "header") { MediaHeader("", layout) { MediaTools(view) } }
            if (view.search != null) {
                noneFound(view.search)
            } else {
                wide("media-none", "empty") { EmptyState(Icons.Default.FilterNone, stringResource(CoreRes.string.channel_tab_empty), Modifier.heightIn(max = 320.dp)) }
            }
        }

        else -> mediaDays(view, layout, toolsFirst = !beside)
    }
    if (posts == null) return
    when {
        state.moreFailed && error != null -> loadFailed("media-more-error", layout, error, view.list::loadMore)

        view.search != null && view.more && !state.loadingMore -> searchMore(view.list)

        view.search == null || state.loadingMore -> {
            if (view.end != ListEnd.NONE && !state.loadingMore) pagedFooter(view.list, CoreRes.string.channel_load_more)
            if (state.loadingMore) mediaSkeletons(view.layout, layout, rows = 2, key = "media-more-skeleton")
        }
    }
}

private val TOOLS_BESIDE = 600.dp

private fun LazyGridScope.wide(key: String, type: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = type) { content() }

private fun LazyGridScope.mediaDays(view: ChannelMediaView, layout: GridLayout, toolsFirst: Boolean) = view.days.forEachIndexed { i, (day, posts) ->
    wide("media-day/$day", "header") { MediaHeader(dayLabel(day), layout) { if (i == 0 && toolsFirst) MediaTools(view) } }
    if (view.layout == MediaLayout.TIMELINE) {
        items(posts, key = { "media-post/${it.id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "media-post" }) { post ->
            Box(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), contentAlignment = Alignment.TopCenter) { MediaPostCard(view, post, Modifier.widthIn(max = TIMELINE_MAX)) }
        }
    } else {
        items(posts.chunked(layout.columns), key = { "media-row/${it.first().id}" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "media-row" }) { row ->
            TileRow(layout) {
                row.forEach { MediaTile(view, it, Modifier.weight(1f)) }
                repeat(layout.columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Tiles close together, edge to edge with the page's text. */
@Composable
private fun TileRow(layout: GridLayout, tiles: @Composable RowScope.() -> Unit) {
    val gap = if (layout.columns > COMPACT_COLUMNS) Spacing.sm else Spacing.xs
    Row(Modifier.fillMaxWidth().padding(horizontal = layout.inset).padding(bottom = gap), horizontalArrangement = Arrangement.spacedBy(gap), content = tiles)
}

private fun LazyGridScope.mediaSkeletons(kind: MediaLayout, layout: GridLayout, rows: Int, key: String) = items(rows, key = { "$key$it" }, span = { GridItemSpan(maxLineSpan) }, contentType = { "skeleton" }) {
    if (kind == MediaLayout.TIMELINE) {
        Box(Modifier.fillMaxWidth().padding(horizontal = layout.inset, vertical = Spacing.xs), contentAlignment = Alignment.TopCenter) { PostCardSkeleton(Modifier.widthIn(max = TIMELINE_MAX)) }
    } else {
        TileRow(layout) { repeat(layout.columns) { SkeletonBlock(Modifier.weight(1f).aspectRatio(CardShape.SQUARE.aspect), MaterialTheme.shapes.medium) } }
    }
}

@Composable
private fun MediaFailed(error: String, onRetry: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    EmptyState(
        Icons.Default.CloudOff,
        stringResource(CoreRes.string.channel_failed, errorSummary(error)),
        Modifier.heightIn(max = 320.dp),
        actionLabel = stringResource(CoreRes.string.error_try_again),
        onAction = onRetry,
        actionIcon = Icons.Default.Refresh,
    )
    ErrorDetailsButton(error, "channel-media")
}

@Composable
private fun MediaHeader(text: String, layout: GridLayout, trailing: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = layout.inset).heightIn(min = 48.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f).semantics { if (text.isNotEmpty()) heading() }, style = MaterialTheme.typography.titleSmall)
    trailing()
}

private val MediaFilter.label: StringResource get() = when (this) {
    MediaFilter.ALL -> SubscriptionsRes.string.channel_media_all
    MediaFilter.PICTURES -> SubscriptionsRes.string.channel_media_pictures
    MediaFilter.VIDEOS -> SubscriptionsRes.string.channel_media_videos
    MediaFilter.AUDIO -> SubscriptionsRes.string.channel_media_audio
    MediaFilter.FILES -> SubscriptionsRes.string.channel_media_files
}

@Composable
private fun MediaFilters(view: ChannelMediaView, layout: GridLayout, tools: Boolean) = Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
    val picked = view.state.filter
    val chips = MediaFilter.entries.map { f ->
        RowChip(f, f == picked, pinned = f == MediaFilter.ALL) {
            FilterChip(
                f == picked,
                { view.list.show(f, view.state.oldestFirst) },
                { Text(stringResource(f.label)) },
                Modifier.testTag("media-filter-${f.name.lowercase()}"),
                leadingIcon = if (f == picked) ({ Icon(Icons.Default.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null,
            )
        }
    }
    OverflowChipRow(listOf(ChipSegment(chips, collapseRank = 0)), Modifier.weight(1f), startMargin = layout.inset, endMargin = layout.inset)
    if (tools) Box(Modifier.padding(end = layout.inset)) { MediaTools(view) }
}

/** The grid or the timeline, and which end comes first. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MediaTools(view: ChannelMediaView) = Row(verticalAlignment = Alignment.CenterVertically) {
    Row(Modifier.padding(end = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        LayoutToggle(MediaLayout.GRID, Icons.Default.GridView, SubscriptionsRes.string.channel_media_grid, ButtonGroupDefaults.connectedLeadingButtonShapes(), view)
        LayoutToggle(MediaLayout.TIMELINE, Icons.Default.ViewAgenda, SubscriptionsRes.string.channel_media_timeline, ButtonGroupDefaults.connectedTrailingButtonShapes(), view)
    }
    SortAction(
        listOf(SortChoice(false, stringResource(CoreRes.string.series_entries_newest), "media-newest"), SortChoice(true, stringResource(CoreRes.string.series_entries_oldest), "media-oldest")),
        view.state.oldestFirst,
    ) { view.list.show(view.state.filter, it) }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutToggle(layout: MediaLayout, icon: ImageVector, label: StringResource, shapes: ToggleButtonShapes, view: ChannelMediaView) = ToggleButton(
    view.layout == layout,
    { view.events.onLayout(layout) },
    Modifier.testTag("media-${layout.name.lowercase()}").semantics { role = Role.RadioButton },
    shapes = shapes,
) { Icon(icon, stringResource(label), Modifier.size(20.dp)) }

/** Whether a picture says what the piece is: a sound's cover or a book's first page does not. */
private val MediaPiece.pictured: Boolean get() = kind == MediaKind.PICTURE || kind == MediaKind.VIDEO || (item?.type == ContentType.VIDEO && thumbnail != null)

private val MediaPiece.icon: ImageVector get() = when {
    kind == MediaKind.AUDIO -> Icons.Default.MusicNote
    item?.type == ContentType.BOOK || item?.type == ContentType.COMIC -> Icons.Default.AutoStories
    item != null -> Icons.Default.MusicNote
    else -> Icons.Outlined.Description
}

private val MediaPiece.kindLabel: StringResource get() = when (kind) {
    MediaKind.PICTURE -> SubscriptionsRes.string.channel_media_picture
    MediaKind.VIDEO -> CoreRes.string.type_video
    MediaKind.AUDIO -> SubscriptionsRes.string.channel_media_sound
    MediaKind.FILE -> SubscriptionsRes.string.channel_media_file
}

private fun MediaPiece.measure(): String? = durationSeconds?.let(::duration) ?: sizeBytes?.let(::fileSize)

/** "840 KB", "2.1 MB", "640 MB", "1.4 GB". */
private fun fileSize(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> localized("%.1f GB", bytes / 1e9)
    bytes >= 10_000_000 -> localized("%.0f MB", bytes / 1e6)
    bytes >= 1_000_000 -> localized("%.1f MB", bytes / 1e6)
    else -> localized("%.0f KB", bytes / 1e3)
}

/** What is read of [piece], and of the album of [count] that it stands for. */
@Composable
internal fun described(piece: MediaPiece, blurred: Boolean, count: Int = 1): String {
    if (blurred) return stringResource(CoreRes.string.sfw_blurred)
    val words = listOfNotNull(stringResource(piece.kindLabel), piece.title.takeIf { it.isNotBlank() }, if (piece.pictured) piece.durationSeconds?.let(::duration) else piece.measure()).joinToString(", ")
    return if (count == 1) words else stringResource(SubscriptionsRes.string.channel_media_album, pluralStringResource(SubscriptionsRes.plurals.channel_media_items, count, count)) + ", " + words
}

/** What a tap on [piece] of [post] opens; a file that nothing in the app opens goes to its page on the web. */
@Composable
@ReadOnlyComposable
private fun openerOf(view: ChannelMediaView, post: MediaPost, piece: MediaPiece): (() -> Unit)? {
    val uri = LocalUriHandler.current
    val item = post.itemOf(piece)
    val url = post.url
    return when {
        // why: the viewer has nothing to show of one that is blurred
        post.views(piece) && !view.blurs(post, piece) -> ({ view.events.onView(post, piece) })

        item != null -> ({ view.events.onPlay(item.toPlayItem(view.source)) })

        piece.kind == MediaKind.PICTURE -> null

        url != null -> ({ uri.openWeb(url) })

        else -> null
    }
}

/** [content] opens [piece] with a tap, and its menu with a long press or the other mouse button. */
@Composable
private fun Opens(view: ChannelMediaView, post: MediaPost, piece: MediaPiece, count: Int, shape: Shape, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val item = post.itemOf(piece)
    val open = openerOf(view, post, piece)
    val description = described(piece, view.blurs(post, piece), count)
    var menu by remember(post.id, piece.id) { mutableStateOf(false) }
    Box(
        modifier.testTag("media-piece").clip(shape)
            .then(if (item != null) Modifier.onSecondaryClick { menu = true } else Modifier)
            .combinedClickable(
                enabled = open != null,
                role = Role.Button,
                onLongClickLabel = stringResource(CoreRes.string.common_more).takeIf { item != null },
                onLongClick = if (item != null) ({ menu = true }) else null,
                onClick = { open?.invoke() },
            )
            .semantics { contentDescription = description },
    ) {
        Box(Modifier.clearAndSetSemantics {}) { content() }
        if (item != null) ItemMenu(menu, { menu = false }, item.toPlayItem(view.source), view.events.menu, creatorLink = view.channel == null, blurred = if (item == post.chapter) view.blurs(post) else view.blurs(post, piece))
    }
}

/** One post as a square: its first picture with how many it has or how long it is, or the name of a sound or a file. */
@Composable
fun MediaTile(view: ChannelMediaView, post: MediaPost, modifier: Modifier = Modifier) {
    val piece = post.pieces.firstOrNull { it.pictured } ?: post.pieces.first()
    val count = post.pieces.size
    Opens(view, post, piece, count, MaterialTheme.shapes.medium, modifier) {
        if (piece.pictured) Picture(view, post, piece, 1f, MaterialTheme.shapes.medium, length = count == 1) else NamedTile(piece, view.blurs(post, piece))
        if (count > 1) {
            BadgeBox(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    BadgeIcon(Icons.Default.FilterNone, null)
                    BadgeText(localized("%d", count))
                }
            }
        }
    }
}

@Composable
private fun Picture(view: ChannelMediaView, post: MediaPost, piece: MediaPiece, aspect: Float, shape: Shape, length: Boolean = true) = Thumbnail(
    listOfNotNull(piece.thumbnail ?: piece.picture),
    ContentType.VIDEO,
    Modifier.fillMaxWidth(),
    durationSeconds = piece.durationSeconds.takeIf { length },
    shape = shape,
    aspect = aspect,
    itemSource = view.source,
    decorative = true,
    blurred = view.blurs(post, piece),
    typeBadge = false,
)

@Composable
private fun NamedTile(piece: MediaPiece, blurred: Boolean) = Column(Modifier.fillMaxWidth().aspectRatio(CardShape.SQUARE.aspect).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(Spacing.md)) {
    Icon(piece.icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
        Text(if (blurred) piece.title.masked() else piece.title, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    piece.measure()?.let { Text(it, Modifier.padding(top = Spacing.xs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
}

/** A post whole, as its channel published it: its pictures together, its sounds and files by name, and what is written with them. */
@Composable
private fun MediaPostCard(view: ChannelMediaView, post: MediaPost, modifier: Modifier) = Card(
    modifier.fillMaxWidth().testTag("media-post"),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
) {
    Column(Modifier.padding(start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val channel = view.channelOf(post)
            val name = if (channel.blurred) channel.name.masked() else channel.name
            val open = view.events.onChannel
            // why: the gate that blurs the channel's own page blurs its name here too
            Row(
                Modifier.weight(1f).clip(MaterialTheme.shapes.small).then(if (open == null) Modifier else Modifier.clickable(onClickLabel = stringResource(CoreRes.string.channel_open), role = Role.Button) { open(channel) }).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Avatar(name, channel.avatar.takeIf { !channel.blurred }, size = 32.dp, source = view.source)
                Text(name, Modifier.weight(1f).padding(horizontal = Spacing.md), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(clockTime(post.publishedAtMillis), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PostMenu(view, post)
        }
        val (pictures, named) = post.pieces.partition { it.pictured }
        if (pictures.isNotEmpty()) Collage(view, post, pictures)
        named.forEach { NamedRow(view, post, it) }
        if (post.text.isNotBlank()) Caption(view, post)
    }
}

/** The menu of the one thing that a post has to play or read; the post's page on the web for the others. */
@Composable
private fun PostMenu(view: ChannelMediaView, post: MediaPost) {
    val item = post.chapter ?: post.pieces.singleOrNull()?.item
    val url = post.url
    if (item != null) {
        var open by remember(post.id) { mutableStateOf(false) }
        Box {
            IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { open = true })
            ItemMenu(open, { open = false }, item.toPlayItem(view.source), view.events.menu, creatorLink = view.channel == null, blurred = view.blurs(post))
        }
    } else if (url != null) {
        val uri = LocalUriHandler.current
        OverflowAction { close ->
            OverflowItem(stringResource(CoreRes.string.feed_open_in_browser), Icons.AutoMirrored.Filled.OpenInNew) {
                close()
                uri.openWeb(url)
            }
        }
    }
}

/** One picture wide, or up to five in two rows, the last with how many more there are. */
@Composable
private fun Collage(view: ChannelMediaView, post: MediaPost, pictures: List<MediaPiece>) {
    val shown = pictures.take(COLLAGE)
    val left = pictures.size - shown.size
    val first = when (shown.size) {
        1, 3 -> 1
        else -> 2
    }
    Column(Modifier.clip(MaterialTheme.shapes.medium), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        listOf(shown.take(first), shown.drop(first)).filter { it.isNotEmpty() }.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                row.forEach { piece ->
                    val shape = MaterialTheme.shapes.extraSmall
                    Opens(view, post, piece, 1, shape, Modifier.weight(1f)) {
                        Picture(view, post, piece, if (row.size == 1) WHOLE_ASPECT else PART_ASPECT, shape)
                        if (left > 0 && piece == shown.last()) {
                            Box(Modifier.matchParentSize().background(Scrim), contentAlignment = Alignment.Center) { Text(localized("+%d", left), color = OnScrim, style = MaterialTheme.typography.titleMedium) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NamedRow(view: ChannelMediaView, post: MediaPost, piece: MediaPiece) = Opens(view, post, piece, 1, MaterialTheme.shapes.medium, Modifier.fillMaxWidth()) {
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Icon(piece.icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f).padding(start = Spacing.md)) {
            val blurred = view.blurs(post, piece)
            Text(if (blurred) piece.title.masked() else piece.title, Modifier.sfwBlur(blurred), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            piece.measure()?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun Caption(view: ChannelMediaView, post: MediaPost) {
    val style = MaterialTheme.typography.bodyMedium
    if (view.blurs(post)) {
        Text(post.text.masked(), Modifier.clearAndSetSemantics {}.sfwBlur(true), style = style, maxLines = 3, overflow = TextOverflow.Ellipsis)
        return
    }
    var expanded by remember(post.id) { mutableStateOf(false) }
    var overflows by remember(post.id) { mutableStateOf(false) }
    LinkedText(
        post.text,
        LinkContext(view.source),
        view.events.links,
        view.events.menu,
        view.events.onPlay,
        style = style,
        maxLines = if (expanded) Int.MAX_VALUE else 6,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
    )
    if (overflows && !expanded) TextButton({ expanded = true }) { Text(stringResource(SubscriptionsRes.string.channel_post_show_more)) }
}
