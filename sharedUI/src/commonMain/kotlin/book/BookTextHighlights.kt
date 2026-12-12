package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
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
import org.jetbrains.compose.resources.stringResource

/** A background painted at canonical offsets. Temporary ranges can use the same layer as saved highlights. */
internal data class BookTextHighlight(val range: BookTextRange, val color: Color)

internal data class BookTextInteraction(
    val highlights: List<BookTextHighlight>,
    val onSelect: (BookTextRange) -> Unit,
    val onExtend: (Int) -> Unit,
    val followOffset: Int? = null,
    val onTap: (Int) -> Boolean,
)

internal val LocalBookTextInteraction = staticCompositionLocalOf<BookTextInteraction?> { null }

@Composable
internal fun BookInteractiveText(
    text: AnnotatedString,
    style: TextStyle,
    blockStart: Int,
    prefixLength: Int,
    modifier: Modifier = Modifier,
) {
    val interaction = LocalBookTextInteraction.current
    if (interaction == null) {
        BasicText(text, modifier, style)
        return
    }
    val current by rememberUpdatedState(interaction)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val source = remember(text, prefixLength) { text.text.substring(prefixLength) }
    val follow = interaction.followOffset?.takeIf { it in blockStart until blockStart + source.length }
    val bringIntoView = remember { BringIntoViewRequester() }
    val bounds = follow?.let { layout?.getBoundingBox(it - blockStart + prefixLength) }
    LaunchedEffect(bounds, follow) {
        if (bounds != null) bringIntoView.bringIntoView(bounds)
    }
    val select = stringResource(Res.string.book_selection_start)
    val extend = stringResource(Res.string.book_selection_extend)
    val actions = Modifier.semantics {
        if (source.isNotBlank()) {
            customActions = listOf(
                CustomAccessibilityAction(select) {
                    current.onSelect(BookTextRange(blockStart, blockStart + source.length))
                    true
                },
                CustomAccessibilityAction(extend) {
                    current.onExtend(blockStart + source.length)
                    true
                },
            )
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
        fun characterAt(position: Offset): Int? =
            layout?.getOffsetForPosition(position)?.minus(prefixLength)?.coerceIn(0, source.length)

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.type == PointerType.Mouse && !currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
            val start = characterAt(down.position) ?: return@awaitEachGesture
            val dragStart = if (down.type == PointerType.Mouse) {
                awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
            } else {
                awaitLongPressOrCancellation(down.id)
            }
            if (dragStart == null) {
                // why: a tap on a saved highlight or the second endpoint can be handled after the text's own link listener
                val up = currentEvent.changes.firstOrNull { it.id == down.id && !it.pressed && !it.isConsumed }
                if (up != null && current.onTap(blockStart + start)) up.consume()
                return@awaitEachGesture
            }
            val word = if (down.type == PointerType.Mouse) BookTextRange(start, start) else wordRangeAt(source, start)
            if (word != null) current.onSelect(BookTextRange(blockStart + word.start, blockStart + word.end))
            if (down.type == PointerType.Mouse) {
                characterAt(dragStart.position)?.let { current.onExtend(blockStart + it) }
            }
            dragStart.consume()
            drag(down.id) { change ->
                characterAt(change.position)?.let { current.onExtend(blockStart + it) }
                change.consume()
            }
        }
    }
    BasicText(text, modifier.bringIntoViewRequester(bringIntoView).then(actions).then(draws).then(gestures), style, onTextLayout = { layout = it })
}
