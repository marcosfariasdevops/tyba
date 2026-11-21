package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.gitlab.marcosfariasdev.tyba.core.library.ItemContext
import io.gitlab.marcosfariasdev.tyba.core.library.BuiltinPlaylist
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.ItemAction as ItemOffer
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import io.gitlab.marcosfariasdev.tyba.ui.resources.*

/** Counts the pointer's moves on a card, ignoring jitter under 4dp, so [HoverPreview] can wait for it to rest. */
internal class HoverRest {
    var moves by mutableIntStateOf(0)
    var anchor: Offset? = null
}

@Composable
internal fun Modifier.trackRest(rest: HoverRest): Modifier {
    val slop = with(LocalDensity.current) { 4.dp.toPx() }
    return pointerInput(rest, slop) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type != PointerEventType.Move) continue
                val at = e.changes.first().position
                val from = rest.anchor
                if (from == null || (at - from).getDistance() > slop) { rest.anchor = at; rest.moves++ }
            }
        }
    }
}

private val PreviewWidth = 360.dp

private class AboveCard(private val overlap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val above = anchorBounds.top - popupContentSize.height + overlap
        val y = if (above >= 0) above else (anchorBounds.bottom - overlap).coerceAtMost(maxOf(0, windowSize.height - popupContentSize.height))
        return IntOffset(x, y)
    }
}

/**
 * Desktop only: once the pointer rests on the card ([cardHover]) an enlarged card opens above it with quick actions; it closes when the pointer is off both.
 * Call it inside the card's box, which is what the popup is placed against.
 */
@Composable
internal fun HoverPreview(
    item: PlayItem,
    cardHover: MutableInteractionSource,
    rest: HoverRest,
    onClick: (() -> Unit)?,
    meta: String?,
    avatar: CreatorAvatar?,
    queueActions: Boolean,
    creatorLink: Boolean,
) {
    val enabled = LocalDesktop.current && onClick != null
    val previewHover = remember { MutableInteractionSource() }
    val cardHovered by cardHover.collectIsHoveredAsState()
    val previewHovered by previewHover.collectIsHoveredAsState()
    val dwell = remember { HoverDwell() }
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(enabled, cardHovered, previewHovered, rest.moves) {
        dwell.moved(System.nanoTime() / 1_000_000)
        while (true) {
            val now = System.nanoTime() / 1_000_000
            open = dwell.update(enabled && cardHovered, enabled && previewHovered, now)
            delay(dwell.waitMillis(now) ?: break)
        }
    }
    val actions = rememberItemActions()
    var saving by remember { mutableStateOf(false) }
    val perform = rememberItemPerform(actions, item) { saving = true }
    val overlap = with(LocalDensity.current) { 8.dp.roundToPx() }
    if (open && onClick != null) Popup(remember(overlap) { AboveCard(overlap) }, properties = PopupProperties(focusable = false)) {
        val shown = rememberBranded(item)
        val offers = remember(actions, item) { actions.offeredNow(item, ItemContext.Menu(queueActions, creatorLink)).filter(::quickAction) }
        Surface(
            Modifier.width(PreviewWidth).hoverable(previewHover).clickable(previewHover, null) { dwell.dismiss(); open = false; onClick() },
            shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp, shadowElevation = 8.dp,
        ) {
            Column(Modifier.padding(Spacing.sm)) {
                Thumbnail(shown.thumbnail, item.type, Modifier.width(PreviewWidth - Spacing.sm * 2).clearAndSetSemantics {}, item.durationSeconds, membersOnly = item.membersOnly)
                Text(shown.title, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (avatar != null && item.creatorName != null) Avatar(item.creatorName!!, avatar.url, 24.dp)
                    if (meta != null) Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    offers.forEach { a ->
                        val (label, icon) = offerLook(a)
                        IconAction(icon, stringResource(label), { dwell.dismiss(); open = false; perform(a) })
                    }
                }
            }
        }
    }
    if (saving) SaveToPlaylistDialog(item) { saving = false }
}

private fun quickAction(a: ItemOffer): Boolean =
    a is ItemOffer.Queue || a == ItemOffer.SaveToPlaylist || (a is ItemOffer.Builtin && a.playlist == BuiltinPlaylist.WATCH_LATER)
