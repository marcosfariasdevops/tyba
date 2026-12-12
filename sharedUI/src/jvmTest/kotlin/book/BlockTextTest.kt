package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookDocument
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.TextMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.text
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class BlockTextTest {
    private val linkColor = Color.Blue
    private val style = BookStyle(
        body = TextStyle(),
        headings = List(6) { TextStyle() },
        caption = TextStyle(),
        mono = TextStyle(),
        background = Color.White,
        content = Color.Black,
        link = linkColor,
        margin = 24.dp,
        paragraphGap = 10.dp,
    )

    private fun paragraph(vararg runs: Run) = Block.Paragraph(runs.toList())

    @Test fun marksBecomeSpanStylesOverTheirRange() {
        val text = paragraph(Run("plain "), Run("bold", setOf(TextMark.BOLD, TextMark.ITALIC)), Run(" gone", setOf(TextMark.UNDERLINE, TextMark.STRIKE))).annotated(style) {}
        assertEquals("plain bold gone", text.text)
        val bold = text.spanStyles.single { it.start == 6 }
        assertEquals(10, bold.end)
        assertEquals(FontWeight.Bold, bold.item.fontWeight)
        assertEquals(FontStyle.Italic, bold.item.fontStyle)
        val gone = text.spanStyles.single { it.start == 10 }
        assertEquals(TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough)), gone.item.textDecoration)
    }

    @Test fun scriptsAndSmallShrinkTheText() {
        val text = paragraph(Run("x", setOf(TextMark.SUPERSCRIPT)), Run("y", setOf(TextMark.SUBSCRIPT)), Run("z", setOf(TextMark.SMALL))).annotated(style) {}
        assertEquals(BaselineShift.Superscript, text.spanStyles[0].item.baselineShift)
        assertEquals(BaselineShift.Subscript, text.spanStyles[1].item.baselineShift)
        assertEquals(0.75f, text.spanStyles[0].item.fontSize.value)
        assertEquals(0.85f, text.spanStyles[2].item.fontSize.value)
    }

    @Test fun aLinkIsAClickableOverItsRangeThatCallsBack() {
        val opened = mutableListOf<Run>()
        val text = paragraph(Run("go "), Run("there", link = "c2.xhtml#a", noteReference = true), Run(" now")).annotated(style) { opened += it }
        val link = text.getLinkAnnotations(0, text.length).single()
        assertEquals(3, link.start)
        assertEquals(8, link.end)
        val clickable = link.item as LinkAnnotation.Clickable
        assertEquals("c2.xhtml#a", clickable.tag)
        assertEquals(linkColor, clickable.styles?.style?.color)
        clickable.linkInteractionListener?.onClick(clickable)
        assertEquals(listOf(Run("there", link = "c2.xhtml#a", noteReference = true)), opened)
    }

    @Test fun theTextIsTheBlocksTextAfterTheMarkerPrefix() {
        val item = Block.ListItem(listOf(Run("one "), Run("two", setOf(TextMark.BOLD))), marker = "1.", depth = 0)
        assertEquals("1. ${item.text}", item.annotated(style) {}.text)
        assertEquals(3, item.prefixLength())
        val p = paragraph(Run("abc"))
        assertEquals(p.text, p.annotated(style) {}.text)
        assertEquals(0, p.prefixLength())
        assertEquals("a\n b", Block.Preformatted("a\n b").annotated(style) {}.text)
    }

    @Test fun aWrappedListItemKeepsItsLineAcrossTheDrawnAndCanonicalOffsets() {
        val item = Block.ListItem(listOf(Run("alpha beta gamma delta")), marker = "10.", depth = 0)
        val drawnLineStart = 12 // the second wrapped line starts at "gamma" in "10. alpha beta gamma delta"
        val canonical = item.canonicalOffset(drawnLineStart)
        assertEquals(8, canonical)
        assertEquals(drawnLineStart, item.drawnOffset(canonical))
        assertEquals(0, item.canonicalOffset(2), "a drawn offset inside the marker is the block's start")
        val p = paragraph(Run("abc"))
        assertEquals(2, p.drawnOffset(2))
        assertEquals(2, p.canonicalOffset(2))
    }

    @Test fun aChapterIndexIsClampedEvenForADocumentWithNoChapters() {
        val empty = BookDocument(title = "t", chapters = emptyList())
        assertEquals(0, empty.clampedChapter(3))
        assertEquals(0, empty.clampedChapter(-1))
        val two = BookDocument(title = "t", chapters = List(2) { BookChapter("c$it.xhtml", null, listOf(paragraph(Run("x")))) })
        assertEquals(1, two.clampedChapter(5))
        assertEquals(0, two.clampedChapter(-2))
    }

    @Test fun anImageAndARuleHaveNoText() {
        assertEquals("", Block.Image("a.png").annotated(style) {}.text)
        assertEquals("", Block.Rule.annotated(style) {}.text)
    }

    @Test fun aCenteredBlockAlignsToTheCenterAndAListItemIndentsByItsDepth() {
        assertEquals(TextAlign.Center, style.textStyleFor(Block.Heading(1, listOf(Run("t")), centered = true)).textAlign)
        assertTrue(style.indentOf(Block.ListItem(emptyList(), "-", 2)) > style.indentOf(Block.ListItem(emptyList(), "-", 1)))
        assertNotNull(style.textStyleFor(Block.Rule))
    }
}
