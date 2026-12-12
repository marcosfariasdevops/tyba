package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextRange
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.wordRangeAt
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_selection_extend
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_selection_start
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.stringResource
import kotlin.math.hypot

/** A background painted at canonical offsets. Temporary ranges can use the same layer as saved highlights. */
internal data class BookTextHighlight(val range: BookTextRange, val color: Color)

internal data class BookTextInteraction(
    val highlights: List<BookTextHighlight>,
    val targets: BookTextTargets,
    /** The range a selection extends from; null while there is none, so nothing offers to extend. */
    val anchor: BookTextRange?,
    val onSelect: (BookTextRange) -> Unit,
    val onExtend: (Int) -> Unit,
    val followOffset: Int? = null,
    val onTap: (Int) -> Boolean,
)

internal val LocalBookTextInteraction = staticCompositionLocalOf<BookTextInteraction?> { null }

/** How far a point is from a text on screen and the canonical offset the text holds nearest to it. */
internal class BookTextProbe(val distance: Float, val offset: Int)

internal fun interface BookTextTarget {
    fun probe(window: Offset): BookTextProbe?
}

/** The texts on screen, so a drag resolves its pointer against all of them and not only the text the drag began in. */
internal class BookTextTargets {
    private val targets = LinkedHashMap<Any, BookTextTarget>()

    fun add(key: Any, target: BookTextTarget) {
        targets[key] = target
    }

    fun remove(key: Any) {
        targets.remove(key)
    }

    /** The canonical offset under (or nearest to) a point given in window coordinates. */
    fun offsetAt(window: Offset): Int? = targets.values.mapNotNull { it.probe(window) }.minByOrNull { it.distance }?.offset
}

/** The part of a text the page shows: its vertical extent in the layout and the characters of the source (after the prefix) on those lines. */
private class VisibleText(val top: Float, val bottom: Float, val chars: BookTextRange)

private fun TextLayoutResult.visible(lines: IntRange?, prefixLength: Int, length: Int): VisibleText? {
    if (lineCount == 0) return null
    val first = (lines?.first ?: 0).coerceIn(0, lineCount - 1)
    val last = (lines?.last ?: (lineCount - 1)).coerceIn(first, lineCount - 1)
    val start = (getLineStart(first) - prefixLength).coerceIn(0, length)
    val end = (getLineEnd(last) - prefixLength).coerceIn(start, length)
    return VisibleText(getLineTop(first), getLineBottom(last), BookTextRange(start, end))
}

/** Where a gesture that began with a press went before the text claimed it. */
private sealed interface Hold {
    class Up(val change: PointerInputChange) : Hold

    class Dragged(val change: PointerInputChange) : Hold

    data object Held : Hold

    data object Cancelled : Hold
}

/** Waits on the initial pass, ahead of the text's own link handler, for the press to end, move past the slop or (with a [timeoutMs]) be held. */
private suspend fun AwaitPointerEventScope.awaitHold(down: PointerInputChange, timeoutMs: Long?): Hold {
    val slop = viewConfiguration.touchSlop
    val outcome = withTimeoutOrNull(timeoutMs ?: Long.MAX_VALUE) {
        var found: Hold? = null
        while (found == null) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
            found = when {
                change == null -> Hold.Cancelled
                !change.pressed -> Hold.Up(change)
                (change.position - down.position).getDistance() > slop -> Hold.Dragged(change)
                else -> null
            }
        }
        found
    }
    return outcome ?: Hold.Held
}

/**
 * Text of a book block with its highlights, selection gestures and accessibility actions. [lines] are the lines a page shows of a block it cuts;
 * null means the whole block.
 */
@Composable
internal fun BookInteractiveText(
    text: AnnotatedString,
    style: TextStyle,
    blockStart: Int,
    prefixLength: Int,
    modifier: Modifier = Modifier,
    lines: IntRange? = null,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val interaction = LocalBookTextInteraction.current
    if (interaction == null) {
        BasicText(text, modifier, style, onTextLayout = onTextLayout)
        return
    }
    val current by rememberUpdatedState(interaction)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val source = remember(text, prefixLength) { text.text.substring(prefixLength) }
    val follow = interaction.followOffset?.takeIf { it in blockStart until blockStart + source.length }
    val bringIntoView = remember { BringIntoViewRequester() }
    val bounds = follow?.let { layout?.getBoundingBox(it - blockStart + prefixLength) }
    LaunchedEffect(bounds, follow) {
        if (bounds != null) bringIntoView.bringIntoView(bounds)
    }
    val select = stringResource(Res.string.book_selection_start)
    val extend = stringResource(Res.string.book_selection_extend)
    val key = remember { Any() }
    DisposableEffect(interaction.targets, key) {
        interaction.targets.add(key) { window ->
            val result = layout
            val frame = coordinates?.takeIf { it.isAttached }
            val shown = result?.visible(lines, prefixLength, source.length)
            if (result == null || frame == null || shown == null || shown.chars.start == shown.chars.end) return@add null
            val local = frame.windowToLocal(window)
            val x = local.x.coerceIn(0f, result.size.width.toFloat())
            val y = local.y.coerceIn(shown.top, maxOf(shown.top, shown.bottom - 1f))
            val offset = (result.getOffsetForPosition(Offset(x, y)) - prefixLength).coerceIn(shown.chars.start, shown.chars.end)
            BookTextProbe(hypot(local.x - x, local.y - y), blockStart + offset)
        }
        onDispose { interaction.targets.remove(key) }
    }
    val actions = Modifier.semantics {
        // why: a block cut by a page offers only the lines that page shows, and extending is offered only when there is something to extend
        val shown = layout?.visible(lines, prefixLength, source.length)?.chars
        if (shown != null && shown.start < shown.end && source.isNotBlank()) {
            val anchor = current.anchor
            val choose = CustomAccessibilityAction(select) {
                current.onSelect(BookTextRange(blockStart + shown.start, blockStart + shown.end))
                true
            }
            customActions = if (anchor == null) {
                listOf(choose)
            } else {
                listOf(
                    choose,
                    CustomAccessibilityAction(extend) {
                        current.onExtend(if (anchor.start >= blockStart + shown.end) blockStart + shown.start else blockStart + shown.end)
                        true
                    },
                )
            }
        }
    }
    val draws = Modifier.drawWithContent {
        val result = layout
        if (result != null) {
            current.highlights.forEach { highlight ->
                highlight.range.intersect(blockStart, blockStart + source.length)?.let { range ->
                    drawPath(result.getPathForRange(range.start + prefixLength, range.end + prefixLength), highlight.color)
                }
            }
        }
        drawContent()
    }
    val gestures = Modifier.pointerInput(source, blockStart, prefixLength) {
        fun characterAt(position: Offset): Int? = layout?.getOffsetForPosition(position)?.minus(prefixLength)?.coerceIn(0, source.length)

        // why: the pointer is resolved against every text on screen, so a drag leaves the block it began in
        fun offsetAt(position: Offset): Int? = coordinates?.takeIf { it.isAttached }?.localToWindow(position)?.let { current.targets.offsetAt(it) } ?: characterAt(position)?.plus(blockStart)

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val mouse = down.type == PointerType.Mouse
            if (mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            val start = characterAt(down.position) ?: return@awaitEachGesture
            val hold = awaitHold(down, if (mouse) null else viewConfiguration.longPressTimeoutMillis)
            // why: a tap that selects or edits is consumed on the initial pass, before the link handler or a page-turn zone sees its release; any other tap goes on to them
            if (hold is Hold.Up) {
                if (current.onTap(blockStart + start)) hold.change.consume()
                return@awaitEachGesture
            }
            if (hold == Hold.Cancelled || (hold is Hold.Dragged && !mouse)) return@awaitEachGesture
            val word = if (mouse) BookTextRange(start, start) else wordRangeAt(source, start)
            if (word != null) current.onSelect(BookTextRange(blockStart + word.start, blockStart + word.end))
            if (hold is Hold.Dragged) {
                offsetAt(hold.change.position)?.let { current.onExtend(it) }
                hold.change.consume()
            } else {
                down.consume()
            }
            // why: the drag follows the pointer on the initial pass like the hold above, so a parent that consumes a move (a pager) cannot end the selection
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                offsetAt(change.position)?.let { current.onExtend(it) }
                change.consume()
            }
        }
    }
    BasicText(
        text,
        modifier.bringIntoViewRequester(bringIntoView).then(actions).then(Modifier.onGloballyPositioned { coordinates = it }).then(draws).then(gestures),
        style,
        onTextLayout = {
            layout = it
            onTextLayout(it)
        },
    )
}
