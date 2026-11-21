package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import org.jetbrains.compose.resources.StringResource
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

private val GrownMin = 300.dp
private val GrownMax = 440.dp
private const val GROWTH = 1.3f

/** The width of the grown card: [GROWTH] times the card's, within sane bounds so a wide list row does not balloon. */
internal fun grownWidth(cardWidth: Dp): Dp = (cardWidth * GROWTH).coerceIn(GrownMin, GrownMax)

/** Centres the grown card on the card it grew from; near a window edge it shifts inside instead of clipping. */
internal class OnCard : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val y = (anchorBounds.center.y - popupContentSize.height / 2).coerceIn(0, maxOf(0, windowSize.height - popupContentSize.height))
        return IntOffset(x, y)
    }
}

private fun shortLabel(a: ItemOffer): StringResource = when (a) {
    is ItemOffer.Queue -> Res.string.queue_title
    ItemOffer.SaveToPlaylist -> Res.string.playlists_save
    else -> Res.string.playlists_watch_later
}

/** The quick actions of the grown card, in the order they are drawn: Watch later, Save to playlist, Queue. */
internal fun quickActions(offers: List<ItemOffer>): List<ItemOffer> =
    listOfNotNull(
        offers.firstOrNull { it is ItemOffer.Builtin && it.playlist == BuiltinPlaylist.WATCH_LATER },
        offers.firstOrNull { it == ItemOffer.SaveToPlaylist },
        offers.firstOrNull { it is ItemOffer.Queue },
    )

/**
 * Desktop only: once the pointer rests on the card ([cardHover]) the card grows about 1.3x from its centre, over its neighbours, with quick actions under the title; it closes when the pointer is off both.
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
    var cardWidth by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    // why: the grown card is sized from the card, which this call sits inside; a passive spacer reads its size without taking pointer input
    Spacer(Modifier.fillMaxSize().onSizeChanged { cardWidth = with(density) { it.width.toDp() } })
    if (open && onClick != null && cardWidth > 0.dp) Popup(remember { OnCard() }, properties = PopupProperties(focusable = false)) {
        val shown = rememberBranded(item)
        val offers = remember(actions, item) { quickActions(actions.offeredNow(item, ItemContext.Menu(queueActions, creatorLink))) }
        val reduce = reduceMotion()
        val scale = remember { Animatable(if (reduce) 1f else 1f / GROWTH) }
        LaunchedEffect(Unit) { scale.animateTo(1f, tween(180)) }
        val width = grownWidth(cardWidth)
        Surface(
            Modifier.width(width).graphicsLayer { scaleX = scale.value; scaleY = scale.value }.hoverable(previewHover).clickable(previewHover, null) { dwell.dismiss(); open = false; onClick() },
            shape = MaterialTheme.shapes.largeIncreased, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp, shadowElevation = 16.dp,
        ) {
            Column(Modifier.padding(Spacing.sm)) {
                Thumbnail(shown.thumbnail, item.type, Modifier.fillMaxWidth().clearAndSetSemantics {}, item.durationSeconds, membersOnly = item.membersOnly)
                Text(shown.title, Modifier.padding(top = Spacing.sm), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = Spacing.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    if (avatar != null && item.creatorName != null) Avatar(item.creatorName!!, avatar.url, 24.dp)
                    if (meta != null) Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(Modifier.padding(top = Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    offers.forEach { a ->
                        val (label, icon) = offerLook(a)
                        val full = stringResource(label)
                        // why: the short label keeps three buttons in one row at the narrowest grown card; the full action name stays as the accessible name
                        FilledTonalButton({ dwell.dismiss(); open = false; perform(a) }, Modifier.weight(1f).semantics { contentDescription = full }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Icon(icon, null, Modifier.size(16.dp))
                            Text(stringResource(shortLabel(a)), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    if (saving) SaveToPlaylistDialog(item) { saving = false }
}
