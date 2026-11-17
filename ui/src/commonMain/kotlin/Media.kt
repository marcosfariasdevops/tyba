package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.enqueue
import io.gitlab.marcosfariasdev.tyba.core.library.playNext
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.ui.player.LocalPlayerUi
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "5m ago", "3h ago", "2d ago", "3w ago", then a date. */
@Composable
internal fun relativeTime(millis: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = ((now - millis).coerceAtLeast(0) / 60_000).toInt()
    val hours = minutes / 60
    val days = hours / 24
    return when {
        minutes < 1 -> stringResource(Res.string.time_now)
        hours < 1 -> stringResource(Res.string.time_minutes, minutes)
        days < 1 -> stringResource(Res.string.time_hours, hours)
        days < 7 -> stringResource(Res.string.time_days, days)
        days < 56 -> stringResource(Res.string.time_weeks, days / 7)
        else -> Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
}

/** "Creator · 3h ago", either part optional. */
@Composable
internal fun metaLine(creator: String?, publishedAtMillis: Long?): String? =
    listOfNotNull(creator, publishedAtMillis?.let { relativeTime(it) }).joinToString(" · ").ifEmpty { null }

internal fun watchProgress(finished: Boolean, positionMillis: Long, durationMillis: Long?): Float? = when {
    finished -> 1f
    durationMillis != null && durationMillis > 0 && positionMillis > 0 -> (positionMillis.toFloat() / durationMillis).coerceIn(0f, 1f)
    else -> null
}

@Composable
private fun BoxScope.Badge(alignment: Alignment, color: Color = Scrim, content: @Composable () -> Unit) {
    Box(
        Modifier.align(alignment).padding(6.dp).background(color, MaterialTheme.shapes.extraSmall).padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun BadgeIcon(icon: ImageVector, label: String?) = Icon(icon, label, Modifier.size(14.dp), tint = OnScrim)

/** 16:9 artwork with its overlays. Square podcast art is letterboxed; a missing or broken image falls back to an icon. */
@Composable
internal fun Thumbnail(
    url: String?,
    type: ContentType,
    modifier: Modifier = Modifier,
    durationSeconds: Long? = null,
    progress: Float? = null,
    watched: Boolean = false,
    downloaded: Boolean = false,
    shape: Shape = MaterialTheme.shapes.medium,
) {
    var failed by remember(url) { mutableStateOf(false) }
    var loaded by remember(url) { mutableStateOf(false) }
    Box(modifier.aspectRatio(16f / 9f).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
        val fallback = when {
            failed -> Icons.Outlined.BrokenImage
            type == ContentType.PODCAST -> Icons.Default.Mic
            type == ContentType.LIVE -> Icons.Default.Sensors
            else -> Icons.Default.PlayArrow
        }
        // why: hidden once the image is in, or it would show through dimmed (watched) and letterboxed art
        if (!loaded) Icon(fallback, null, Modifier.align(Alignment.Center).fillMaxHeight(0.4f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
        if (url != null && !failed) AsyncImage(
            url, null, Modifier.fillMaxSize(),
            contentScale = if (type == ContentType.PODCAST) ContentScale.Fit else ContentScale.Crop,
            alpha = if (watched) 0.4f else 1f,
            onSuccess = { loaded = true },
            onError = { failed = true },
        )
        if (watched) Badge(Alignment.TopStart) { BadgeIcon(Icons.Default.Check, stringResource(Res.string.media_watched)) }
        if (downloaded) Badge(Alignment.TopEnd) { BadgeIcon(Icons.Default.DownloadDone, stringResource(Res.string.dlmenu_badge)) }
        if (type == ContentType.PODCAST) Badge(Alignment.BottomStart) { BadgeIcon(Icons.Default.Mic, stringResource(Res.string.feed_type_podcast)) }
        if (type == ContentType.LIVE) Badge(Alignment.BottomEnd, LiveRed) {
            Text(stringResource(Res.string.media_live), style = MaterialTheme.typography.labelSmall, color = OnScrim)
        } else if (durationSeconds != null) Badge(Alignment.BottomEnd) {
            Text(duration(durationSeconds), style = MaterialTheme.typography.labelSmall, color = OnScrim)
        }
        if (progress != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(Sizes.progressBar).background(OnScrim.copy(alpha = 0.3f))) {
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        }
    }
}

/** A screen's own entry in the item menu, listed above the shared ones. */
internal class ItemAction(val label: String, val icon: ImageVector, val enabled: Boolean = true, val onClick: () -> Unit)

/** The one item menu: [extra], then play next, add to queue, download, download audio, open in browser. */
@Composable
internal fun ItemMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    item: PlayItem,
    extra: List<ItemAction> = emptyList(),
    queueActions: Boolean = true,
    downloadActions: Boolean = item.type != ContentType.LIVE,
) {
    val player = LocalPlayerUi.current
    val notices = LocalNotices.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    DropdownMenu(expanded, onDismiss) {
        @Composable
        fun entry(label: String, icon: ImageVector, enabled: Boolean = true, run: () -> Unit) =
            DropdownMenuItem({ Text(label) }, { onDismiss(); run() }, leadingIcon = { Icon(icon, null) }, enabled = enabled)
        extra.forEach { entry(it.label, it.icon, it.enabled, it.onClick) }
        if (extra.isNotEmpty()) HorizontalDivider(Modifier.padding(vertical = Spacing.xs))
        if (queueActions) {
            entry(stringResource(Res.string.feed_play_next), Icons.AutoMirrored.Filled.PlaylistPlay) {
                scope.launch { player.library.playNext(item); notices.show(getString(Res.string.feed_playing_next)) }
            }
            entry(stringResource(Res.string.feed_add_to_queue), Icons.AutoMirrored.Filled.PlaylistAdd) {
                scope.launch { player.library.enqueue(item); notices.show(getString(Res.string.feed_added_to_queue)) }
            }
        }
        if (downloadActions) {
            entry(stringResource(Res.string.dlmenu_download), Icons.Default.Download) {
                scope.launch { player.downloads.download(item, audioOnly = false); notices.show(getString(Res.string.dlmenu_added)) }
            }
            entry(stringResource(Res.string.dlmenu_download_audio), Icons.Default.Headphones) {
                scope.launch { player.downloads.download(item, audioOnly = true); notices.show(getString(Res.string.dlmenu_added)) }
            }
        }
        entry(stringResource(Res.string.feed_open_in_browser), Icons.AutoMirrored.Filled.OpenInNew) { runCatching { uriHandler.openUri(item.url) } }
    }
}

/** Where an item's menu is open: under the overflow button, or at the pointer after a right-click or long-press. */
private class MenuState {
    var atButton by mutableStateOf(false)
    var atPointer by mutableStateOf(false)
    var anchor by mutableStateOf(Offset.Zero)
    var lastPress = Offset.Zero
    fun openAt(position: Offset) { anchor = position; atPointer = true }
}

/** Click plays, long-press and right-click open the menu where the pointer is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.mediaGestures(menu: MenuState, interaction: MutableInteractionSource, onClick: (() -> Unit)?): Modifier {
    val tracked = pointerInput(menu) {
        awaitEachGesture {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type != PointerEventType.Press) return@awaitEachGesture
            menu.lastPress = e.changes.first().position
            if (e.buttons.isSecondaryPressed) {
                e.changes.forEach { it.consume() }
                menu.openAt(menu.lastPress)
            }
        }
    }
    return if (onClick != null) {
        tracked.combinedClickable(
            interactionSource = interaction,
            indication = androidx.compose.foundation.LocalIndication.current,
            onLongClickLabel = stringResource(Res.string.common_more),
            onLongClick = { menu.openAt(menu.lastPress) },
            onClick = onClick,
        )
    } else {
        tracked.pointerInput(menu) { detectTapGestures(onLongPress = menu::openAt) }
    }
}

@Composable
private fun PointerMenu(menu: MenuState, content: @Composable (expanded: Boolean, onDismiss: () -> Unit) -> Unit) {
    // why: a zero-size anchor at the pointer makes the popup open there instead of under the whole row
    Box(Modifier.offset { IntOffset(menu.anchor.x.toInt(), menu.anchor.y.toInt()) }) { content(menu.atPointer) { menu.atPointer = false } }
}

@Composable
private fun hoverTone(interaction: MutableInteractionSource): Color {
    val hovered by interaction.collectIsHoveredAsState()
    return animateColorAsState(if (hovered) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent).value
}

/** Grid card: artwork over a two-line title and one meta line. [large] is the single wide card; [compact] hides the overflow button (the menu stays on long-press and right-click). */
@Composable
internal fun MediaCard(
    item: PlayItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    meta: String? = item.creatorName,
    compact: Boolean = false,
    large: Boolean = false,
    progress: Float? = null,
    watched: Boolean = false,
    downloaded: Boolean = false,
    actions: List<ItemAction> = emptyList(),
) {
    val menu = remember { MenuState() }
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.clip(MaterialTheme.shapes.large).background(hoverTone(interaction)).mediaGestures(menu, interaction, onClick)) {
        Column(Modifier.padding(Spacing.sm)) {
            Thumbnail(item.thumbnail, item.type, Modifier.fillMaxWidth(), item.durationSeconds, progress, watched, downloaded)
            Row(Modifier.padding(top = Spacing.sm)) {
                Text(
                    item.title, Modifier.weight(1f),
                    style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                // why: the slot is one title line tall so the 40dp button lines up with the title without stretching the card
                if (!compact) Box(Modifier.padding(start = Spacing.xs).size(width = 24.dp, height = 20.dp), contentAlignment = Alignment.Center) {
                    IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu.atButton = true }, Modifier.requiredSize(40.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    ItemMenu(menu.atButton, { menu.atButton = false }, item, actions)
                }
            }
            // below the title row, so the meta line gets the card's full width
            if (meta != null) Text(
                meta, Modifier.padding(top = 2.dp),
                style = if (large) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        PointerMenu(menu) { expanded, dismiss -> ItemMenu(expanded, dismiss, item, actions) }
    }
}

/** List row: artwork, a two-line title, a meta line and an optional [status] line; [trailing] sits before the overflow button. */
@Composable
internal fun MediaRow(
    item: PlayItem,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    meta: String? = item.creatorName,
    status: String? = null,
    statusColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    progress: Float? = null,
    watched: Boolean = false,
    downloaded: Boolean = false,
    actions: List<ItemAction> = emptyList(),
    queueActions: Boolean = true,
    downloadActions: Boolean = item.type != ContentType.LIVE,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val menu = remember { MenuState() }
    val interaction = remember { MutableInteractionSource() }
    Box(modifier.fillMaxWidth().background(hoverTone(interaction)).mediaGestures(menu, interaction, onClick)) {
        // why: the overflow button's own 12dp inset completes the end gutter
        Row(Modifier.padding(start = Spacing.gutter, end = Spacing.xs, top = Spacing.sm, bottom = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(item.thumbnail, item.type, Modifier.width(Sizes.rowThumbnail), item.durationSeconds, progress, watched, downloaded, MaterialTheme.shapes.small)
            Column(Modifier.weight(1f).padding(start = Spacing.md, end = Spacing.xs)) {
                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (meta != null) Text(
                    meta, Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                if (status != null) Text(status, style = MaterialTheme.typography.bodySmall, color = statusColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            trailing()
            Box {
                IconAction(Icons.Default.MoreVert, stringResource(Res.string.common_more), { menu.atButton = true }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                ItemMenu(menu.atButton, { menu.atButton = false }, item, actions, queueActions, downloadActions)
            }
        }
        PointerMenu(menu) { expanded, dismiss -> ItemMenu(expanded, dismiss, item, actions, queueActions, downloadActions) }
    }
}
