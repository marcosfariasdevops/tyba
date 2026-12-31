package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidth
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMargins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPageSlice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.PageMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.TINY_PNG
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.paginate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BookPageTest : UiTest() {
    private val widthDp = 360
    private val heightDp = 300

    private class Setup(val style: BookStyle, val measurer: TextMeasurer, val density: Density)

    private fun p(text: String) = Block.Paragraph(listOf(Run(text)))

    private fun words(n: Int) = (1..n).joinToString(" ") { "w$it" }

    private fun chapterOf(vararg blocks: Block) = BookChapter("c.xhtml", null, blocks.toList())

    private fun measure(setup: Setup, chapter: BookChapter, spread: Boolean = false): List<MeasuredBlock> {
        val widthPx = bookColumnWidthPx((widthDp * setup.density.density).toInt(), setup.style, setup.density, spread)
        return measureChapter(chapter, setup.style, setup.measurer, widthPx, heightDp * setup.density.density, setup.density)
    }

    @Composable
    private fun Host(book: OpenedBook?, chapter: BookChapter, measured: List<MeasuredBlock>, slice: BookPageSlice, style: BookStyle, onLink: (Run) -> Unit = {}) {
        Box(Modifier.size(widthDp.dp, heightDp.dp)) { BookPage(book ?: error("no book"), chapter, measured, slice, style, onLink) }
    }

    // why: Android takes one setContent per test, so the test hands what it draws to this one, once it has measured with the setup's text measurer
    private fun androidx.compose.ui.test.ComposeUiTest.withSetup(block: (Setup, show: (@Composable () -> Unit) -> Unit) -> Unit) {
        var setup: Setup? = null
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
        setContent {
            val style = bookStyle(BookFont.SERIF, 18, BookLineSpacing.NORMAL, BookMargins.NARROW, BookTheme.LIGHT)
            setup = Setup(style, rememberTextMeasurer(), LocalDensity.current)
            content?.invoke()
        }
        waitForIdle()
        block(checkNotNull(setup)) {
            content = it
            waitForIdle()
        }
    }

    private fun openWithImage(): OpenedBook {
        val lib = testGraph()
        val epub = testEpub(chapters = listOf("c1.xhtml" to "<p>Before</p><img src=\"img/a.png\" alt=\"A picture\"/>"), images = mapOf("img/a.png" to TINY_PNG))
        systemFileSystem().write(lib.localBooks.file("h1")) { write(epub) }
        return runBlocking { lib.localBooks.open("@device", "h1") }
    }

    @Test fun aSliceThatCutsAParagraphDrawsOnlyItsLines() = runComposeUiTest {
        withSetup { setup, show ->
            val chapter = chapterOf(p(words(400)))
            val measured = measure(setup, chapter)
            val pages = paginate(measured, heightDp * setup.density.density)
            assertTrue(pages.size >= 2, "the paragraph needs more than one page")
            val index = mutableIntStateOf(0)
            val book = openWithImage()
            show { Host(book, chapter, measured, pages[index.intValue], setup.style) }
            for (page in 0..1) {
                index.intValue = page
                waitForIdle()
                val node = onNodeWithText("w1 ", substring = true).fetchSemanticsNode()
                val results = mutableListOf<TextLayoutResult>()
                val _ = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                assertEquals(measured[0].lineBottoms.size, results.single().lineCount, "the drawn lines are the measured lines")
                val slice = pages[page]
                val top = if (slice.from.line == 0) 0f else measured[0].lineBottoms[slice.from.line - 1]
                assertEquals(-ceil(top).toInt(), node.positionInRoot.y.toInt(), "the text is pushed up past the lines of the earlier pages")
            }
            val text = chapter.blocks[0].let { (it as Block.Paragraph).runs.single().text }
            assertTrue(text.substring(measured[0].lineStarts[pages[1].from.line]).startsWith("w"), "page 1 starts at a line start")
            assertTrue(measured[0].lineStarts[pages[1].from.line] > 0, "page 1 opens later in the paragraph")
        }
    }

    @Test fun aHeadingStaysWithItsParagraphWhenItWouldEndAPage() = runComposeUiTest {
        withSetup { setup, _ ->
            var moved = false
            for (lines in 1..30) {
                val chapter = chapterOf(p(words(lines * 8)), Block.Heading(2, listOf(Run("Title"))), p(words(300)))
                val measured = measure(setup, chapter)
                val pages = paginate(measured, heightDp * setup.density.density)
                val page = pages.single { it.from.block <= 1 && (it.to.block > 1 || (it.to.block == 1 && it.to.line > 0)) }
                val next = PageMark(2, 1)
                assertTrue(page.to.block > next.block || (page.to.block == next.block && page.to.line >= next.line), "the page of the heading also has the next paragraph's first line")
                if (page.from == PageMark(1, 0)) moved = true
            }
            assertTrue(moved, "one of the layouts pushed the heading to a new page")
        }
    }

    @Test fun aLinkCallsBackWithItsStoredTarget() = runComposeUiTest {
        withSetup { setup, show ->
            val chapter = chapterOf(Block.Paragraph(listOf(Run("see "), Run("here", link = "c2.xhtml#n1"), Run(" please"))))
            val measured = measure(setup, chapter)
            val opened = mutableListOf<Run>()
            val book = openWithImage()
            show { Host(book, chapter, measured, paginate(measured, 10_000f).single(), setup.style) { opened += it } }
            // why: a touch lands on a glyph only at a pixel the layout decides; the click handler is the annotation's listener, so the test calls that listener from the semantics text
            val text = onNodeWithText("here", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single()
            val link = text.getLinkAnnotations(0, text.length).single().item as LinkAnnotation.Clickable
            link.linkInteractionListener?.onClick(link)
            assertEquals(listOf("c2.xhtml#n1"), opened.map { it.link })
        }
    }

    @Test fun anImageBlockShowsItsAltText() = runComposeUiTest {
        withSetup { setup, show ->
            val book = openWithImage()
            val chapter = book.document.chapters.single()
            assertTrue(chapter.blocks.any { it is Block.Image }, "the fixture has an image")
            val measured = measure(setup, chapter)
            show { Host(book, chapter, measured, paginate(measured, heightDp * setup.density.density).first(), setup.style) }
            onNodeWithContentDescription("A picture").assertExists()
        }
    }

    @Test fun themesUseTheirPaperAndInk() = runComposeUiTest {
        val styles = mutableMapOf<BookTheme, BookStyle>()
        setContent {
            for (theme in BookTheme.entries) {
                styles[theme] = bookStyle(
                    BookFont.SANS,
                    20,
                    BookLineSpacing.LOOSE,
                    BookMargins.WIDE,
                    theme,
                    BookAlignment.JUSTIFIED,
                    BookParagraphSpacing.LOOSE,
                    BookColumnWidth.WIDE,
                )
            }
        }
        waitForIdle()
        assertEquals(SepiaPaper, styles[BookTheme.SEPIA]?.background)
        assertEquals(SepiaInk, styles[BookTheme.SEPIA]?.content)
        assertEquals(CreamPaper, styles[BookTheme.CREAM]?.background)
        assertEquals(CreamInk, styles[BookTheme.CREAM]?.content)
        assertEquals(SlatePaper, styles[BookTheme.SLATE]?.background)
        assertEquals(SlateInk, styles[BookTheme.SLATE]?.content)
        assertEquals(BlackPaper, styles[BookTheme.BLACK]?.background)
        assertEquals(BlackInk, styles[BookTheme.BLACK]?.content)
        assertEquals(48.dp, styles[BookTheme.SEPIA]?.margin)
        assertEquals(820.dp, styles[BookTheme.SEPIA]?.maxColumn)
        assertEquals(TextAlign.Justify, styles[BookTheme.SEPIA]?.body?.textAlign)
    }

    @Test fun thePagePaddingUsesTwiceTheSideMarginAndClearsSystemInsets() = runComposeUiTest {
        var style: BookStyle? = null
        setContent { style = bookStyle(BookFont.SERIF, 18, BookLineSpacing.NORMAL, BookMargins.NORMAL, BookTheme.LIGHT) }
        waitForIdle()
        val normal = checkNotNull(style)
        assertEquals(48.dp, normal.verticalMargin)
        assertEquals(48.dp, bookPageTopPadding(normal))
        assertEquals(72.dp, bookPageTopPadding(normal, topInset = 24.dp))
        assertEquals(48.dp, bookPageBottomPadding(normal))
        assertEquals(72.dp, bookPageBottomPadding(normal, bottomInset = 24.dp))
        assertEquals(108.dp, bookPageBottomPadding(normal, bottomInset = 24.dp, statusReserve = BookStatusBarHeight))
    }

    @Test fun bundledFontsLoadAndMeasureCleanly() = runComposeUiTest {
        val chapter = chapterOf(p("Typography sample with regular, bold and italic words."))
        val measured = mutableMapOf<BookFont, List<MeasuredBlock>>()
        setContent {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            for (font in BookFont.entries) {
                val style = bookStyle(font, 18, BookLineSpacing.NORMAL, BookMargins.NORMAL, BookTheme.LIGHT)
                measured[font] = measureChapter(chapter, style, measurer, 300, 400f, density)
            }
        }
        waitForIdle()
        for (font in BookFont.entries) {
            assertTrue(measured.getValue(font).single().lineBottoms.isNotEmpty(), "$font should measure at least one line")
        }
    }

    @Test fun spreadPageDrawsTwoSlicesSideBySide() = runComposeUiTest {
        val spreadWidth = 900
        val chapter = chapterOf(p("Left-slot-text"), p("Right-slot-text"))
        withSetup { s, show ->
            val widthPx = bookColumnWidthPx((spreadWidth * s.density.density).toInt(), s.style, s.density, spread = true)
            val measured = measureChapter(chapter, s.style, s.measurer, widthPx, heightDp * s.density.density, s.density)
            val leftSlice = BookPageSlice(PageMark(0, 0), PageMark(1, 0))
            val rightSlice = BookPageSlice(PageMark(1, 0), PageMark(2, 0))
            val book = openWithImage()
            show {
                Box(Modifier.size(spreadWidth.dp, heightDp.dp)) {
                    BookSpreadPage(book, chapter, measured, leftSlice, rightSlice, s.style, {})
                }
            }
            val leftNode = onNodeWithText("Left-slot-text").fetchSemanticsNode()
            val rightNode = onNodeWithText("Right-slot-text").fetchSemanticsNode()
            assertTrue(leftNode.positionInRoot.x < rightNode.positionInRoot.x, "left slice renders left of right slice")
        }
    }
}
