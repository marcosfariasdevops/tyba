package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Block
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookChapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacing
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMargins
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPageSlice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSize
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTheme
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MeasuredBlock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.OpenedBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.PageMark
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.Run
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.TINY_PNG
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.localBookFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.openBook
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.paginate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.testEpub
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class BookPageTest {
    private val widthDp = 360
    private val heightDp = 300

    private class Setup(val style: BookStyle, val measurer: TextMeasurer, val density: Density)

    private fun p(text: String) = Block.Paragraph(listOf(Run(text)))

    private fun words(n: Int) = (1..n).joinToString(" ") { "w$it" }

    private fun chapterOf(vararg blocks: Block) = BookChapter("c.xhtml", null, blocks.toList())

    private fun measure(setup: Setup, chapter: BookChapter): List<MeasuredBlock> {
        val widthPx = bookColumnWidthPx((widthDp * setup.density.density).toInt(), setup.style, setup.density)
        return measureChapter(chapter, setup.style, setup.measurer, widthPx, heightDp * setup.density.density, setup.density)
    }

    @Composable
    private fun Host(book: OpenedBook?, chapter: BookChapter, measured: List<MeasuredBlock>, slice: BookPageSlice, style: BookStyle, onLink: (String) -> Unit = {}) {
        Box(Modifier.size(widthDp.dp, heightDp.dp)) { BookPage(book ?: error("no book"), chapter, measured, slice, style, onLink) }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.withSetup(block: (Setup) -> Unit) {
        var setup: Setup? = null
        setContent {
            val style = bookStyle(BookFont.SERIF, BookTextSize.M, BookLineSpacing.NORMAL, BookMargins.NARROW, BookTheme.LIGHT)
            setup = Setup(style, rememberTextMeasurer(), LocalDensity.current)
        }
        waitForIdle()
        block(checkNotNull(setup))
    }

    private fun openWithImage(): OpenedBook {
        val lib = testLibrary()
        val epub = testEpub(chapters = listOf("c1.xhtml" to "<p>Before</p><img src=\"img/a.png\" alt=\"A picture\"/>"), images = mapOf("img/a.png" to TINY_PNG))
        lib.localBookFile("h1").writeBytes(epub)
        return runBlocking { lib.openBook("@device", "h1") }
    }

    @Test fun aSliceThatCutsAParagraphDrawsOnlyItsLines() = runComposeUiTest {
        withSetup { setup ->
            val chapter = chapterOf(p(words(400)))
            val measured = measure(setup, chapter)
            val pages = paginate(measured, heightDp * setup.density.density)
            assertTrue(pages.size >= 2, "the paragraph needs more than one page")
            val index = mutableIntStateOf(0)
            setContent { Host(openWithImage(), chapter, measured, pages[index.intValue], setup.style) }
            for (page in 0..1) {
                index.intValue = page
                waitForIdle()
                val node = onNodeWithText("w1 ", substring = true).fetchSemanticsNode()
                val results = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
                assertEquals(measured[0].lineBottoms.size, results.single().lineCount, "the drawn lines are the measured lines")
                val slice = pages[page]
                val top = if (slice.from.line == 0) 0f else measured[0].lineBottoms[slice.from.line - 1]
                assertEquals(-Math.ceil(top.toDouble()).toInt(), node.positionInRoot.y.toInt(), "the text is pushed up past the lines of the earlier pages")
            }
            val text = chapter.blocks[0].let { (it as Block.Paragraph).runs.single().text }
            assertTrue(text.substring(measured[0].lineStarts[pages[1].from.line]).startsWith("w"), "page 1 starts at a line start")
            assertTrue(measured[0].lineStarts[pages[1].from.line] > 0, "page 1 opens later in the paragraph")
        }
    }

    @Test fun aHeadingStaysWithItsParagraphWhenItWouldEndAPage() = runComposeUiTest {
        withSetup { setup ->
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
        withSetup { setup ->
            val chapter = chapterOf(Block.Paragraph(listOf(Run("see "), Run("here", link = "c2.xhtml#n1"), Run(" please"))))
            val measured = measure(setup, chapter)
            val opened = mutableListOf<String>()
            setContent { Host(openWithImage(), chapter, measured, paginate(measured, 10_000f).single(), setup.style) { opened += it } }
            // why: a touch lands on a glyph only at a pixel the layout decides; the click handler is the annotation's listener, so the test calls that listener from the semantics text
            val text = onNodeWithText("here", substring = true).fetchSemanticsNode().config[SemanticsProperties.Text].single()
            val link = text.getLinkAnnotations(0, text.length).single().item as androidx.compose.ui.text.LinkAnnotation.Clickable
            link.linkInteractionListener?.onClick(link)
            assertEquals(listOf("c2.xhtml#n1"), opened)
        }
    }

    @Test fun anImageBlockShowsItsAltText() = runComposeUiTest {
        withSetup { setup ->
            val book = openWithImage()
            val chapter = book.document.chapters.single()
            assertTrue(chapter.blocks.any { it is Block.Image }, "the fixture has an image")
            val measured = measure(setup, chapter)
            setContent { Host(book, chapter, measured, paginate(measured, heightDp * setup.density.density).first(), setup.style) }
            onNodeWithContentDescription("A picture").assertExists()
        }
    }

    @Test fun theSepiaThemeUsesTheSepiaPaper() = runComposeUiTest {
        var style: BookStyle? = null
        setContent { style = bookStyle(BookFont.SANS, BookTextSize.L, BookLineSpacing.LOOSE, BookMargins.WIDE, BookTheme.SEPIA) }
        waitForIdle()
        assertEquals(SepiaPaper, style?.background)
        assertEquals(SepiaInk, style?.content)
        assertEquals(48.dp, style?.margin)
    }
}
