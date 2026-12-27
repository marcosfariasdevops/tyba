package io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.SubscriptionsRes
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_copied
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_copy
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_download
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_mute
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_open_player
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_position
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_save
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_save_failed
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_saved
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_share
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_slideshow
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_slideshow_stop
import io.gitlab.marcosfariasdev.tyba.featuresubscriptions.resources.viewer_unmute
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.groupByDay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.CardShape
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenu
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ItemMenuEvents
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MediaViewing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OverflowItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PageActions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SeekBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Thumbnail
import io.gitlab.marcosfariasdev.tyba.sharedui.core.clockTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dayLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.duration
import io.gitlab.marcosfariasdev.tyba.sharedui.core.masked
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.sharedui.core.pictureFileName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.reduceMotion
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberItemPerform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sfwBlur
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_open
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_more_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_open_in_browser
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import kotlinx.coroutines.flow.map
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.ItemAction as ItemOffer

/** What the viewer's header and its sides do. */
@Immutable
internal class MediaViewerEvents(
    val onBack: () -> Unit,
    val onSlideshow: () -> Unit,
    val onTurn: (Int) -> Unit,
    val onGo: (Int) -> Unit,
    /** The menu of the header or a dialog of it is open, so nothing may hide it or turn the page under it. */
    val onMenu: (Boolean) -> Unit,
    val menu: ItemMenuEvents,
    /** Does something to its end, whatever the viewer goes on to. */
    val onFinish: (suspend () -> Unit) -> Unit,
)

@Composable
internal fun MediaViewerHeader(channel: MediaChannel?, stop: MediaStop?, viewing: MediaViewing, slideshow: Boolean, actions: PageActions, events: MediaViewerEvents, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Spacing.xs),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), events.onBack, Modifier.testTag("viewer-back"))
    Column(Modifier.weight(1f).padding(horizontal = Spacing.sm)) {
        if (channel != null) Text(if (channel.blurred) channel.name.masked() else channel.name, Modifier.sfwBlur(channel.blurred), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (stop != null) Text(whenAndWhere(stop), Modifier.testTag("viewer-when"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
    if (stop == null) return@Row
    IconAction(if (slideshow) Icons.Outlined.StopCircle else Icons.Outlined.Slideshow, stringResource(if (slideshow) SubscriptionsRes.string.viewer_slideshow_stop else SubscriptionsRes.string.viewer_slideshow), events.onSlideshow, Modifier.testTag("viewer-slideshow"))
    val video = stop.video
    if (video != null) {
        VideoActions(video, stop, viewing, events)
    } else if (!stop.blurred) {
        PictureActions(channel, stop, viewing, actions, events)
    }
}

/** "Today, 10:42 · 3 of 8"; the place is that in its album. */
@Composable
private fun whenAndWhere(stop: MediaStop): String {
    val zone = remember { systemTimeZone() }
    val day = remember(stop.post) { groupByDay(listOf(stop.post), Clock.System.todayIn(zone), zone) { it.publishedAtMillis }.first().first }
    val time = dayLabel(day) + ", " + clockTime(stop.post.publishedAtMillis)
    return if (stop.count == 1) time else time + " · " + stringResource(SubscriptionsRes.string.viewer_position, stop.position, stop.count)
}

@Composable
private fun VideoActions(video: PlayItem, stop: MediaStop, viewing: MediaViewing, events: MediaViewerEvents) {
    val context = ItemContext.Menu(queue = false, channel = false)
    val menu = remember(events.menu, stop.piece.mayBeKept) { events.menu.let { if (stop.piece.mayBeKept) it else it.withoutDownload() } }
    val offers by remember(video, menu) { menu.offered(video, context) }.collectAsStateWithLifecycle(remember(video, menu) { menu.offeredNow(video, context) })
    val download = offers.firstNotNullOfOrNull { it as? ItemOffer.Download }
    val perform = rememberItemPerform(menu.perform, video) {}
    if (download != null) IconAction(Icons.Default.Download, stringResource(SubscriptionsRes.string.viewer_download), { perform(download.copy(keepsFormat = true)) }, Modifier.testTag("viewer-download"), enabled = download.enabled)
    ViewerMenu(events) { open, close, onDialog -> ItemMenu(open, close, video, menu, creatorLink = viewing.creator == null, blurred = stop.masked, onDialog = onDialog) }
}

/** These events for a video that its channel forbids to save. */
private fun ItemMenuEvents.withoutDownload(): ItemMenuEvents {
    val kept = { offers: List<ItemOffer> -> offers.filter { it !is ItemOffer.Download } }
    return ItemMenuEvents({ item, context -> offered(item, context).map { kept(it) } }, { item, context -> kept(offeredNow(item, context)) }, perform, markUnwatched)
}

/** The button of a menu that keeps the controls up while it, or a dialog it says is there, is open. */
@Composable
private fun ViewerMenu(events: MediaViewerEvents, menu: @Composable (open: Boolean, close: () -> Unit, onDialog: (Boolean) -> Unit) -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf(false) }
    val held = open || dialog
    DisposableEffect(held) {
        if (held) events.onMenu(true)
        onDispose { if (held) events.onMenu(false) }
    }
    IconAction(Icons.Default.MoreVert, stringResource(CoreRes.string.common_more_options), { open = true }, Modifier.testTag("viewer-more"))
    menu(open, { open = false }) { dialog = it }
}

@Composable
private fun PictureActions(channel: MediaChannel?, stop: MediaStop, viewing: MediaViewing, actions: PageActions, events: MediaViewerEvents) {
    val context = LocalPlatformContext.current
    val notices = LocalNotices.current
    val uri = LocalUriHandler.current
    val nav = LocalShell.current.nav
    val url = stop.piece.picture ?: stop.piece.thumbnail
    val failed = stringResource(SubscriptionsRes.string.viewer_save_failed)
    val copied = stringResource(SubscriptionsRes.string.viewer_copied)
    val name = pictureFileName(channel?.name?.takeIf { !channel.blurred }.orEmpty(), stop.piece.id)

    fun keep(act: suspend (ByteArray) -> String?) {
        if (url != null) events.onFinish { (picturePng(SingletonImageLoader.get(context), context, url, viewing.source)?.let { act(it) } ?: failed).takeIf { it.isNotEmpty() }?.let { notices.show(it) } }
    }
    val mayBeKept = stop.piece.mayBeKept && url != null
    if (mayBeKept && actions.canSave) {
        IconAction(Icons.Default.Download, stringResource(SubscriptionsRes.string.viewer_save), { keep { png -> actions.save(png, name)?.let { getString(SubscriptionsRes.string.viewer_saved, it) } } }, Modifier.testTag("viewer-save"))
    }
    val web = stop.post.url
    val open = channel?.takeIf { viewing.creator == null }
    if (web == null && open == null && !(mayBeKept && (actions.canShare || actions.canCopy))) return
    ViewerMenu(events) { shown, close, _ ->
        DropdownMenu(shown, close) {
            @Composable
            fun Entry(label: String, icon: ImageVector, act: () -> Unit) = OverflowItem(label, icon) {
                close()
                act()
            }
            if (mayBeKept && actions.canShare) Entry(stringResource(SubscriptionsRes.string.viewer_share), Icons.Default.Share) { keep { png -> if (actions.share(png, name)) "" else null } }
            if (mayBeKept && actions.canCopy) Entry(stringResource(SubscriptionsRes.string.viewer_copy), Icons.Default.ContentCopy) { keep { png -> if (actions.copy(png, name)) copied else null } }
            if (web != null) Entry(stringResource(CoreRes.string.feed_open_in_browser), Icons.AutoMirrored.Filled.OpenInNew) { uri.openWeb(web) }
            if (open != null) Entry(stringResource(CoreRes.string.channel_open), Icons.Default.Person) { nav.openChannel(open.route(viewing.source)) }
        }
    }
}

/** What is written with the post; a tap shows all of it. */
@Composable
internal fun ViewerCaption(stop: MediaStop, modifier: Modifier = Modifier) {
    if (stop.masked || stop.post.text.isBlank()) return Spacer(modifier)
    var whole by remember(stop.post.id) { mutableStateOf(false) }
    val style = MaterialTheme.typography.bodyMedium
    val scroll = if (whole) Modifier.heightIn(max = CAPTION_MAX).verticalScroll(rememberScrollState()) else Modifier
    Text(stop.post.text, modifier.clickable { whole = !whole }.then(scroll).testTag("viewer-caption"), style = style, maxLines = if (whole) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
}

private val CAPTION_MAX = 240.dp

/** How far the video has come, its sound, and its bar. */
@Composable
internal fun ViewerProgress(controller: PlayerController, modifier: Modifier = Modifier) {
    val s by controller.engine.state.collectAsStateWithLifecycle()
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val end = s.durationMillis?.let { " / " + duration(it / 1000) }.orEmpty()
            Text(duration(s.positionMillis / 1000) + end, Modifier.weight(1f).testTag("viewer-time"), style = MaterialTheme.typography.labelMedium)
            IconAction(if (s.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp, stringResource(if (s.muted) SubscriptionsRes.string.viewer_unmute else SubscriptionsRes.string.viewer_mute), controller::toggleMute, Modifier.testTag("viewer-mute"))
        }
        SeekBar(s.positionMillis, s.durationMillis, s.bufferedMillis, emptyList(), emptyList(), controller::seekTo, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun OpenInPlayer(onClick: () -> Unit, modifier: Modifier = Modifier) = FilledTonalButton(onClick, modifier.testTag("viewer-open-player"), contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
    Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
    Text(stringResource(SubscriptionsRes.string.viewer_open_player))
}

/** All that the viewer goes through, small, with the [current] one in the middle. */
@Composable
internal fun MediaStrip(stops: List<MediaStop>, current: Int, source: String, size: Dp, onGo: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val list = rememberLazyListState(current.coerceIn(0, (stops.size - 1).coerceAtLeast(0)))
    val still = reduceMotion()
    LaunchedEffect(current) {
        if (current !in stops.indices) return@LaunchedEffect
        if (still) list.scrollToItem(current) else list.animateScrollToItem(current)
    }
    LazyRow(Modifier.fillMaxWidth().testTag("viewer-strip"), list, contentPadding = PaddingValues(horizontal = ((maxWidth - size) / 2).coerceAtLeast(0.dp)), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        itemsIndexed(stops, key = { _, it -> it.key }) { i, stop ->
            val label = described(stop.piece, stop.blurred)
            val shape = MaterialTheme.shapes.small
            Box(
                Modifier.size(size).clip(shape).then(if (i == current) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                    .selectable(i == current, role = Role.Button) { onGo(i) }.semantics { contentDescription = label },
            ) {
                Box(Modifier.padding(if (i == current) 3.dp else 0.dp).clearAndSetSemantics {}) {
                    Thumbnail(listOfNotNull(stop.piece.thumbnail ?: stop.piece.picture), ContentType.VIDEO, Modifier.fillMaxSize(), shape = shape, aspect = CardShape.SQUARE.aspect, itemSource = source, decorative = true, blurred = stop.blurred, typeBadge = false)
                }
            }
        }
    }
}
