package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

public enum class TextMark { BOLD, ITALIC, UNDERLINE, STRIKE, CODE, SUPERSCRIPT, SUBSCRIPT, SMALL }

/** A stretch of text with the same marks; [link] is a resolved target (an http(s) URL, or "<chapterHref>#<id>" inside the book). */
public data class Run(
    val text: String,
    val marks: Set<TextMark> = emptySet(),
    val link: String? = null,
    val noteReference: Boolean = false,
)

public sealed interface Block {
    /** Characters this block counts in a text offset (docs/reader.md): its text length; 1 for an image or a rule. */
    public val length: Int

    public data class Heading(val level: Int, val runs: List<Run>, val centered: Boolean = false) : Block {
        override val length: Int get() = runs.sumOf { it.text.length }
    }

    public data class Paragraph(
        val runs: List<Run>,
        val indent: Int = 0,
        val centered: Boolean = false,
        val caption: Boolean = false,
    ) : Block {
        override val length: Int get() = runs.sumOf { it.text.length }
    }

    public data class ListItem(val runs: List<Run>, val marker: String, val depth: Int) : Block {
        override val length: Int get() = runs.sumOf { it.text.length }
    }

    public data class Preformatted(val text: String) : Block {
        override val length: Int get() = text.length
    }

    public data class Image(val src: String, val alt: String? = null, val width: Int? = null, val height: Int? = null) : Block {
        override val length: Int get() = 1
    }

    public data object Rule : Block {
        override val length: Int get() = 1
    }
}

public val Block.text: String
    get() = when (this) {
        is Block.Heading -> runs.joinToString("") { it.text }
        is Block.Paragraph -> runs.joinToString("") { it.text }
        is Block.ListItem -> runs.joinToString("") { it.text }
        is Block.Preformatted -> text
        is Block.Image, Block.Rule -> ""
    }

public data class BookChapter(
    val href: String,
    val title: String?,
    val blocks: List<Block>,
    val anchors: Map<String, Int> = emptyMap(),
    val anchorEnds: Map<String, Int> = emptyMap(),
    val noteAnchors: Set<String> = emptySet(),
) {
    /** Offset of each block's first character, plus the chapter length last (cached, see Offsets.kt). */
    internal val blockStarts: IntArray by lazy { cumulative(blocks.map { it.length + 1 }) }
}

public data class TocEntry(val title: String, val chapter: Int, val block: Int = 0, val depth: Int = 0)

public data class BookDocument(
    val title: String,
    val authors: List<String> = emptyList(),
    val language: String? = null,
    val description: String? = null,
    val chapters: List<BookChapter>,
    val toc: List<TocEntry> = emptyList(),
    val rightToLeft: Boolean = false,
) {
    /** Offset of each chapter's first character, plus the document length last (cached, see Offsets.kt). */
    internal val chapterStarts: IntArray by lazy { cumulative(chapters.map { it.length }) }
}

/** A place in a document: [chapter] and [block] indexes and a character [char] inside the block (0 for an image or a rule). */
public data class BookPosition(val chapter: Int, val block: Int, val char: Int = 0)

/** The result of converting one chapter's markup: blocks, anchor ids to block index, and a title guess. */
public data class ChapterBlocks(
    val blocks: List<Block>,
    val anchors: Map<String, Int>,
    val title: String?,
    val anchorEnds: Map<String, Int> = emptyMap(),
    val noteAnchors: Set<String> = emptySet(),
)
