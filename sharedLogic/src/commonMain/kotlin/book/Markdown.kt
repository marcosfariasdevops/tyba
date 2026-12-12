package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.html.HtmlGenerator
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

/**
 * A Markdown book (GitHub flavour): the text goes to HTML through JetBrains' parser and then through the same [htmlBlocks] as an EPUB chapter, so
 * it reads the same. Chapters start at the shallowest heading level used at least twice, else the book is one chapter; only http(s) links and
 * images are kept (docs/reader.md).
 */
public fun readMarkdown(text: String): BookDocument {
    if (text.isBlank()) return BookDocument(firstLineTitle(text), chapters = listOf(BookChapter("c0", null, emptyList())))
    val flavour = GFMFlavourDescriptor()
    val chars: CharSequence = text
    val tree = MarkdownParser(flavour, true, CancellationToken.NonCancellable).buildMarkdownTreeFromString(chars)
    val html = HtmlGenerator(text, tree, flavour).generateHtml()
    val parsed = htmlBlocks(html) { raw -> raw.trim().takeIf { it.isWebUrl() } }
    val headings = parsed.blocks.withIndex().filter { it.value is Block.Heading }.map { (i, b) -> i to b as Block.Heading }
    val splitLevel = headings.groupingBy { it.second.level }.eachCount().filterValues { it >= 2 }.keys.minOrNull()
    val starts = if (splitLevel == null) listOf(0) else listOf(0) + headings.filter { it.second.level == splitLevel && it.first > 0 }.map { it.first }
    val chapters = starts.mapIndexed { n, start ->
        val end = starts.getOrElse(n + 1) { parsed.blocks.size }
        val blocks = parsed.blocks.subList(start, end)
        val anchors = parsed.anchors.filterValues { it in start until end }.mapValues { it.value - start }
        BookChapter("c$n", blocks.firstOrNull { it is Block.Heading }?.text, blocks, anchors)
    }
    val base = splitLevel ?: headings.minOfOrNull { it.second.level } ?: 1
    val toc = headings.map { (i, h) ->
        val chapter = starts.indexOfLast { it <= i }
        TocEntry(h.text, chapter, i - starts[chapter], (h.level - base).coerceAtLeast(0))
    }
    return BookDocument(headings.firstOrNull()?.second?.text ?: firstLineTitle(text), chapters = chapters, toc = toc)
}
