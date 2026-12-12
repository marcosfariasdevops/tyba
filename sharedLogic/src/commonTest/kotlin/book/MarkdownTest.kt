package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val SAMPLE = """
# My Book

Intro with **bold**, *italic*, `code` and [a link](https://e.org/x).

## Chapter A

- one
- two

```
fenced
```

## Chapter B

Text B.<script>alert(1)</script>
""".trimIndent()

class MarkdownTest {
    private val doc = readMarkdown(SAMPLE)

    @Test fun theFirstHeadingNamesTheBook() {
        assertEquals("My Book", doc.title)
    }

    @Test fun chaptersSplitAtTheSharedHeadingLevel() {
        assertEquals(listOf("My Book", "Chapter A", "Chapter B"), doc.chapters.map { it.title })
        assertEquals(listOf("My Book", "Chapter A", "Chapter B"), doc.toc.map { it.title })
    }

    @Test fun inlineMarksAndLinksSurvive() {
        val runs = doc.chapters[0].blocks.filterIsInstance<Block.Paragraph>().flatMap { it.runs }
        assertTrue(runs.any { it.text == "bold" && TextMark.BOLD in it.marks })
        assertTrue(runs.any { it.text == "italic" && TextMark.ITALIC in it.marks })
        assertTrue(runs.any { it.text == "code" && TextMark.CODE in it.marks })
        assertTrue(runs.any { it.text == "a link" && it.link == "https://e.org/x" })
    }

    @Test fun listsAndFencedCodeBecomeBlocks() {
        val blocks = doc.chapters[1].blocks
        assertEquals(2, blocks.count { it is Block.ListItem })
        assertTrue(blocks.any { it is Block.Preformatted && "fenced" in it.text })
    }

    @Test fun scriptsAreDropped() {
        assertEquals("Text B.", doc.chapters[2].blocks.last().text)
    }

    @Test fun withoutSharedHeadingsItIsOneChapter() {
        val one = readMarkdown("# Only\n\nText.\n\n### Deep\n\nMore.")
        assertEquals(1, one.chapters.size)
        assertEquals("Only", one.title)
        assertEquals(1, readMarkdown("Just words.").chapters.size)
    }

    @Test fun withoutHeadingsTheFirstLineNamesTheBookAndEmptyIsUntitled() {
        assertEquals("Just words.", readMarkdown("Just words.\n\nMore.").title)
        assertEquals("Untitled", readMarkdown("").title)
    }
}
