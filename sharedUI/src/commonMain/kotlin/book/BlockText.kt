package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.TextMark

private const val SHIFTED_SIZE = 0.75f
private const val SMALL_SIZE = 0.85f

private fun Run.spanStyle(): SpanStyle {
    val decorations = buildList {
        if (TextMark.UNDERLINE in marks) add(TextDecoration.Underline)
        if (TextMark.STRIKE in marks) add(TextDecoration.LineThrough)
    }
    val shifted = TextMark.SUPERSCRIPT in marks || TextMark.SUBSCRIPT in marks
    return SpanStyle(
        fontWeight = if (TextMark.BOLD in marks) FontWeight.Bold else null,
        fontStyle = if (TextMark.ITALIC in marks) FontStyle.Italic else null,
        textDecoration = if (decorations.isEmpty()) null else TextDecoration.combine(decorations),
        fontFamily = if (TextMark.CODE in marks) FontFamily.Monospace else null,
        baselineShift = when {
            TextMark.SUPERSCRIPT in marks -> BaselineShift.Superscript
            TextMark.SUBSCRIPT in marks -> BaselineShift.Subscript
            else -> null
        },
        fontSize = when {
            shifted -> SHIFTED_SIZE.em
            TextMark.SMALL in marks -> SMALL_SIZE.em
            else -> TextUnit.Unspecified
        },
    )
}

private fun Block.runs(): List<Run> = when (this) {
    is Block.Heading -> runs
    is Block.Paragraph -> runs
    is Block.ListItem -> runs
    is Block.Preformatted, is Block.Image, Block.Rule -> emptyList()
}

/** Characters the drawn text has before the block's own text: a list item's marker and a space. */
internal fun Block.prefixLength(): Int = if (this is Block.ListItem) marker.length + 1 else 0

/** The drawn-text offset of a character of the block's own text. */
/** [chapter] kept inside the document; 0 when it has no chapters. */
internal fun BookDocument.clampedChapter(chapter: Int): Int = chapter.coerceIn(0, maxOf(0, chapters.lastIndex))

internal fun Block.drawnOffset(char: Int): Int = char + prefixLength()

/** The block's own character for a drawn-text offset; an offset inside the marker is the block's start. */
internal fun Block.canonicalOffset(drawn: Int): Int = (drawn - prefixLength()).coerceAtLeast(0)

/** The block's text with its marks and links; the text is the block's own, after [prefixLength] characters. Links pass their run to [onLink]. */
internal fun Block.annotated(style: BookStyle, onLink: (Run) -> Unit): AnnotatedString = buildAnnotatedString {
    if (this@annotated is Block.ListItem) append("$marker ")
    if (this@annotated is Block.Preformatted) append(text)
    for (run in runs()) {
        if (run.text.isEmpty()) continue
        val link = run.link
        if (link == null) {
            withStyle(run.spanStyle()) { append(run.text) }
        } else {
            val styles = TextLinkStyles(SpanStyle(color = style.link, textDecoration = TextDecoration.Underline))
            // why: a Url annotation makes Compose open the address itself; the app opens links through openWeb only
            withLink(LinkAnnotation.Clickable(tag = link, styles = styles) { onLink(run) }) {
                withStyle(run.spanStyle()) { append(run.text) }
            }
        }
    }
}

/** The one style the measurer and the drawing both use for [block], so their lines are the same lines. */
internal fun BookStyle.textStyleFor(block: Block): TextStyle = when (block) {
    is Block.Heading -> headings[(block.level - 1).coerceIn(0, headings.lastIndex)].withAlign(block.centered)
    is Block.Paragraph -> (if (block.caption) caption else body).withAlign(block.centered)
    is Block.ListItem -> body.copy(textAlign = TextAlign.Start)
    is Block.Preformatted -> mono
    is Block.Image, Block.Rule -> body
}

private fun TextStyle.withAlign(centered: Boolean): TextStyle = if (centered) copy(textAlign = TextAlign.Center) else this

/** How far a block is pushed in from the column's start: a paragraph's indent or a list item's depth, in steps. */
internal fun BookStyle.indentOf(block: Block): Dp = when (block) {
    is Block.Paragraph -> indentStep * block.indent
    is Block.ListItem -> indentStep * block.depth
    else -> 0.dp
}

/** The gap above a block when it does not open a page; a heading gets twice the paragraph gap. */
internal fun BookStyle.gapBefore(block: Block): Dp = if (block is Block.Heading) paragraphGap * 2 else paragraphGap
