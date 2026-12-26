package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.TextNode

/** [resolve] maps an href or src as written to the stored target, or null to drop the link or image. */
public fun htmlBlocks(html: String, resolve: (String) -> String? = { it }): ChapterBlocks = htmlBlocks(html, resolve, resolve)

internal fun htmlBlocks(html: String, resolveLink: (String) -> String?, resolveImage: (String) -> String?): ChapterBlocks {
    val doc = Ksoup.parse(html)
    val converter = HtmlConverter(resolveLink, resolveImage)
    converter.walk(doc.body(), Ctx())
    return converter.finish(doc.title())
}

private val DROPPED = setOf("head", "script", "style", "noscript", "template")
private val BLOCKS = setOf(
    "h1", "h2", "h3", "h4", "h5", "h6", "p", "div", "section", "article", "aside", "header", "footer", "main", "nav", "figure",
    "figcaption", "blockquote", "ul", "ol", "li", "pre", "hr", "img", "image", "svg:image", "svg", "table", "dl", "dt", "dd",
    "center", "address", "details", "summary", "fieldset", "form", "body", "caption", "tr", "td", "th", "thead", "tbody", "tfoot",
)
private val MARKS = mapOf(
    "em" to TextMark.ITALIC, "i" to TextMark.ITALIC, "cite" to TextMark.ITALIC, "var" to TextMark.ITALIC, "dfn" to TextMark.ITALIC,
    "strong" to TextMark.BOLD, "b" to TextMark.BOLD, "u" to TextMark.UNDERLINE, "ins" to TextMark.UNDERLINE,
    "s" to TextMark.STRIKE, "strike" to TextMark.STRIKE, "del" to TextMark.STRIKE,
    "code" to TextMark.CODE, "kbd" to TextMark.CODE, "samp" to TextMark.CODE, "tt" to TextMark.CODE,
    "sup" to TextMark.SUPERSCRIPT, "sub" to TextMark.SUBSCRIPT, "small" to TextMark.SMALL,
)
private val IMAGES = setOf("img", "image", "svg:image")

private fun Char.isHtmlSpace(): Boolean = this == ' ' || this == '\n' || this == '\t' || this == '\r' || this == '\u000C'

/** Where the walk is: the indentation and centring that apply, extra marks, and the list item that owns the next text. */
private class Ctx(
    val indent: Int = 0,
    val centered: Boolean = false,
    val marks: Set<TextMark> = emptySet(),
    val caption: Boolean = false,
    val listDepth: Int = 0,
    val item: ListMark? = null,
) {
    fun copy(
        indent: Int = this.indent,
        centered: Boolean = this.centered,
        marks: Set<TextMark> = this.marks,
        caption: Boolean = this.caption,
        listDepth: Int = this.listDepth,
        item: ListMark? = this.item,
    ) = Ctx(indent, centered, marks, caption, listDepth, item)
}

private class ListMark(val marker: String, val depth: Int) {
    var used = false
}

private data class InlineLink(val target: String, val noteReference: Boolean)

/** A run being built. Its text grows and is trimmed in place: a chapter of lines split by `<br>` is one run a line. */
private class OpenRun(val marks: Set<TextMark>, val link: String?, val noteReference: Boolean) {
    val text = StringBuilder()
}

/** Collapses whitespace as it receives text, and merges neighbouring runs that look the same. */
private class Inline {
    private val runs = ArrayList<OpenRun>()
    private var space = true

    fun text(raw: String, marks: Set<TextMark>, link: InlineLink?) {
        val sb = StringBuilder()
        for (c in raw) {
            if (c.isHtmlSpace()) {
                if (!space) sb.append(' ')
                space = true
            } else {
                sb.append(c)
                space = false
            }
        }
        add(sb.toString(), marks, link)
    }

    fun lineBreak(marks: Set<TextMark>, link: InlineLink?) {
        trimEnd()
        add("\n", marks, link)
        space = true
    }

    fun take(): List<Run> {
        trimEnd()
        while (runs.isNotEmpty() && runs.first().text.all { it.isHtmlSpace() }) runs.removeAt(0)
        val out = runs.mapIndexed { i, run ->
            val text = run.text.toString()
            Run(if (i == 0) text.trimStart { it.isHtmlSpace() } else text, run.marks, run.link, run.noteReference)
        }
        runs.clear()
        space = true
        return out
    }

    private fun trimEnd() {
        while (runs.isNotEmpty()) {
            val text = runs.last().text
            var end = text.length
            while (end > 0 && text[end - 1].isHtmlSpace()) end--
            text.setLength(end)
            if (end > 0) return
            runs.removeAt(runs.lastIndex)
        }
    }

    private fun add(s: String, marks: Set<TextMark>, link: InlineLink?) {
        if (s.isEmpty()) return
        val note = link?.noteReference == true
        val last = runs.lastOrNull()?.takeIf { it.marks == marks && it.link == link?.target && it.noteReference == note }
        (last ?: OpenRun(marks, link?.target, note).also { runs += it }).text.append(s)
    }
}

/** One stretch of inline content in progress; [make] turns it into a block when a block element or the end closes it. */
private class Scope(val ctx: Ctx, val make: (List<Run>) -> Block, val collect: ((List<Run>) -> Unit)? = null) {
    val buf = Inline()
}

private class HtmlConverter(
    private val resolveLink: (String) -> String?,
    private val resolveImage: (String) -> String?,
) {
    private val blocks = ArrayList<Block>()
    private val anchors = LinkedHashMap<String, Int>()
    private val pending = ArrayList<String>()
    private val anchorEnds = LinkedHashMap<String, Int>()
    private val noteAnchors = LinkedHashSet<String>()

    fun finish(docTitle: String): ChapterBlocks {
        if (blocks.isNotEmpty()) pending.forEach { anchors[it] = blocks.lastIndex }
        val heading = blocks.firstNotNullOfOrNull { (it as? Block.Heading)?.text?.takeIf { t -> t.isNotBlank() } }
        return ChapterBlocks(blocks, anchors, heading ?: docTitle.takeIf { it.isNotBlank() }, anchorEnds, noteAnchors)
    }

    private fun emit(b: Block) {
        blocks += b
        pending.forEach { anchors[it] = blocks.lastIndex }
        pending.clear()
    }

    private fun paragraphMaker(ctx: Ctx): (List<Run>) -> Block = { runs ->
        val item = ctx.item
        if (item != null && !item.used) {
            item.used = true
            Block.ListItem(runs, item.marker, item.depth)
        } else {
            Block.Paragraph(runs, ctx.indent, ctx.centered, ctx.caption)
        }
    }

    /** Mixed content: inline text gathers into blocks made by [make], block elements flush it and make their own. */
    fun walk(parent: Element, ctx: Ctx, make: (List<Run>) -> Block = paragraphMaker(ctx)) {
        val scope = Scope(ctx, make)
        walkChildren(parent, scope, ctx.marks, null)
        flush(scope)
    }

    private fun flush(scope: Scope) {
        val runs = scope.buf.take()
        if (runs.isEmpty()) return
        val collect = scope.collect
        if (collect != null) collect(runs) else emit(scope.make(runs))
    }

    private fun walkChildren(parent: Element, scope: Scope, marks: Set<TextMark>, link: InlineLink?) {
        for (node in parent.childNodes()) {
            if (node is TextNode) {
                scope.buf.text(node.getWholeText(), marks, link)
            } else if (node is Element) {
                handle(node, scope, marks, link)
            }
        }
    }

    private fun handle(el: Element, scope: Scope, marks: Set<TextMark>, link: InlineLink?) {
        if (isDropped(el)) return
        val blockElement = isBlock(el)
        if (blockElement) flush(scope)
        withAnchor(el) {
            if (blockElement) {
                block(el, scope.ctx.copy(centered = scope.ctx.centered || isCentered(el)))
            } else {
                inline(el, scope, marks, link)
            }
        }
    }

    private fun inline(el: Element, scope: Scope, marks: Set<TextMark>, link: InlineLink?) {
        val tag = el.normalName()
        when {
            tag == "br" -> scope.buf.lineBreak(marks, link)

            tag == "math" -> scope.buf.text(el.text(), marks, link)

            else -> {
                val href = if (tag == "a" && el.hasAttr("href")) resolveLink(el.attr("href")) else null
                val nextLink = href?.let { InlineLink(it, el.isNoteReference()) } ?: link
                val inner = marks + listOfNotNull(MARKS[tag])
                walkChildren(el, scope, inner, nextLink)
            }
        }
    }

    private fun block(el: Element, ctx: Ctx) {
        val tag = el.normalName()
        when {
            tag.length == 2 && tag[0] == 'h' && tag[1] in '1'..'6' ->
                walk(el, ctx) { Block.Heading(tag[1] - '0', it, ctx.centered) }

            tag == "blockquote" -> walk(el, ctx.copy(indent = ctx.indent + 1))

            tag == "ul" || tag == "ol" -> list(el, ctx)

            tag == "li" -> listItem(el, "•", ctx)

            tag == "pre" -> preformatted(el)

            tag == "hr" -> emit(Block.Rule)

            tag in IMAGES -> image(el)

            tag == "figcaption" || tag == "caption" -> walk(el, ctx.copy(caption = true))

            tag == "dt" -> walk(el, ctx.copy(marks = ctx.marks + TextMark.BOLD))

            tag == "dd" -> walk(el, ctx.copy(indent = ctx.indent + 1))

            tag == "table" -> table(el, ctx)

            else -> walk(el, ctx)
        }
    }

    private fun list(el: Element, ctx: Ctx) {
        var n = el.attr("start").trim().toIntOrNull() ?: 1
        val ordered = el.normalName() == "ol"
        val inner = ctx.copy(item = null)
        for (child in el.children()) {
            if (isDropped(child)) continue
            if (child.normalName() == "li") {
                withAnchor(child) {
                    listItem(child, if (ordered) "${n++}." else "•", inner.copy(centered = ctx.centered || isCentered(child)))
                }
            } else {
                handle(child, Scope(inner, paragraphMaker(inner)), inner.marks, null)
            }
        }
    }

    private fun listItem(el: Element, marker: String, ctx: Ctx) {
        walk(el, ctx.copy(listDepth = ctx.listDepth + 1, item = ListMark(marker, ctx.listDepth)))
    }

    private fun preformatted(el: Element) {
        el.select("[id]").forEach { registerIds(it) }
        val text = el.wholeText()
        if (text.isNotBlank()) emit(Block.Preformatted(text))
    }

    private fun image(el: Element) {
        val raw = listOf("src", "href", "xlink:href").firstNotNullOfOrNull { el.attr(it).takeIf { v -> v.isNotBlank() } } ?: return
        val src = resolveImage(raw) ?: return
        emit(Block.Image(src, el.attr("alt").takeIf { it.isNotBlank() }, plainInt(el.attr("width")), plainInt(el.attr("height"))))
    }

    private fun plainInt(s: String): Int? = s.trim().takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }?.toIntOrNull()

    private fun table(el: Element, ctx: Ctx) {
        for (child in el.children()) {
            if (isDropped(child)) continue
            withAnchor(child) {
                when (child.normalName()) {
                    "tr" -> row(child, ctx)
                    "thead", "tbody", "tfoot" -> table(child, ctx)
                    else -> block(child, ctx)
                }
            }
        }
    }

    private fun row(tr: Element, ctx: Ctx) {
        val cells = ArrayList<Run>()
        for (cell in tr.children()) {
            if (isDropped(cell) || cell.normalName() !in setOf("td", "th")) continue
            registerIds(cell)
            val parts = ArrayList<List<Run>>()
            val scope = Scope(ctx, paragraphMaker(ctx)) { parts += it }
            walkChildren(cell, scope, ctx.marks, null)
            flush(scope)
            val joined = parts.filter { it.isNotEmpty() }.flatMap { it + Run(" ") }.dropLast(1)
            if (joined.isEmpty()) continue
            if (cells.isNotEmpty()) cells += Run(" · ")
            cells += joined
        }
        if (cells.isNotEmpty()) emit(Block.Paragraph(merge(cells), ctx.indent, ctx.centered))
    }

    private fun merge(runs: List<Run>): List<Run> {
        val out = ArrayList<Run>()
        for (r in runs) {
            val last = out.lastOrNull()
            if (last != null && last.marks == r.marks && last.link == r.link && last.noteReference == r.noteReference) out[out.lastIndex] = last.copy(text = last.text + r.text) else out += r
        }
        return out
    }

    private fun registerIds(el: Element): String? {
        val id = el.attr("id").takeIf { it.isNotEmpty() }
        if (id != null) {
            pending += id
            anchorEnds.remove(id)
            if (el.isNote()) noteAnchors += id else noteAnchors -= id
        }
        if (el.normalName() == "a") el.attr("name").takeIf { it.isNotEmpty() }?.let { pending += it }
        return id
    }

    private inline fun withAnchor(el: Element, render: () -> Unit) {
        val id = registerIds(el)
        val start = blocks.size
        render()
        if (id != null && blocks.size - start > 1) anchorEnds[id] = blocks.size
    }

    private fun isBlock(el: Element): Boolean {
        val tag = el.normalName()
        return tag in BLOCKS || (tag == "math" && el.attr("display").equals("block", true))
    }

    private fun isDropped(el: Element): Boolean {
        if (el.normalName() in DROPPED || el.hasAttr("hidden")) return true
        if (el.attr("style").lowercase().filterNot { it.isWhitespace() }.contains("display:none")) return true
        return el.attr("epub:type").split(' ').any { it == "pagebreak" } || el.attr("role") == "doc-pagebreak"
    }

    private fun isCentered(el: Element): Boolean = el.normalName() == "center" || el.attr("style").lowercase().filterNot { it.isWhitespace() }.contains("text-align:center")
}

private fun Element.isNote(): Boolean = attr("epub:type").split(' ').any { it == "footnote" || it == "endnote" } ||
    attr("role") in setOf("doc-footnote", "doc-endnote")

private fun Element.isNoteReference(): Boolean = "noteref" in attr("epub:type").split(' ') || attr("role") == "doc-noteref"
