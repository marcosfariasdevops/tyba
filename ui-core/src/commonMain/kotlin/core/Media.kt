package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.columnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.feedColumns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.maxColumnsFor
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ListEnd
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.PagedList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentVisibility
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ChannelTarget
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemActions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemFeedback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.QueueChange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.cardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.squareArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ChannelListScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.SaveToPlaylistScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.itemdialogs.ThumbnailVariantsScreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_media_live
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_media_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_media_thumbnail_retry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_busy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.browse_load_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_added
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlmenu_download_audio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_add_to_queue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_added_to_queue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_open_in_browser
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_play_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_playing_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_hidden_notice
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_mark_unwatched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_mark_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_mark_unread
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_audio_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_later
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_more_downloads
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_play_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_queue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_queued
import io.gitlab.marcosfariasdev.tyba.uicore.resources.item_menu_save
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_columns
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_columns_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_fit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_grid
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_list
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_one
import io.gitlab.marcosfariasdev.tyba.uicore.resources.match_also_on
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_live
import io.gitlab.marcosfariasdev.tyba.uicore.resources.media_watched
import io.gitlab.marcosfariasdev.tyba.uicore.resources.members_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_play
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_undo
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_dislike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_disliked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_like
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_liked
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_save_to
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_saved
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_undislike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_unlike
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later_add
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_watch_later_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_already
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_already_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_moved_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_remove
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_badge
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_blurred
import io.gitlab.marcosfariasdev.tyba.uicore.resources.thumbnails_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.time_days
import io.gitlab.marcosfariasdev.tyba.uicore.resources.time_hours
import io.gitlab.marcosfariasdev.tyba.uicore.resources.time_minutes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.time_now
import io.gitlab.marcosfariasdev.tyba.uicore.resources.time_weeks
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_original
import io.gitlab.marcosfariasdev.tyba.uicore.resources.title_language_show_translation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_queue_add
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_queue_added
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_queue_suggest
import io.gitlab.marcosfariasdev.tyba.uicore.resources.watch_queue_suggested
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/** "5m ago", "3h ago", "2d ago", "3w ago", then a date. */
@Composable
fun relativeTime(millis: Long, now: Long = Clock.System.now().toEpochMilliseconds()): String {
    val minutes = ((now - millis).coerceAtLeast(0) / 60_000).toInt()
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> stringResource(CoreRes.string.time_now)
        hours < 1 -> stringResource(CoreRes.string.time_minutes, minutes)
        days < 1 -> stringResource(CoreRes.string.time_hours, hours)
        days < 7 -> stringResource(CoreRes.string.time_days, days)
        days < 56 -> stringResource(CoreRes.string.time_weeks, days / 7)
        else -> localizedDate(localDateOf(millis, TimeZone.currentSystemDefault()), TextLength.MEDIUM)
    }
}

/** "Creator · 3h ago", either part optional. */
@Composable
fun metaLine(creator: String?, publishedAtMillis: Long?): String? = listOfNotNull(creator, publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ").ifEmpty { null }

private val BLUR_BACKDROP_PX = Size(64, 64)

// why: on the 64 px art, about the 16 dp blur the bars drew over a desktop card before it moved into the image (#486)
private val BACKDROP_BLUR = BackdropBlur(radius = 2)

@Composable
fun BadgeBox(modifier: Modifier = Modifier, color: Color = Scrim, content: @Composable () -> Unit) {
    Box(
        modifier.background(color, MaterialTheme.shapes.extraSmall).padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun BoxScope.Badge(alignment: Alignment, color: Color = Scrim, content: @Composable () -> Unit) = BadgeBox(Modifier.align(alignment).padding(6.dp), color, content)

/** The words on artwork: a card's media family, its length, LIVE. One type for every card, single or grouped. */
@Composable
fun BadgeText(text: String, color: Color = OnScrim) = Text(text, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun BadgeIcon(icon: ImageVector, label: String?) = Icon(icon, label, Modifier.size(14.dp), tint = OnScrim)

/** Outline for members-only items; @Composable because it reads the theme's tertiary colour. */
@Composable
@ReadOnlyComposable
fun Modifier.membersOnlyOutline(on: Boolean, shape: Shape): Modifier = if (on) border(2.dp, MaterialTheme.colorScheme.tertiary, shape) else this

@Composable
fun MembersOnlyBadge() = BadgeBox { BadgeIcon(Icons.Default.Lock, stringResource(CoreRes.string.members_only)) }

/** A source icon on a thumbnail; [alsoOn] are the sources of the item's other copies (docs/library.md), drawn smaller beside it. */
class SourceBadge(val name: String, val icon: ByteArray?, val alsoOn: List<SourceBadge> = emptyList())

@Composable
fun Thumbnail(
    url: String?,
    type: ContentType,
    modifier: Modifier = Modifier,
    durationSeconds: Long? = null,
    watched: Boolean = false,
    downloaded: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
    badge: String? = null,
    source: SourceBadge? = null,
    membersOnly: Boolean = false,
    series: Boolean = false,
    aspect: Float = 16f / 9f,
    pinned: ByteArray? = null,
    blurred: Boolean = false,
    itemSource: String? = null,
) = Thumbnail(listOfNotNull(url), type, modifier, durationSeconds, watched, downloaded, shape, badge, source, membersOnly, series, aspect, pinned = pinned, blurred = blurred, itemSource = itemSource)

/** [candidates] are tried in order: a permanent failure moves to the next, a transient one retries the same on a backoff, and when all failed the broken-image icon is a button that tries again now. [decorative] hides everything but that button from accessibility; [itemSource] is the source whose load may pause the automatic retries. */
@Composable
fun Thumbnail(
    candidates: List<String>,
    type: ContentType,
    modifier: Modifier = Modifier,
    durationSeconds: Long? = null,
    watched: Boolean = false,
    downloaded: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
    badge: String? = null,
    source: SourceBadge? = null,
    membersOnly: Boolean = false,
    series: Boolean = false,
    aspect: Float = 16f / 9f,
    itemSource: String? = null,
    decorative: Boolean = false,
    pinned: ByteArray? = null,
    /** SFW mode's blur (docs/ui.md): the artwork blurred under a scrim and an 18+ badge. */
    blurred: Boolean = false,
    /** The media family on a square cover without a [badge]; a list of one type (the Music feed) leaves it off. */
    typeBadge: Boolean = true,
    /** Whether a [series] says so on its cover. */
    seriesBadge: Boolean = true,
    /** The artwork's height in a justified row ([JustifiedCell]), which every card of the row shares to the pixel; the [aspect] decides it elsewhere. */
    height: Dp? = null,
    /** Gets the candidate that is drawn, once it has loaded; never a [pinned] one. */
    onLoaded: (url: String) -> Unit = {},
) {
    val context = LocalPlatformContext.current
    var attempt by remember(candidates) { mutableStateOf(ThumbnailAttempt(candidates)) }
    var loadKey by remember(candidates) { mutableIntStateOf(0) }
    val policy = LocalRetryPolicy.current
    LaunchedEffect(attempt) {
        val wait = attempt.retryDelay() ?: return@LaunchedEffect
        delay(wait)
        if (policy.spared(itemSource)) return@LaunchedEffect
        ImageRetryLimit.permits.withPermit { loadKey++ }
    }
    val url = attempt.url
    val broken = candidates.isNotEmpty() && (attempt.exhausted || attempt.autoStopped)
    val onError: (Throwable?) -> Unit = { attempt = attempt.failed(classify(it)) }
    Box(modifier.then(if (height == null) Modifier.aspectRatio(aspect) else Modifier.height(height)).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest).membersOnlyOutline(membersOnly, shape)) {
        Box(Modifier.fillMaxSize().then(if (decorative) Modifier.clearAndSetSemantics {} else Modifier).sfwBlur(blurred, 24.dp)) {
            val fallback = when {
                type == ContentType.PODCAST -> Icons.Default.Mic
                type == ContentType.MUSIC -> Icons.Default.MusicNote
                type == ContentType.LIVE -> Icons.Default.Sensors
                type == ContentType.COMIC -> Icons.AutoMirrored.Filled.MenuBook
                type == ContentType.BOOK -> Icons.Default.AutoStories
                type == ContentType.AUDIOBOOK -> Icons.Default.Headphones
                else -> Icons.Default.PlayArrow
            }
            // why: only when there is no image to wait for, so a loading thumbnail looks like its skeleton and fills in place
            if (candidates.isEmpty()) Icon(fallback, null, Modifier.align(Alignment.Center).fillMaxHeight(0.4f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
            val artAlpha = if (watched) 0.4f else 1f
            // why: a pinned variant is the user's own choice, so it wins over the source's image and never waits on a fetch
            if (pinned != null) {
                AsyncImage(pinned, null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop, alpha = artAlpha)
            }
            val squareArt = type.squareArt
            // why: a square frame holds square art whole, so a podcast cover fills it; only a wider frame puts it beside a waveform
            val squareFrame = abs(aspect - 1f) < 0.01f
            // why: square art on flat bars looks heavy, so the bars show a faint blurred copy of the art; full-bleed art needs none
            val artFills = type != ContentType.PODCAST || squareFrame
            if (pinned == null && url != null && !broken && squareArt && !artFills) {
                key(url, loadKey) {
                    // why: a blur hides the detail, so the art is decoded at a thumbnail size and blurred once there, not on every frame (#486)
                    AsyncImage(
                        ImageRequest.Builder(context).data(url).size(BLUR_BACKDROP_PX).transformations(BACKDROP_BLUR).extensionSource(itemSource, url).build(),
                        null,
                        Modifier.fillMaxSize().mediaCorrection(),
                        contentScale = ContentScale.Crop,
                        alpha = if (watched) 0.15f else 0.35f,
                    )
                }
            }
            // why: keyed by the URL and the retry count so a retry builds a new request; Coil does not cache a failure
            if (pinned == null && url != null && !broken) {
                key(url, loadKey) {
                    when {
                        type == ContentType.PODCAST && !squareFrame -> CoverBesideWaveform(url, artAlpha, onError, Modifier.align(Alignment.Center).fillMaxHeight(0.78f), source = itemSource)
                        else -> AsyncImage(sourceImageModel(context, url, itemSource), null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop, alpha = artAlpha, onSuccess = { onLoaded(url) }, onError = { onError(it.result.throwable) })
                    }
                }
            }
            if (source != null || watched || membersOnly) {
                Row(Modifier.align(Alignment.TopStart).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (source != null) {
                        ExtensionIcon(source.name, source.icon, 20.dp, label = true)
                        source.alsoOn.forEach { ExtensionIcon(it.name, it.icon, 14.dp, label = true, description = stringResource(CoreRes.string.match_also_on, it.name)) }
                    }
                    if (membersOnly) MembersOnlyBadge()
                    if (watched) BadgeBox { BadgeIcon(Icons.Default.Check, stringResource(CoreRes.string.media_watched)) }
                }
            }
            val live = type == ContentType.LIVE
            if (downloaded || live || durationSeconds != null) {
                Row(Modifier.align(Alignment.TopEnd).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    if (downloaded) BadgeBox { BadgeIcon(Icons.Default.DownloadDone, stringResource(CoreRes.string.dlmenu_badge)) }
                    if (live) {
                        BadgeBox(color = MaterialTheme.colorScheme.errorContainer) { BadgeText(stringResource(CoreRes.string.media_live), MaterialTheme.colorScheme.onErrorContainer) }
                    } else if (durationSeconds != null && !series) {
                        BadgeBox { BadgeText(duration(durationSeconds)) }
                    }
                }
            }
            val family = badge ?: when {
                series -> if (seriesBadge) stringResource(CoreRes.string.series_badge) else null
                squareArt && typeBadge -> stringResource(typeLabel(type))
                else -> null
            }
            if (family != null) Badge(Alignment.BottomStart) { BadgeText(family) }
        }
        // why: the scrim is dense enough to cover the art where Compose draws no blur (Android before 12), and the badge stays sharp above it
        if (blurred) {
            Box(Modifier.matchParentSize().background(sfwScrim()))
            Box(Modifier.align(Alignment.Center)) { BadgeBox { Text(SFW_BADGE, style = MaterialTheme.typography.labelLarge, color = OnScrim) } }
        }
        // why: a tap ignores the source checks and the limiter; it is the way back from a failed image
        if (broken) {
            Box(Modifier.align(Alignment.Center)) {
                Tip(stringResource(CoreRes.string.a11y_media_thumbnail_retry)) {
                    IconButton(onClick = {
                        attempt = attempt.tapped()
                        loadKey++
                    }) {
                        Icon(Icons.Outlined.BrokenImage, stringResource(CoreRes.string.a11y_media_thumbnail_retry), tint = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

/** The badge over SFW mode's blur; the age mark is the same in every language. */
const val SFW_BADGE = "18+"

/** A screen's own entry in the item menu, listed above the shared ones. */
class ItemAction(val label: String, val icon: ImageVector, val enabled: Boolean = true, val onClick: () -> Unit)

@Composable
@ReadOnlyComposable
fun creatorLink(item: PlayItem): (() -> Unit)? {
    val shell = LocalShell.current
    // why: an entry's creator line names its series, so that is where it leads
    item.entry?.let { ref -> return { shell.nav.openSeries(SeriesRoute(item.source, ref.seriesId, ref.seriesTitle)) } }
    val id = item.creatorId ?: return null
    return { shell.nav.openChannel(ChannelRoute(item.source, id, item.creatorName)) }
}

/** Opens [ChannelListDialog] when an item has two or more channels (native co-authors or linked copies); otherwise falls back to [creatorLink]. */
@Composable
@ReadOnlyComposable
internal fun rememberItemChannelAction(item: PlayItem, targets: List<ChannelTarget>, onOpenDialog: (List<ChannelTarget>) -> Unit): (() -> Unit)? {
    if (item.entry != null) return creatorLink(item)
    return if (targets.size > 1) ({ onOpenDialog(targets) }) else creatorLink(item)
}

/** The words for [creatorLink]: the series for an entry, else the channel. */
@Composable
private fun creatorLinkLabel(item: PlayItem): String = stringResource(if (item.entry != null) CoreRes.string.series_open else CoreRes.string.channel_open)

private fun builtinName(b: BuiltinPlaylist): StringResource = when (b) {
    BuiltinPlaylist.LIKED -> CoreRes.string.playlists_liked
    BuiltinPlaylist.DISLIKED -> CoreRes.string.playlists_disliked
    BuiltinPlaylist.WATCH_LATER -> CoreRes.string.playlists_watch_later
}

/** Tells what an item action did, in the same words on every surface (lists and the player). [perform] runs the follow-up a notice offers. */
private suspend fun Notices.tell(f: ItemFeedback, blurred: Boolean, perform: suspend (ItemOffer) -> Unit, onQueue: (QueueChange) -> Unit) {
    when (f) {
        is ItemFeedback.Saved -> show(getString(CoreRes.string.playlists_saved, getString(builtinName(f.playlist))))

        ItemFeedback.DownloadAdded -> show(getString(CoreRes.string.dlmenu_added))

        is ItemFeedback.ChannelHidden -> show(getString(CoreRes.string.hidden_channels_hidden_notice, if (blurred) f.name.masked() else f.name))

        is ItemFeedback.Queued -> {
            val text = getString(
                when (f.change) {
                    QueueChange.ADDED -> CoreRes.string.feed_added_to_queue
                    QueueChange.PLAYING_NEXT -> CoreRes.string.feed_playing_next
                    QueueChange.MOVED_NEXT -> CoreRes.string.queue_moved_next
                    QueueChange.ALREADY_QUEUED -> CoreRes.string.queue_already
                    QueueChange.ALREADY_NEXT -> CoreRes.string.queue_already_next
                },
            )
            val undo = f.undo
            when {
                undo != null -> showSuspending(text, getString(CoreRes.string.player_undo), undo)
                f.change == QueueChange.ALREADY_QUEUED -> showSuspending(text, getString(CoreRes.string.feed_play_next)) { perform(ItemOffer.PlayNext) }
                else -> show(text)
            }
            onQueue(f.change)
        }

        is ItemFeedback.WatchQueued -> show(getString(if (f.direct) CoreRes.string.watch_queue_added else CoreRes.string.watch_queue_suggested))

        ItemFeedback.ChoosePlaylist, is ItemFeedback.Open -> Unit
    }
}

/**
 * Performs an action on [item] in [scope] and takes its feedback to [notices]: the item menu's Notices or the player's snackbar.
 * The playlist chooser opens through [choosePlaylist]; [onQueue] hears each queue change.
 */
@Composable
@ReadOnlyComposable
fun rememberPerform(
    actions: ItemActions,
    item: PlayItem,
    notices: Notices,
    scope: CoroutineScope,
    choosePlaylist: () -> Unit,
    onQueue: (QueueChange) -> Unit = {},
): (ItemOffer) -> Unit = rememberPerform(actions::perform, item, notices, scope, choosePlaylist, onQueue)

/** [rememberPerform] over [act], the `perform` of a ViewModel's [ItemMenuEvents]. */
@Composable
@ReadOnlyComposable
fun rememberPerform(
    act: suspend (PlayItem, ItemOffer) -> ItemFeedback?,
    item: PlayItem,
    notices: Notices,
    scope: CoroutineScope,
    choosePlaylist: () -> Unit,
    onQueue: (QueueChange) -> Unit = {},
): (ItemOffer) -> Unit {
    val uriHandler = LocalUriHandler.current
    val blurred = rememberVisibility(item) == ContentVisibility.BLUR
    suspend fun perform(a: ItemOffer) {
        when (val f = act(item, a)) {
            null -> Unit
            ItemFeedback.ChoosePlaylist -> choosePlaylist()
            is ItemFeedback.Open -> uriHandler.openWeb(f.url)
            else -> notices.tell(f, blurred, { perform(it) }, onQueue)
        }
    }
    return { a -> scope.launch { perform(a) } }
}

/** The words and icon an item action goes by, in the item menu. */
fun offerLook(a: ItemOffer, paged: Boolean = false): Pair<StringResource, ImageVector> = when (a) {
    ItemOffer.HideChannel -> CoreRes.string.hidden_channels_hide to Icons.Default.VisibilityOff

    is ItemOffer.Builtin -> when (a.playlist) {
        BuiltinPlaylist.LIKED -> if (a.on) CoreRes.string.playlists_unlike to Icons.Default.ThumbUp else CoreRes.string.playlists_like to Icons.Outlined.ThumbUp

        BuiltinPlaylist.DISLIKED -> if (a.on) CoreRes.string.playlists_undislike to Icons.Default.ThumbDown else CoreRes.string.playlists_dislike to Icons.Outlined.ThumbDown

        BuiltinPlaylist.WATCH_LATER ->
            if (a.on) CoreRes.string.playlists_watch_later_remove to Icons.Default.WatchLater else CoreRes.string.playlists_watch_later_add to Icons.Outlined.WatchLater
    }

    ItemOffer.SaveToPlaylist -> CoreRes.string.playlists_save_to to Icons.Default.BookmarkAdd

    // why: a chapter is read, not watched
    is ItemOffer.Watched -> when {
        paged -> if (a.on) CoreRes.string.item_mark_unread to Icons.Default.VisibilityOff else CoreRes.string.item_mark_read to Icons.Default.Visibility
        a.on -> CoreRes.string.history_mark_unwatched to Icons.Default.VisibilityOff
        else -> CoreRes.string.history_mark_watched to Icons.Default.Visibility
    }

    ItemOffer.PlayNext -> CoreRes.string.feed_play_next to Icons.AutoMirrored.Filled.PlaylistPlay

    is ItemOffer.Queue -> if (a.on) CoreRes.string.queue_remove to Icons.Default.PlaylistRemove else CoreRes.string.feed_add_to_queue to Icons.AutoMirrored.Filled.PlaylistAdd

    is ItemOffer.Download -> if (a.audioOnly) CoreRes.string.dlmenu_download_audio to Icons.Default.Headphones else CoreRes.string.dlmenu_download to Icons.Default.Download

    ItemOffer.OpenInBrowser -> CoreRes.string.feed_open_in_browser to Icons.AutoMirrored.Filled.OpenInNew

    is ItemOffer.WatchQueue -> (if (a.direct) CoreRes.string.watch_queue_add else CoreRes.string.watch_queue_suggest) to Icons.AutoMirrored.Filled.PlaylistAdd
}

/** [rememberPerform] with the app's notices and the queue button's pulse; the playlist chooser opens through [choosePlaylist]. */
@Composable
fun rememberItemPerform(actions: ItemActions, item: PlayItem, choosePlaylist: () -> Unit): (ItemOffer) -> Unit = rememberItemPerform(actions::perform, item, choosePlaylist)

/** [rememberItemPerform] over [act], the `perform` of a ViewModel's [ItemMenuEvents]. */
@Composable
fun rememberItemPerform(act: suspend (PlayItem, ItemOffer) -> ItemFeedback?, item: PlayItem, choosePlaylist: () -> Unit): (ItemOffer) -> Unit {
    val queueFeedback = LocalQueueFeedback.current
    return rememberPerform(act, item, LocalNotices.current, rememberCoroutineScope(), choosePlaylist) { change ->
        when (change) {
            QueueChange.ADDED, QueueChange.PLAYING_NEXT -> queueFeedback.pulse(plusOne = true)
            QueueChange.MOVED_NEXT -> queueFeedback.pulse(plusOne = false)
            QueueChange.ALREADY_QUEUED, QueueChange.ALREADY_NEXT -> Unit
        }
    }
}

/** The channel's picture on a card: [url] when the source gave one, else the name's initial. */
class CreatorAvatar(val url: String?)

/**
 * The one item menu: a bottom sheet on touch layouts and a 360dp card at the pointer otherwise. A header with the thumbnail, title and channel, a row of quick actions,
 * then [extra] and the rest of what [menu] (a ViewModel's `ItemActions.menuEvents`) offers as rows. [blurred] masks the header of an item whose own rating would not.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    item: PlayItem,
    menu: ItemMenuEvents,
    extra: List<ItemAction> = emptyList(),
    queueActions: Boolean = true,
    creatorLink: Boolean = true,
    menuSection: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
    copies: List<FeedItem> = emptyList(),
    blurred: Boolean = false,
) {
    val masked = blurred || rememberVisibility(item) == ContentVisibility.BLUR
    val targets = remember(item, copies) { item.channelTargets(copies) }
    var channelsDialog by remember(item.source, item.itemId) { mutableStateOf<List<ChannelTarget>?>(null) }
    val channel = if (creatorLink) rememberItemChannelAction(item, targets) { channelsDialog = it } else null
    val channelName = remember(targets, item.creatorName) {
        targets.map { it.creator }.channelLabel().ifEmpty { item.creatorName.orEmpty() }.ifEmpty { null }
    }
    var saving by remember { mutableStateOf(false) }
    val perform = rememberItemPerform(menu.perform, item) { saving = true }
    val context = ItemContext.Menu(queueActions, creatorLink)
    val touch = !LocalShell.current.rail || !LocalDesktop.current
    var variantsOpen by remember { mutableStateOf(false) }
    val titleLanguages = LocalTitleLanguages.current
    val itemKey = titleLanguageKey(item.source, item.itemId)
    val picked by remember(titleLanguages, itemKey) { titleLanguages?.picked(itemKey) ?: flowOf<String?>(null) }.collectAsStateWithLifecycle(null)
    val pickedTitle by remember(titleLanguages, itemKey) { titleLanguages?.pickedTitle(itemKey) ?: flowOf<String?>(null) }.collectAsStateWithLifecycle(null)
    var cardTitles by remember(item.source, item.itemId) { mutableStateOf<CardTitleMenu?>(null) }
    LaunchedEffect(expanded, titleLanguages, item, picked, pickedTitle) {
        cardTitles = if (expanded && titleLanguages != null) titleLanguages.cardMenu(item) else null
    }
    val showOriginal: () -> Unit = {
        val t = cardTitles
        if (titleLanguages != null && t?.originalLanguage != null) titleLanguages.pickTitle(itemKey, t.originalLanguage, t.originalTitle)
    }
    val showTranslation: () -> Unit = {
        val t = cardTitles
        if (titleLanguages != null && t != null) {
            if (t.translationLanguage != null) titleLanguages.pickTitle(itemKey, t.translationLanguage, t.translationTitle) else titleLanguages.pickTitle(itemKey, null, null)
        }
    }
    val run: (ItemOffer) -> Unit = {
        onDismiss()
        perform(it)
    }
    if (expanded) {
        // why: read only while the menu is open; every card holds two closed menus, which ran the item's queries per card while scrolling (#434)
        val offered by remember(menu, item, context) { menu.offered(item, context) }.collectAsStateWithLifecycle(remember(menu, item, context) { menu.offeredNow(item, context) })
        val titles = cardTitles
        if (touch) {
            ModalBottomSheet(onDismiss) {
                ItemMenuBody(item, masked, extra, channel, channelName, offered, onDismiss, run, Modifier.padding(bottom = Spacing.xxl), menuSection, titles, showOriginal, showTranslation, onThumbnails = { variantsOpen = true })
            }
        } else {
            DropdownMenu(true, onDismiss, shape = MaterialTheme.shapes.extraLarge) {
                ItemMenuBody(item, masked, extra, channel, channelName, offered, onDismiss, run, Modifier.width(360.dp), menuSection, titles, showOriginal, showTranslation, onThumbnails = { variantsOpen = true })
            }
        }
    }
    if (saving) SaveToPlaylistScreen(item) { saving = false }
    if (variantsOpen) ThumbnailVariantsScreen(item, onDismiss = { variantsOpen = false })
    channelsDialog?.let { ChannelListScreen(it, onDismiss = { channelsDialog = null }) }
}

private fun ItemOffer.isVoteOrDownload() = this is ItemOffer.Download ||
    (this is ItemOffer.Builtin && (playlist == BuiltinPlaylist.LIKED || playlist == BuiltinPlaylist.DISLIKED))

private fun ItemOffer.isQuick() = this is ItemOffer.PlayNext || this is ItemOffer.Queue || this is ItemOffer.SaveToPlaylist ||
    (this is ItemOffer.Builtin && playlist == BuiltinPlaylist.WATCH_LATER)

@Composable
private fun ItemMenuBody(
    item: PlayItem,
    blurred: Boolean,
    extra: List<ItemAction>,
    channel: (() -> Unit)?,
    channelName: String?,
    offered: List<ItemOffer>,
    onDismiss: () -> Unit,
    run: (ItemOffer) -> Unit,
    modifier: Modifier,
    menuSection: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)?,
    cardTitles: CardTitleMenu?,
    onShowOriginal: () -> Unit,
    onShowTranslation: () -> Unit,
    onThumbnails: () -> Unit,
) {
    val shown = rememberBranded(item)
    val context = LocalPlatformContext.current
    val title = rememberCardTitle(item, shown.title)
    val blurredLabel = stringResource(CoreRes.string.sfw_blurred)
    val quick = listOfNotNull(
        offered.firstOrNull { it is ItemOffer.PlayNext },
        offered.firstOrNull { it is ItemOffer.Queue },
        offered.firstOrNull { it is ItemOffer.Builtin && it.playlist == BuiltinPlaylist.WATCH_LATER },
        offered.firstOrNull { it is ItemOffer.SaveToPlaylist },
    )
    Column(modifier) {
        Row(Modifier.padding(Spacing.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(Modifier.size(if (item.type.readable) 36.dp else 96.dp, 54.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                shown.thumbnail?.let { AsyncImage(sourceImageModel(context, it, item.source), null, Modifier.fillMaxSize().sfwBlur(blurred, 24.dp), contentScale = ContentScale.Crop) }
                if (blurred) Box(Modifier.matchParentSize().background(sfwScrim()))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (blurred) title.masked() else title,
                    if (blurred) Modifier.clearAndSetSemantics { contentDescription = blurredLabel }.sfwBlur(true) else Modifier,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleSmall,
                )
                channelName?.let { name ->
                    val open = channel
                    val link = if (open != null) {
                        Modifier.clickable(onClickLabel = creatorLinkLabel(item), role = Role.Button) {
                            onDismiss()
                            open()
                        }
                    } else {
                        Modifier
                    }
                    Text(
                        if (blurred) name.masked() else name,
                        link.sfwBlur(blurred),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (open != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (quick.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs), horizontalArrangement = Arrangement.SpaceEvenly) {
                quick.forEach { QuickAction(it, run) }
            }
        }
        VoteAndDownload(offered, run)
        HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
        menuSection?.let {
            it(onDismiss)
            HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
        }
        cardTitles?.let { t ->
            if (t.showOriginal) {
                MenuRow(stringResource(CoreRes.string.title_language_show_original), Icons.Default.Translate) {
                    onDismiss()
                    onShowOriginal()
                }
            }
            if (t.showTranslation) {
                MenuRow(stringResource(CoreRes.string.title_language_show_translation), Icons.Default.Translate) {
                    onDismiss()
                    onShowTranslation()
                }
            }
        }
        extra.forEach { x ->
            MenuRow(x.label, x.icon, x.enabled) {
                onDismiss()
                x.onClick()
            }
        }
        // why: the dialog shows the pictures that the blur covers
        if (!blurred) {
            MenuRow(stringResource(CoreRes.string.thumbnails_title), Icons.Default.Image) {
                onDismiss()
                onThumbnails()
            }
        }
        if (channel != null && channelName == null) {
            MenuRow(creatorLinkLabel(item), Icons.Default.AccountCircle) {
                onDismiss()
                channel()
            }
        }
        offered.filterNot { it.isQuick() || it.isVoteOrDownload() }.forEach { a ->
            val (label, icon) = offerLook(a, item.type.readable)
            MenuRow(stringResource(label), icon, a !is ItemOffer.Download || a.enabled) { run(a) }
        }
    }
}

private val ActionHeight = 40.dp

/**
 * One row: Like and Dislike as a connected group of icon-only toggles, then Download as a split button (audio only behind its arrow) filling the rest.
 * Each button carries the offer's full label from [offerLook] as description and tooltip; toggles are checked while the item is in that playlist.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun VoteAndDownload(offered: List<ItemOffer>, run: (ItemOffer) -> Unit) {
    val votes = listOf(BuiltinPlaylist.LIKED, BuiltinPlaylist.DISLIKED).mapNotNull { p -> offered.firstOrNull { it is ItemOffer.Builtin && it.playlist == p } as? ItemOffer.Builtin }
    val downloads = offered.filterIsInstance<ItemOffer.Download>()
    val full = downloads.firstOrNull { !it.audioOnly }
    val audio = downloads.firstOrNull { it.audioOnly }
    if (votes.isEmpty() && full == null && audio == null) return
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (votes.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                val colors = ToggleButtonDefaults.tonalToggleButtonColors()
                votes.forEachIndexed { i, v ->
                    val (label, icon) = offerLook(v)
                    val shapes = when {
                        votes.size == 1 -> ToggleButtonDefaults.shapes()
                        i == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        else -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    }
                    val description = stringResource(label)
                    Tip(description) {
                        ToggleButton(
                            v.on,
                            { run(v) },
                            Modifier.height(ActionHeight).semantics { contentDescription = description },
                            shapes = shapes,
                            colors = colors,
                            contentPadding = PaddingValues(horizontal = Spacing.md),
                        ) { Icon(icon, null, Modifier.size(ButtonDefaults.IconSize)) }
                    }
                }
            }
        }
        val weight = Modifier.weight(1f)
        when {
            full != null && audio != null -> DownloadSplit(full, audio, weight, run)

            else -> (full ?: audio)?.let { d ->
                val (label, icon) = offerLook(d)
                val text = stringResource(label)
                FilledTonalButton({ run(d) }, weight.height(ActionHeight), enabled = d.enabled) {
                    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text, maxLines = 1)
                }
            }
        }
    }
}

/** "Download" as the tonal leading button; the trailing arrow opens a small menu with the audio-only offer. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DownloadSplit(full: ItemOffer.Download, audio: ItemOffer.Download, modifier: Modifier, run: (ItemOffer) -> Unit) {
    var more by remember { mutableStateOf(false) }
    val (_, fullIcon) = offerLook(full)
    val (_, audioIcon) = offerLook(audio)
    val moreText = stringResource(CoreRes.string.item_menu_more_downloads)
    Box(modifier) {
        SplitButtonLayout(
            leadingButton = {
                SplitButtonDefaults.TonalLeadingButton({ run(full) }, Modifier.height(ActionHeight), enabled = full.enabled) {
                    Icon(fullIcon, null, Modifier.size(SplitButtonDefaults.LeadingIconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(CoreRes.string.dlmenu_download), maxLines = 1)
                }
            },
            trailingButton = {
                // why: the menu is anchored under the arrow that opens it
                Box {
                    Tip(moreText) {
                        SplitButtonDefaults.TonalTrailingButton(more, { more = it }, Modifier.height(ActionHeight).semantics { contentDescription = moreText }, enabled = audio.enabled) {
                            SplitArrow(more)
                        }
                    }
                    DropdownMenu(more, { more = false }) {
                        MenuRow(stringResource(CoreRes.string.item_menu_audio_only), audioIcon, audio.enabled) {
                            more = false
                            run(audio)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MenuRow(label: String, icon: ImageVector, enabled: Boolean = true, onClick: () -> Unit) = DropdownMenuItem({ Text(label) }, onClick, leadingIcon = { Icon(icon, null) }, enabled = enabled)

/** A big round tonal button with a short label; it is one click target named by the action's full label, and lit when the action is on. */
@Composable
private fun QuickAction(a: ItemOffer, run: (ItemOffer) -> Unit) {
    val (label, icon) = offerLook(a)
    val on = (a is ItemOffer.Queue && a.on) || (a is ItemOffer.Builtin && a.on)
    val short = stringResource(
        when (a) {
            is ItemOffer.PlayNext -> CoreRes.string.item_menu_play_next
            is ItemOffer.Queue -> if (a.on) CoreRes.string.item_menu_queued else CoreRes.string.item_menu_queue
            is ItemOffer.Builtin -> CoreRes.string.item_menu_later
            else -> CoreRes.string.item_menu_save
        },
    )
    val full = stringResource(label)
    Column(
        Modifier.width(72.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { run(a) }.padding(vertical = Spacing.xs)
            .semantics(mergeDescendants = true) {
                contentDescription = full
                selected = on
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Text(short, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Where an item's menu is open: under the overflow button, or at the pointer after a right-click or long-press. */
internal class MenuState {
    var atButton by mutableStateOf(false)
    var atPointer by mutableStateOf(false)
    var anchor by mutableStateOf(Offset.Zero)
    var lastPress = Offset.Zero
    fun openAt(position: Offset) {
        anchor = position
        atPointer = true
    }
}

/** Click plays, long-press and right-click open the menu where the pointer is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.mediaGestures(menu: MenuState, interaction: MutableInteractionSource, onClick: (() -> Unit)?, onSelect: (() -> Unit)? = null): Modifier {
    val select by rememberUpdatedState(onSelect)
    val tracked = pointerInput(menu) {
        awaitEachGesture {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type != PointerEventType.Press) return@awaitEachGesture
            menu.lastPress = e.changes.first().position
            if (e.buttons.isSecondaryPressed) {
                e.changes.forEach { it.consume() }
                select?.invoke() ?: menu.openAt(menu.lastPress)
            }
        }
    }
    return if (onClick != null) {
        tracked.combinedClickable(
            interactionSource = interaction,
            indication = androidx.compose.foundation.LocalIndication.current,
            onClickLabel = stringResource(CoreRes.string.player_play),
            onLongClickLabel = stringResource(CoreRes.string.common_more),
            onLongClick = { select?.invoke() ?: menu.openAt(menu.lastPress) },
            onClick = onClick,
        )
    } else {
        tracked.pointerInput(menu) { detectTapGestures(onLongPress = { select?.invoke() ?: menu.openAt(it) }) }
    }
}

@Composable
internal fun PointerMenu(menu: MenuState, content: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit) {
    // why: a zero-size anchor at the pointer makes the popup open there instead of under the whole row
    Box(Modifier.offset { IntOffset(menu.anchor.x.toInt(), menu.anchor.y.toInt()) }) { content(menu.atPointer) { menu.atPointer = false } }
}

// why: its own click target, so a click on the creator does not also play the item; screen readers get the card's custom action instead, so the node is cleared
@Composable
internal fun Modifier.channelClick(item: PlayItem, open: (() -> Unit)?): Modifier {
    val cleared = clearAndSetSemantics {}
    if (open == null) return cleared
    return cleared.clickable(onClickLabel = creatorLinkLabel(item), onClick = open)
}

@Composable
fun hoverTone(interaction: MutableInteractionSource): Color {
    val hovered by interaction.collectIsHoveredAsState()
    val target = if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent
    val animated = animateColorAsState(target).value
    return if (reduceMotion()) target else animated
}

/** What a screen reader says for a card or row: the non-empty parts, comma-separated. */
@Composable
fun mediaDescription(title: String, meta: String?, durationSeconds: Long?, live: Boolean, watched: Boolean, downloaded: Boolean, status: String?): String = listOfNotNull(
    title,
    meta,
    if (live) stringResource(CoreRes.string.a11y_media_live) else durationSeconds?.let(::duration),
    if (watched) stringResource(CoreRes.string.media_watched) else null,
    if (downloaded) stringResource(CoreRes.string.dlmenu_badge) else null,
    status,
).joinToString(", ")

@Composable
internal fun Modifier.mediaSemantics(item: PlayItem, title: String, meta: String?, status: String?, watched: Boolean, downloaded: Boolean, menu: MenuState, clickable: Boolean, openChannel: (() -> Unit)?, selected: Boolean? = null, moves: List<CustomAccessibilityAction> = emptyList()): Modifier {
    val description = mediaDescription(title, meta, item.durationSeconds, item.type == ContentType.LIVE, watched, downloaded, status ?: if (item.kind == ItemKind.SERIES) stringResource(CoreRes.string.series_badge) else null)
    val channelLabel = creatorLinkLabel(item)
    val moreLabel = stringResource(CoreRes.string.a11y_media_more)
    return semantics(mergeDescendants = true) {
        contentDescription = description
        if (selected != null) this.selected = selected
        if (clickable) role = Role.Button
        customActions = listOfNotNull(
            openChannel?.let { open ->
                CustomAccessibilityAction(channelLabel) {
                    open()
                    true
                }
            },
            CustomAccessibilityAction(moreLabel) {
                menu.atButton = true
                true
            },
        ) + moves
    }
}

/**
 * Grid card of [ui]: artwork over a two-line title and one meta line, its menu doing what [menu] says. [large] is the single wide card; [compact] hides the
 * overflow button (the menu stays on long-press and right-click). The line under the title says how far it is watched, or how far a [progress] being
 * transferred is, which takes its place. With [beside], a 2:3 cover sits beside the series
 * title, one line per fact and the creator, in a card as tall as a video card. In a justified row [cell] sizes the artwork.
 */
@Composable
fun MediaCard(
    ui: MediaItemUi,
    menu: ItemMenuEvents,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    meta: String? = creatorLine(ui.item),
    status: String? = null,
    statusColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    compact: Boolean = false,
    large: Boolean = false,
    progress: Float? = null,
    indeterminate: Boolean = false,
    actions: List<ItemAction> = emptyList(),
    queueActions: Boolean = true,
    creatorLink: Boolean = true,
    badge: String? = null,
    source: SourceBadge? = null,
    creatorAvatar: CreatorAvatar? = null,
    shape: CardShape = ui.item.cardShape,
    /** The cover of the item's work, drawn in place of the item's own thumbnail; the menu still acts on the item as it is. */
    art: String? = null,
    beside: List<CardFact>? = null,
    copies: List<FeedItem> = emptyList(),
    largeAvatar: Boolean = false,
    cell: JustifiedCell? = null,
    /** Stands in for the item's own title: the name of the work on a card that puts the entry in [meta]. */
    title: String? = null,
    /** Whether a series' cover says so; a list that holds only comics and books leaves it off. A screen reader hears it all the same. */
    seriesBadge: Boolean = true,
) {
    val item = ui.item
    val watched = ui.status.watched
    val downloaded = ui.status.downloaded
    val pinned = ui.pinnedThumbnail
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val blurredLabel = stringResource(CoreRes.string.sfw_blurred)
    val small = if (large) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall
    val tap = onClick
    val shown = rememberBranded(item)
    val displayTitle = title ?: rememberCardTitle(item, shown.title)
    val candidates = rememberThumbnailCandidates(item, shape, art)
    val menuState = remember { MenuState() }
    val interaction = remember { MutableInteractionSource() }
    val far = howFar(ui, progress, indeterminate)
    val line = far.lead(meta)
    // why: a transfer's bar goes with the words about it, a watch's with the line under the title
    val barOnStatus = status != null && (line == null || progress != null || indeterminate)
    val titleStyle = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall
    val targets = remember(item, copies) { item.channelTargets(copies) }
    var channelsDialog by remember(item.source, item.itemId) { mutableStateOf<List<ChannelTarget>?>(null) }
    val openChannel = if (creatorLink) rememberItemChannelAction(item, targets) { channelsDialog = it } else null

    @Composable fun TitleRow(title: String, modifier: Modifier = Modifier) = Row(modifier) {
        // why: a portrait or square card reserves both title lines so cards in a row end at the same height; a landscape card, a card in a single column (largeAvatar) and one in a justified row, whose artwork lines up, keep their one-line minimum
        Text(if (blurred) title.masked() else title, Modifier.weight(1f).clearAndSetSemantics {}.sfwBlur(blurred), style = titleStyle, minLines = if (shape == CardShape.LANDSCAPE || largeAvatar || cell != null) 1 else 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!compact) {
            CardMenuSlot(stringResource(CoreRes.string.common_more), cell?.inset ?: Spacing.sm, { menuState.atButton = true }) {
                ItemMenu(menuState.atButton, { menuState.atButton = false }, item, menu, actions, queueActions, creatorLink, copies = copies)
            }
        }
    }
    Box(modifier.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased).background(hoverTone(interaction)).mediaGestures(menuState, interaction, tap).mediaSemantics(item, if (blurred) blurredLabel else displayTitle, if (blurred) null else line, status ?: badge, watched, downloaded, menuState, tap != null, openChannel)) {
        if (beside != null) {
            BoxWithConstraints(Modifier.padding(Spacing.sm)) {
                // why: as tall as a video card in the same row (16:9 artwork, the gap, two title lines and the meta line), so a row mixing both stays even
                val text = with(LocalDensity.current) { (titleStyle.lineHeight * 2).toDp() + small.lineHeight.toDp() } + Spacing.sm + 2.dp
                val h = maxWidth * (9f / 16f) + text
                Row(Modifier.height(h)) {
                    Thumbnail(candidates, item.type, Modifier.height(h).width(h * CardShape.PORTRAIT.aspect).testTag("card-thumb"), item.durationSeconds, watched, downloaded, badge = badge, source = source, membersOnly = item.membersOnly, series = item.kind == ItemKind.SERIES, seriesBadge = seriesBadge, aspect = CardShape.PORTRAIT.aspect, itemSource = item.source, decorative = true, pinned = pinned, blurred = blurred)
                    Column(Modifier.weight(1f).padding(start = Spacing.md)) {
                        TitleRow(item.entry?.seriesTitle ?: displayTitle)
                        Column(Modifier.padding(top = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            beside.forEachIndexed { i, fact ->
                                ProgressLine(far.fraction.takeIf { i == 0 }) { CardFactLine(fact.icon, if (blurred) fact.text.masked() else fact.text, small, Modifier.clearAndSetSemantics {}.sfwBlur(blurred)) }
                            }
                            targets.map { it.creator }.channelLabel().ifEmpty { item.creatorName.orEmpty() }.takeIf { it.isNotEmpty() }?.let {
                                CardFactLine(Icons.Outlined.Person, if (blurred) it.masked() else it, small, Modifier.channelClick(item, openChannel).sfwBlur(blurred))
                            }
                        }
                        if (status != null) Text(status, Modifier.padding(top = Spacing.xs).clearAndSetSemantics {}, style = small, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (beside.isEmpty()) ProgressLine(far.fraction, indeterminate = far.indeterminate)
                    }
                }
            }
        } else {
            Column(Modifier.padding(horizontal = cell?.inset ?: Spacing.sm, vertical = Spacing.sm)) {
                Thumbnail(candidates, item.type, Modifier.fillMaxWidth().testTag("card-thumb"), item.durationSeconds, watched, downloaded, badge = badge, source = source, membersOnly = item.membersOnly, series = item.kind == ItemKind.SERIES, seriesBadge = seriesBadge, aspect = shape.aspect, itemSource = item.source, decorative = true, pinned = pinned, blurred = blurred, height = cell?.height)
                Row(Modifier.padding(top = Spacing.sm)) {
                    val creatorName = item.creatorName
                    // why: a compact card, or a narrow one of a justified row, has no room beside its title for a picture
                    if (creatorAvatar != null && creatorName != null && !compact && cell?.roomy != false) CardAvatar(creatorName, creatorAvatar, Modifier.padding(end = Spacing.sm), size = if (largeAvatar) Sizes.avatar else 28.dp, source = item.source)
                    Column(Modifier.weight(1f)) {
                        TitleRow(displayTitle)
                        if (line != null) {
                            ProgressLine(far.fraction.takeUnless { barOnStatus }, Modifier.padding(top = 2.dp), far.indeterminate && !barOnStatus) {
                                Text(if (blurred) line.masked() else line, Modifier.channelClick(item, openChannel).sfwBlur(blurred), style = small, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (status != null) {
                            ProgressLine(far.fraction.takeIf { barOnStatus }, indeterminate = far.indeterminate && barOnStatus) {
                                Text(status, Modifier.clearAndSetSemantics {}, style = small, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (line == null && status == null) ProgressLine(far.fraction, Modifier.padding(top = 2.dp), far.indeterminate)
                    }
                }
            }
        }
        PointerMenu(menuState) { expanded, dismiss -> ItemMenu(expanded, dismiss, item, menu, actions, queueActions, creatorLink, copies = copies) }
    }
    channelsDialog?.let { ChannelListScreen(it, onDismiss = { channelsDialog = null }) }
}

/** How far a card is: the [fraction] of its bar, and what is [left] of a timed item begun. */
private class HowFar(val fraction: Float?, val indeterminate: Boolean, val left: String?) {
    /** The line under the title: what is left, then [meta]. */
    fun lead(meta: String?): String? = listOfNotNull(left, meta).joinToString(" · ").ifEmpty { null }
}

/** A [transfer]'s progress takes the place of the watch progress. */
@Composable
private fun howFar(ui: MediaItemUi, transfer: Float?, indeterminate: Boolean): HowFar {
    val begun = if (transfer == null && !indeterminate) begunFraction(ui.status.progress, ui.status.watched) else null
    val left = remainingMillis(ui.item.type, ui.item.durationSeconds, begun)?.let { timeLeftText(it) }
    return HowFar(transfer ?: begun, indeterminate, left)
}

private val MENU_SLOT = 20.dp
private val MENU_TARGET = 48.dp
private val MENU_STATE_LAYER = 40.dp

/** How far under the top of its title a grid card's menu button takes taps. */
internal val CardMenuReach: Dp = (MENU_SLOT + MENU_TARGET) / 2

/** A grid card's menu button beside its title, with [menu] anchored to it; [inset] is the room between the slot's end and the card's edge. */
// why: the slot is one title line tall, so the 48dp button lines up with the title without stretching the card
@Composable
internal fun CardMenuSlot(label: String, inset: Dp, onClick: () -> Unit, menu: @Composable () -> Unit) = Box(Modifier.padding(start = Spacing.xs).size(MENU_SLOT), contentAlignment = Alignment.Center) {
    val interaction = remember { MutableInteractionSource() }
    // why: the card's shape cuts what sticks out of it, so the button moves in by that much while its icon and state layer stay on the artwork's edge
    val shift = ((MENU_TARGET - MENU_SLOT) / 2 - inset).coerceAtLeast(0.dp)
    Tip(label, TooltipAnchorPosition.Below) {
        Box(Modifier.offset(x = -shift).requiredSize(MENU_TARGET).clickable(interaction, indication = null, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MoreVert, label, Modifier.offset(x = shift).indication(interaction, ripple(bounded = false, radius = MENU_STATE_LAYER / 2)), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    menu()
}

/** One fact about an item, shown behind its [icon] on a line of its own (a comic chapter's place and page). */
class CardFact(val icon: ImageVector, val text: String)

@Composable
private fun CardFactLine(icon: ImageVector, text: String, style: TextStyle, modifier: Modifier = Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
    Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/**
 * List row of [ui]: artwork, a two-line title, a meta line and an optional [status] line, its menu doing what [menu] says; [trailing] sits before the overflow
 * button. [large] is the card-like row of a wide list ([GridLayout.cardRows]). The line under the title says how far it is watched, or how far a
 * [progress] being transferred is, which takes its place.
 */
@Composable
// why: the row is a list item or a card, never both, and the slot keeps no state of its own
@Suppress("ContentSlotReused")
fun MediaRow(
    ui: MediaItemUi,
    menu: ItemMenuEvents,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    meta: String? = creatorLine(ui.item),
    metaLeading: (@Composable () -> Unit)? = null,
    status: String? = null,
    statusColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    progress: Float? = null,
    indeterminate: Boolean = false,
    actions: List<ItemAction> = emptyList(),
    queueActions: Boolean = true,
    creatorLink: Boolean = true,
    badge: String? = null,
    /** Said after the row's state to a screen reader, for what [trailing] draws without semantics of its own. */
    note: String? = null,
    source: SourceBadge? = null,
    thumbnail: Dp = Sizes.rowThumbnail,
    large: Boolean = false,
    creatorAvatar: CreatorAvatar? = null,
    /** The artwork's shape; a square or portrait cover is as wide as keeps a 16:9 frame's height. */
    shape: CardShape = ui.item.cardShape,
    /** The cover of the item's work, drawn in place of the item's own thumbnail; the menu still acts on the item as it is. */
    art: String? = null,
    /** Takes the artwork's place (a chapter's number). */
    leading: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
    /** Long press and right click call this instead of opening the menu (a chapter list starts a selection); [selected] marks the row in one. */
    onSelect: (() -> Unit)? = null,
    selected: Boolean? = null,
    /** Extra rows in the item menu, under the quick actions (a chapter's translations). */
    menuSection: (@Composable ColumnScope.(dismiss: () -> Unit) -> Unit)? = null,
    /** Accessibility actions that move the row ([moveActions]), after the row's own. */
    moveActions: List<CustomAccessibilityAction> = emptyList(),
    copies: List<FeedItem> = emptyList(),
    /** Whether a series' cover says so; a list that holds only comics and books leaves it off. A screen reader hears it all the same. */
    seriesBadge: Boolean = true,
) {
    val item = ui.item
    val watched = ui.status.watched
    val downloaded = ui.status.downloaded
    val pinned = ui.pinnedThumbnail
    val visibility = rememberVisibility(item)
    if (visibility == ContentVisibility.HIDE) return
    val blurred = visibility == ContentVisibility.BLUR
    val blurredLabel = stringResource(CoreRes.string.sfw_blurred)
    val tap = onClick
    val shown = rememberBranded(item)
    val displayTitle = rememberCardTitle(item, shown.title)
    val candidates = rememberThumbnailCandidates(item, shape, art)
    val menuState = remember { MenuState() }
    val interaction = remember { MutableInteractionSource() }
    val far = howFar(ui, progress, indeterminate)
    val line = far.lead(meta)
    val barOnStatus = status != null && (line == null || progress != null || indeterminate)
    val type = MaterialTheme.typography
    val small = if (large) type.bodyMedium else type.bodySmall
    val cardModifier = if (large) Modifier.clip(MaterialTheme.shapes.largeIncreased).contrastOutline(MaterialTheme.shapes.largeIncreased) else Modifier
    val targets = remember(item, copies) { item.channelTargets(copies) }
    var channelsDialog by remember(item.source, item.itemId) { mutableStateOf<List<ChannelTarget>?>(null) }
    val openChannel = if (creatorLink) rememberItemChannelAction(item, targets) { channelsDialog = it } else null
    Box(modifier.fillMaxWidth().then(cardModifier).background(hoverTone(interaction)).mediaGestures(menuState, interaction, tap, onSelect).mediaSemantics(item, if (blurred) blurredLabel else displayTitle, if (blurred) null else line, listOfNotNull(status ?: badge, note).joinToString(", ").ifEmpty { null }, watched, downloaded, menuState, tap != null, openChannel, selected, moveActions)) {
        val thumb: @Composable () -> Unit = {
            Thumbnail(candidates, item.type, Modifier.width(rowThumbnailWidth(thumbnail, shape)).testTag("row-thumb"), item.durationSeconds, watched, downloaded, badge = badge, source = source, membersOnly = item.membersOnly, series = item.kind == ItemKind.SERIES, seriesBadge = seriesBadge, aspect = shape.aspect, itemSource = item.source, decorative = true, pinned = pinned, blurred = blurred)
        }
        val overflow: @Composable () -> Unit = {
            Box {
                IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more), { menuState.atButton = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                ItemMenu(menuState.atButton, { menuState.atButton = false }, item, menu, actions, queueActions, creatorLink, menuSection, copies = copies)
            }
        }
        // why: a large row is a card with its artwork and creator avatar on top, which a list item's centred slots don't lay out; the list rows are Material list items
        if (!large) {
            ListItem(
                headlineContent = { Text(if (blurred) displayTitle.masked() else displayTitle, Modifier.clearAndSetSemantics {}.sfwBlur(blurred), style = type.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.padding(horizontal = (LocalGridMargin.current - Spacing.lg).coerceAtLeast(0.dp)),
                supportingContent = if (line == null && status == null && far.fraction == null && !far.indeterminate) {
                    null
                } else {
                    (
                        {
                            Column {
                                if (line != null) {
                                    ProgressLine(far.fraction.takeUnless { barOnStatus }, indeterminate = far.indeterminate && !barOnStatus) {
                                        MetaLine(metaLeading) { Text(if (blurred) line.masked() else line, Modifier.channelClick(item, openChannel).sfwBlur(blurred), style = small, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    }
                                }
                                if (status != null) {
                                    ProgressLine(far.fraction.takeIf { barOnStatus }, indeterminate = far.indeterminate && barOnStatus) {
                                        Text(status, Modifier.clearAndSetSemantics {}, style = small, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (line == null && status == null) ProgressLine(far.fraction, indeterminate = far.indeterminate)
                            }
                        }
                        )
                },
                leadingContent = leading ?: thumb,
                // why: the overflow button's own 12dp inset completes the end gutter, so it shifts out of the item's 16dp end padding
                trailingContent = {
                    Row(Modifier.offset(x = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
                        trailing()
                        overflow()
                    }
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        } else {
            Row(
                Modifier.padding(start = Spacing.sm, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm),
                verticalAlignment = Alignment.Top,
            ) {
                (leading ?: thumb)()
                // why: only a card-like row has room for a picture; the edge-to-edge rows of a phone list stay as they were
                val creatorName = item.creatorName
                val avatarShown = creatorAvatar != null && creatorName != null
                if (creatorAvatar != null && creatorName != null) CardAvatar(creatorName, creatorAvatar, Modifier.padding(start = Spacing.lg, top = Spacing.xs), source = item.source)
                Column(Modifier.weight(1f).padding(start = if (!avatarShown) Spacing.lg else Spacing.md, end = Spacing.xs, top = Spacing.xs)) {
                    Text(if (blurred) displayTitle.masked() else displayTitle, Modifier.clearAndSetSemantics {}.sfwBlur(blurred), style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (line != null) {
                        ProgressLine(far.fraction.takeUnless { barOnStatus }, Modifier.padding(top = Spacing.xs), far.indeterminate && !barOnStatus) {
                            MetaLine(metaLeading) {
                                Text(
                                    if (blurred) line.masked() else line,
                                    Modifier.channelClick(item, openChannel).sfwBlur(blurred),
                                    style = small,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    if (status != null) {
                        ProgressLine(far.fraction.takeIf { barOnStatus }, indeterminate = far.indeterminate && barOnStatus) {
                            Text(status, Modifier.clearAndSetSemantics {}, style = small, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (line == null && status == null) ProgressLine(far.fraction, Modifier.padding(top = Spacing.xs), far.indeterminate)
                }
                trailing()
                overflow()
            }
        }
        PointerMenu(menuState) { expanded, dismiss -> ItemMenu(expanded, dismiss, item, menu, actions, queueActions, creatorLink, menuSection, copies = copies) }
    }
    channelsDialog?.let { ChannelListScreen(it, onDismiss = { channelsDialog = null }) }
}

@Composable
private fun CardAvatar(name: String, avatar: CreatorAvatar, modifier: Modifier = Modifier, size: Dp = 28.dp, source: String? = null) = Box(modifier) { Box(Modifier.testTag("card-avatar")) { Box(Modifier.clearAndSetSemantics {}) { Avatar(name, avatar.url, size, source = source) } } }

class GridLayout(val density: FeedDensity, val width: Dp, multiColumnList: Boolean = true, margin: Dp = Spacing.gutter, fixedColumns: Int? = null, compactWindow: Boolean = false) {
    val list = density.list
    val columns = fixedColumns ?: if (list && !multiColumnList) 1 else feedColumns(density, width.value.toInt(), compactWindow = compactWindow)
    private val rowWidth = if (list) minOf(width / columns, Sizes.listMax) else 0.dp

    // why: side-by-side or wide list columns have room for card-like rows with bigger artwork; a phone keeps edge-to-edge rows
    val cardRows = list && (columns > 1 || paneSizeClass(rowWidth).atLeastMedium)
    val thumbnail = if (list) (rowWidth * 0.4f).coerceIn(Sizes.rowThumbnail, Sizes.rowThumbnailMax) else Sizes.rowThumbnail

    // why: a card's artwork is narrower than its cell by the grid's 8dp edge padding and the card's own 8dp inset on each side
    // why: side by side on a phone the cards keep their title and channel and drop the avatar and the More button (the menu stays on long press, #444)
    val compact = !list && ((width - Spacing.sm * 2) / columns - Spacing.sm * 2 < Sizes.compactCard || (compactWindow && columns > 1))
    val large = !list && columns == 1 && paneSizeClass(width).atLeastMedium

    // why: the grid already pads its edges by 8dp, so full-width text needs only the rest of the window margin to line up with the artwork
    val inset = if (list && !cardRows) margin else Spacing.sm
}

/** Where a screen's grids, chip rows and list rows land their edge; the app sets it from the window class. */
val LocalGridMargin = compositionLocalOf { Spacing.gutter }

/** Whether the window is compact (a phone in portrait), from the window size class and not the device; the app sets it (#444). */
val LocalCompactWindow = compositionLocalOf { false }

/** A [GridLayout] whose full-width text sits on the window's margin. */
@Composable
fun gridLayout(density: FeedDensity, width: Dp, multiColumnList: Boolean = true) = GridLayout(density, width, multiColumnList, LocalGridMargin.current, compactWindow = LocalCompactWindow.current)

// why: one delay per grid, hoisted above the skeleton slots, so a slot scrolled off and back does not wait again
private val LocalSkeletonDelay = compositionLocalOf<State<Boolean>?> { null }

// why: one grid for every media list, so artwork sits on the gutter everywhere; a single column is capped and centred; a list is capped per column, centred, and goes up to three columns on wide windows
// why: [margin] is where the artwork's edge lands; each card insets its artwork by 8dp, so the grid pads by the rest
// why: a [plan] sizes the cards itself, so its grid has a slot per pixel in place of columns
@Composable
fun MediaGrid(layout: GridLayout, state: LazyGridState = rememberLazyGridState(), margin: Dp = LocalGridMargin.current, plan: JustifiedPlan? = null, content: LazyGridScope.() -> Unit) {
    val edge = maxOf(0.dp, margin - if (plan == null) Spacing.sm else plan.gap / 2)
    val centred = maxOf(edge, (layout.width - Sizes.singleCardMax) / 2 - Spacing.sm)
    val listSide = maxOf(0.dp, (layout.width - Sizes.listMax * layout.columns) / 2)
    val padding = when {
        layout.list -> maxOf(listSide, if (layout.cardRows) edge else 0.dp).let { PaddingValues(start = it, end = it, bottom = Spacing.lg) }
        layout.columns == 1 && plan == null -> PaddingValues(start = centred, end = centred, bottom = Spacing.lg)
        else -> PaddingValues(start = edge, end = edge, bottom = Spacing.lg)
    }
    val skeletonDelay = rememberSkeletonDelay()
    CompositionLocalProvider(LocalSkeletonDelay provides skeletonDelay) {
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(if (plan == null) GridCells.Fixed(layout.columns) else PixelSlots, Modifier.fillMaxSize(), state, contentPadding = padding, content = content)
            ListScrollbar(state, Modifier.align(Alignment.CenterEnd).fillMaxHeight(), plan?.rowStarts)
        }
    }
}

fun LazyGridScope.sectionHeader(key: String, layout: GridLayout, trailing: (@Composable () -> Unit)? = null, text: @Composable () -> String) = item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = "header") { SectionHeader(text(), inset = layout.inset, trailing = trailing) }

fun LazyGridScope.sectionNote(key: String, layout: GridLayout, text: @Composable () -> String) = item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = "note") {
    Text(text(), Modifier.padding(horizontal = layout.inset, vertical = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

fun LazyGridScope.loadingSkeletons(
    layout: GridLayout,
    count: Int = 12,
    shape: CardShape = CardShape.LANDSCAPE,
    delayed: Boolean = false,
    delay: State<Boolean>? = null,
    keyPrefix: String = "skeleton",
    plan: JustifiedPlan? = null,
) = items(count, key = { "$keyPrefix$it" }, span = plan?.let { p -> { GridItemSpan(p.span(maxLineSpan, it)) } }, contentType = { "skeleton" }) {
    val slot: @Composable () -> Unit = { if (layout.list) SkeletonRow(layout.thumbnail, layout.cardRows, shape) else SkeletonCard(layout.large, shape, plan?.cells?.get(it)) }
    val shown = delay ?: LocalSkeletonDelay.current
    if (!delayed && delay == null) {
        slot()
    } else if (shown != null) {
        if (shown.value) slot()
    } else {
        DelayedSkeleton { slot() }
    }
}

/** Two rows of skeletons under a page that is loading more. */
// why: keys of their own; reusing the first load's keys makes the grid keep "skeleton0" in place when the first page lands, scrolling past the first items
fun LazyGridScope.moreSkeletons(layout: GridLayout, shape: CardShape = CardShape.LANDSCAPE, delayed: Boolean = false, delay: State<Boolean>? = null) = loadingSkeletons(layout, layout.columns * if (layout.list) 3 else 2, shape, delayed, delay, keyPrefix = "more-skeleton")

/** How many placeholder slots follow a paged list: at least a viewport's worth, whole rows of [layout]'s columns. */
fun trailingSlotCount(layout: GridLayout): Int = layout.columns * if (layout.list) 12 else 6

/** The key of the placeholder at grid position [index]: by position, so the entry that lands at [index] takes the slot's place without moving the viewport. */
fun slotKey(index: Int): String = "slot/$index"

/** Whether a paged list's tail shows slots: more pages exist and none waits for a button press. */
fun showsSlots(more: Boolean, end: ListEnd): Boolean = more && end != ListEnd.BUTTON && end != ListEnd.BUSY

/**
 * The end of a paged grid: while [more] pages exist, [trailingSlotCount] skeleton slots keyed [slotKey] from [before] (the number of grid entries
 * emitted before the tail, headers included); the first slot coming into view tells [list] the end is near. With autoload off or a busy source,
 * the Load more button of [pagedFooter] instead. In a justified grid the [plan] holds the slots' cells after the entries' own.
 */
fun LazyGridScope.pagedTail(
    list: PagedList,
    more: Boolean,
    end: ListEnd,
    before: Int,
    layout: GridLayout,
    shape: CardShape = CardShape.LANDSCAPE,
    label: StringResource = CoreRes.string.browse_load_more,
    plan: JustifiedPlan? = null,
) {
    if (showsSlots(more, end)) {
        items(trailingSlotCount(layout), key = { slotKey(before + it) }, span = plan?.let { p -> { GridItemSpan(p.span(maxLineSpan, before + it)) } }, contentType = { "skeleton" }) { i ->
            Box(Modifier.testTag("slot")) {
                val cell = plan?.cells?.get(before + i)
                when {
                    layout.list -> SkeletonRow(layout.thumbnail, layout.cardRows, shape)
                    cell != null -> JustifiedSlot(cell, day = null) { SkeletonCard(layout.large, shape, cell) }
                    else -> SkeletonCard(layout.large, shape)
                }
            }
            if (i == 0) {
                val loaded by list.loaded.collectAsStateWithLifecycle()
                DisposableEffect(loaded) {
                    list.nearEnd()
                    onDispose {}
                }
            }
        }
    } else if (end != ListEnd.NONE) {
        pagedFooter(list, label)
    }
}

/**
 * The grid's last entry while [list] has more pages: coming into view tells it the end is near, and again when a page lands
 * while it stays in view (a short page); [list] decides whether that pulls, or whether this is a button.
 */
fun LazyGridScope.pagedFooter(list: PagedList, label: StringResource = CoreRes.string.browse_load_more) = item(key = "more", span = { GridItemSpan(maxLineSpan) }, contentType = "more") { PagedFooter(list, label = label) }

/** What [pagedFooter] draws, for a list that is no grid. */
@Composable
fun PagedFooter(
    list: PagedList,
    modifier: Modifier = Modifier,
    label: StringResource = CoreRes.string.browse_load_more,
    /** Coming into view pulls one page only, then a button asks for more: for a list a landed page does not push out of view. */
    once: Boolean = false,
) {
    val end by list.end.collectAsStateWithLifecycle()
    val loaded by list.loaded.collectAsStateWithLifecycle()
    var pulled by remember(list) { mutableStateOf(false) }
    when (if (once && pulled && end == ListEnd.AUTO) ListEnd.BUTTON else end) {
        ListEnd.AUTO -> {
            DisposableEffect(loaded) {
                pulled = true
                list.nearEnd()
                onDispose {}
            }
            Spacer(modifier.fillMaxWidth().height(1.dp))
        }

        ListEnd.BUTTON, ListEnd.BUSY -> TextButton(list::loadMore, modifier.fillMaxWidth().padding(Spacing.sm)) {
            Text(stringResource(if (end == ListEnd.BUSY) CoreRes.string.autoload_busy else label))
        }

        ListEnd.NONE -> {}
    }
}

/**
 * One item in a [GridLayout]: a [MediaRow] in a list, else a [MediaCard], drawn from [ui] (a destination's ViewModel builds it with
 * `ItemStatusUseCase`), with the item menu doing what [menu] says.
 */
// why: a card has no room for a trailing button, so [primary] leads its menu instead
@Composable
fun MediaEntry(
    ui: MediaItemUi,
    menu: ItemMenuEvents,
    onClick: (() -> Unit)?,
    layout: GridLayout,
    meta: String? = creatorLine(ui.item),
    compactMeta: String? = meta,
    status: String? = null,
    statusColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /** A transfer's progress, drawn in place of the watch progress (the Downloads page's byte progress). */
    progress: Float? = null,
    indeterminate: Boolean = false,
    actions: List<ItemAction> = emptyList(),
    primary: ItemAction? = null,
    queueActions: Boolean = true,
    creatorLink: Boolean = true,
    badge: String? = null,
    source: SourceBadge? = null,
    creatorAvatar: CreatorAvatar? = null,
    /** A card's artwork shape (from the item unless set explicitly). */
    shape: CardShape = ui.item.cardShape,
    /** The cover of the item's work, drawn in place of the item's own thumbnail; the menu still acts on the item as it is. */
    art: String? = null,
    /** A comic chapter among videos: in a grid its cover sits beside its title and these facts ([MediaCard]); a compact grid, with no room beside, and a list show it with its item's shape. */
    beside: List<CardFact>? = null,
    copies: List<FeedItem> = emptyList(),
    /** The card's place in a justified row; null in a grid of columns and in a list. */
    cell: JustifiedCell? = null,
    /** Stands in for the item's own title on a card: the name of the work where [meta] names the entry. */
    title: String? = null,
    /** Whether a series' cover says so; a list that holds only comics and books leaves it off. A screen reader hears it all the same. */
    seriesBadge: Boolean = true,
) {
    if (layout.list) {
        MediaRow(
            ui, menu, onClick, meta = meta, status = status, statusColor = statusColor, progress = progress, indeterminate = indeterminate,
            actions = actions, queueActions = queueActions, creatorLink = creatorLink, badge = badge, source = source, thumbnail = layout.thumbnail,
            large = layout.cardRows, creatorAvatar = creatorAvatar, shape = shape, art = art, copies = copies, seriesBadge = seriesBadge,
            trailing = { if (primary != null) IconAction(primary.icon, primary.label, primary.onClick, enabled = primary.enabled) },
        )
    } else {
        // why: a justified row's cards keep their menu button at any width, so only a grid of columns goes compact
        val compact = layout.compact && cell == null
        MediaCard(
            ui, menu, onClick, meta = if (compact || cell?.roomy == false) compactMeta else meta, status = status, statusColor = statusColor,
            compact = compact, large = layout.large, progress = progress, indeterminate = indeterminate,
            actions = listOfNotNull(primary) + actions, queueActions = queueActions,
            creatorLink = creatorLink, badge = badge, source = source, creatorAvatar = creatorAvatar, shape = shape, art = art, copies = copies,
            beside = beside.takeUnless { compact }, largeAvatar = layout.columns == 1 && !compact && cell == null, cell = cell, title = title,
            seriesBadge = seriesBadge,
        )
    }
}

/** A row thumbnail's width: [thumbnail] for a 16:9 frame, and for a portrait or square cover the width that keeps the frame's height. */
fun rowThumbnailWidth(thumbnail: Dp, shape: CardShape): Dp = if (shape == CardShape.LANDSCAPE) thumbnail else thumbnail * (9f / 16f * shape.aspect)

/**
 * A screen's View button (docs/ui.md): an icon of the current layout and the name View, opening the screen's [ViewOptions]. The pick goes to
 * [onSet], which the screen's ViewModel stores with `prefs.set(screen.pref, density)`. [extra] is what else of the screen can be shown or hidden.
 */
@Composable
fun ViewAction(screen: LayoutScreen, current: FeedDensity?, width: Dp, onSet: (FeedDensity) -> Unit, extra: @Composable () -> Unit = {}) {
    var open by remember { mutableStateOf(false) }
    Box {
        // why: docs/ui.md, the button pictures the layout it changes, the way Files and Drive show grid or list
        BarAction(viewIcon(current ?: screen.default), stringResource(CoreRes.string.feed_view), { open = true })
        if (open) ViewOptions(screen, current, width, onSet, { open = false }, extra)
    }
}

/** The picture of the layout [d] on what opens the View options. */
fun viewIcon(d: FeedDensity): ImageVector = if (d.list) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView

/**
 * The layout options of a [screen], open over it until [onDismiss]; [ViewAction] opens them, or an item of the screen's overflow menu. Where the Feed's View
 * pane levitates (a one-pane window) they are a bottom sheet; from expanded they are a menu under what they are drawn beside, as the item menu is.
 * [autoColumns] is how many columns Auto's grid has here, on a screen that does not leave it to [LayoutScreen.columnsFor].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewOptions(screen: LayoutScreen, current: FeedDensity?, width: Dp, onSet: (FeedDensity) -> Unit, onDismiss: () -> Unit, extra: @Composable () -> Unit = {}, autoColumns: Int? = null) {
    val body: @Composable (Modifier) -> Unit = { m ->
        Column(m.testTag("view-options")) {
            Text(stringResource(CoreRes.string.feed_view), Modifier.padding(bottom = Spacing.md).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            LayoutPanel(screen, current ?: screen.default, width.value.toInt(), autoColumns, onSet)
            extra()
        }
    }
    if (!LocalShell.current.window.atLeastExpanded) {
        ModalBottomSheet(onDismiss) { body(Modifier.padding(horizontal = Spacing.lg).padding(bottom = Spacing.xxl)) }
    } else {
        DropdownMenu(true, onDismiss, shape = MaterialTheme.shapes.extraLarge) { body(Modifier.width(360.dp).padding(Spacing.lg)) }
    }
}

@Composable
fun columnCount(n: Int) = if (n == 1) stringResource(CoreRes.string.layout_one) else stringResource(CoreRes.string.layout_columns, n)

@Composable
fun LayoutPanel(screen: LayoutScreen, d: FeedDensity, w: Int, autoColumns: Int?, set: (FeedDensity) -> Unit) = Column(Modifier.fillMaxWidth()) {
    val shown = autoColumns.takeIf { d == FeedDensity.AUTO } ?: screen.columnsFor(d, w, LocalCompactWindow.current)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        // why: a column count means something else in the other mode, so switching starts from Auto
        ModeToggle(!d.list, Icons.Default.GridView, stringResource(CoreRes.string.layout_grid), ButtonGroupDefaults.connectedLeadingButtonShapes()) { set(FeedDensity.AUTO) }
        ModeToggle(d.list, Icons.AutoMirrored.Filled.ViewList, stringResource(CoreRes.string.layout_list), ButtonGroupDefaults.connectedTrailingButtonShapes()) { set(FeedDensity.LIST) }
    }
    val max = screen.maxColumnsFor(d.list, w)
    // why: one column is all this window fits, so there is nothing to choose
    if (max > 1) {
        // why: the slider follows the finger at once; the stored value catches up a frame later
        var drag by remember(d.list) { mutableStateOf<Float?>(null) }
        Row(Modifier.fillMaxWidth().padding(top = Spacing.xl), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(CoreRes.string.layout_columns_title), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Text(columnCount(drag?.roundToInt() ?: shown), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            drag ?: shown.toFloat(),
            { v ->
                drag = v
                v.roundToInt().let { n -> if (n != d.columns) set(d.copy(columns = n)) }
            },
            Modifier.fillMaxWidth(),
            valueRange = 1f..max.toFloat(),
            steps = max - 2,
            onValueChangeFinished = { drag = null },
        )
    }
    ViewSwitch(stringResource(CoreRes.string.layout_auto), stringResource(CoreRes.string.layout_fit), d.columns == null) { on -> set(d.copy(columns = if (on) null else shown)) }
}

/** A switch row of the View options: [title] over what it does ([hint]). */
@Composable
fun ViewSwitch(title: String, hint: String, on: Boolean, modifier: Modifier = Modifier, onSet: (Boolean) -> Unit) = Row(
    modifier.fillMaxWidth().padding(top = Spacing.sm).clip(MaterialTheme.shapes.large).toggleable(on, role = Role.Switch, onValueChange = onSet).padding(vertical = Spacing.sm),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(on, null)
}

@Composable
private fun RowScope.ModeToggle(checked: Boolean, icon: ImageVector, label: String, shapes: ToggleButtonShapes, onClick: () -> Unit) = ToggleButton(checked, { onClick() }, Modifier.weight(1f).semantics { role = Role.RadioButton }, shapes = shapes) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(label, maxLines = 1)
}

/** A row's meta text, with [leading] (a flag, say) before it when there is one. */
@Composable
// why: the text is one call in each layout: without a flag it sits in a Box (top-aligned in the slot the caller sizes), with one in a centred Row, so a single call site would move it
@Suppress("ContentSlotReused")
private fun MetaLine(leading: (@Composable () -> Unit)?, modifier: Modifier = Modifier, text: @Composable () -> Unit) {
    if (leading == null) {
        Box(modifier) { text() }
    } else {
        Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            leading()
            text()
        }
    }
}
