package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.TextNode
import com.fleeksoft.ksoup.parser.Parser
import kotlin.io.encoding.Base64

/** A FictionBook 2 book: its [document] and the picture bytes of its `binary` elements, keyed by the src of the [Block.Image] that shows them. */
public class Fb2Book(public val document: BookDocument, public val images: Map<String, ByteArray>)

private const val IMAGE_PREFIX = "fb2:"
private const val MAX_DEPTH = 64
private const val TOC_TITLE_MAX = 60
private const val ENCODING_SCAN = 200
private val encodingDeclaration = Regex("""encoding\s*=\s*["']([A-Za-z0-9._:-]+)["']""")
private val INLINE_TAGS = mapOf("emphasis" to "em", "strong" to "strong", "strikethrough" to "s", "sub" to "sub", "sup" to "sup", "code" to "code")
private val notesBodies = setOf("notes", "comments")

private fun broken(message: String, cause: Throwable? = null) = BookRejected(BookRejection.BROKEN, message, cause)

private fun Element.local(): String = tagName().substringAfter(':').lowercase()

private fun Element.kids(vararg names: String): List<Element> = children().filter { it.local() in names }

private fun Element.hrefValue(): String? {
    for (a in attributes()) if (a.key == "href" || a.key.endsWith(":href")) return a.value
    return null
}

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun Element.plain(): String = text().trim()

/** One chapter to build: the section (or body) it comes from, the HTML before it, and its heading depth. */
private class Spec(val href: String, val title: String?, val source: List<Element>, val depth: Int, val lead: List<Element> = emptyList())

/** Writes FB2 elements as the HTML [htmlBlocks] reads; with [record], titled sections get an id so the table of contents can find their heading. */
private class Html(val record: Boolean) {
    val out = StringBuilder()
    val headings = ArrayList<Triple<String, String, Int>>()

    fun title(el: Element, level: Int, inSection: Boolean) {
        val text = el.kids("p").joinToString(" ") { it.plain() }.ifBlank { el.plain() }
        if (text.isBlank()) return
        val h = level.coerceAtMost(6)
        out.append("<h").append(h)
        if (record && inSection) {
            val id = "t${headings.size}"
            headings += Triple(id, text, level)
            out.append(" id=\"").append(id).append('"')
        }
        out.append('>').append(esc(text)).append("</h").append(h).append('>')
    }

    fun inline(el: Element, depth: Int) {
        if (depth > MAX_DEPTH) throw broken("elements nested too deep")
        for (node in el.childNodes()) {
            if (node is TextNode) {
                out.append(esc(node.getWholeText()))
            } else if (node is Element) {
                val tag = node.local()
                val wrap = INLINE_TAGS[tag]
                when {
                    tag == "image" -> image(node)

                    tag == "a" -> {
                        out.append("<a href=\"").append(esc(node.hrefValue().orEmpty())).append("\">")
                        inline(node, depth + 1)
                        out.append("</a>")
                    }

                    wrap != null -> {
                        out.append('<').append(wrap).append('>')
                        inline(node, depth + 1)
                        out.append("</").append(wrap).append('>')
                    }

                    else -> inline(node, depth + 1)
                }
            }
        }
    }

    fun image(el: Element) {
        val id = el.hrefValue()?.removePrefix("#") ?: return
        out.append("<img src=\"").append(IMAGE_PREFIX).append(esc(id)).append("\" alt=\"").append(esc(el.attr("alt"))).append("\"/>")
    }

    fun paragraph(el: Element, depth: Int, wrap: String = "p") {
        out.append('<').append(wrap).append('>')
        inline(el, depth)
        out.append("</").append(wrap).append('>')
    }

    /** [level] is the heading level a title here gets. */
    fun block(el: Element, level: Int, depth: Int) {
        if (depth > MAX_DEPTH) throw broken("elements nested too deep")
        when (el.local()) {
            "section" -> section(el, level, depth)

            "title" -> title(el, level, inSection = false)

            "p" -> paragraph(el, depth)

            "subtitle" -> paragraph(el, depth, "h6")

            "text-author" -> {
                out.append("<p><em>")
                inline(el, depth)
                out.append("</em></p>")
            }

            "image" -> image(el)

            "empty-line" -> Unit

            "poem" -> poem(el, level, depth)

            "epigraph", "cite", "annotation" -> {
                out.append("<blockquote>")
                el.children().forEach { block(it, level, depth + 1) }
                out.append("</blockquote>")
            }

            "table" -> el.select("tr").forEach { row ->
                out.append("<p>").append(esc(row.children().joinToString(" | ") { it.plain() })).append("</p>")
            }

            else -> el.children().forEach { block(it, level, depth + 1) }
        }
    }

    private fun poem(el: Element, level: Int, depth: Int) {
        for (part in el.children()) {
            if (part.local() != "stanza") {
                block(part, level, depth + 1)
                continue
            }
            out.append("<p>")
            part.kids("v").forEachIndexed { i, v ->
                if (i > 0) out.append("<br/>")
                inline(v, depth + 1)
            }
            out.append("</p>")
        }
    }

    private fun section(el: Element, level: Int, depth: Int) {
        val id = el.attr("id")
        out.append("<section").append(if (id.isNotEmpty()) " id=\"${esc(id)}\"" else "").append('>')
        for (child in el.children()) {
            when (child.local()) {
                "title" -> title(child, level, inSection = true)
                "section" -> block(child, level + 1, depth + 1)
                else -> block(child, level, depth + 1)
            }
        }
        out.append("</section>")
    }
}

// why: the declaration is ASCII, so each byte is read as one character (ISO-8859-1) to search it
private fun decodeDeclared(bytes: ByteArray): String {
    val head = buildString { for (i in 0 until minOf(bytes.size, ENCODING_SCAN)) append((bytes[i].toInt() and 0xFF).toChar()) }
    val name = encodingDeclaration.find(head)?.groupValues?.get(1)
    return (name?.let { decodeCharset(bytes, 0, bytes.size, it) }) ?: bytes.decodeToString()
}

private fun specs(bodies: List<Element>): List<Spec> {
    val list = ArrayList<Spec>()
    fun add(source: List<Element>, title: String?, depth: Int, lead: List<Element> = emptyList()) = list.add(Spec("c${list.size}", title, source, depth, lead))
    for (body in bodies) {
        if (body.attr("name").lowercase() in notesBodies) continue
        val sections = body.kids("section")
        if (sections.isEmpty()) {
            add(body.children(), null, 1)
            continue
        }
        val lead = body.children().filter { it.local() != "section" }
        sections.forEachIndexed { i, s ->
            add(listOf(s), s.kids("title").firstOrNull()?.let { t -> t.kids("p").joinToString(" ") { it.plain() }.ifBlank { t.plain() } }, 1, if (i == 0) lead else emptyList())
        }
    }
    for (body in bodies) {
        if (body.attr("name").lowercase() !in notesBodies) continue
        add(body.children().filter { it.local() != "title" }, body.kids("title").firstOrNull()?.plain()?.takeIf { it.isNotEmpty() }, 2)
    }
    return list
}

private fun person(a: Element): String {
    val parts = listOf("first-name", "middle-name", "last-name").mapNotNull { n -> a.kids(n).firstOrNull()?.plain()?.takeIf { it.isNotEmpty() } }
    return parts.joinToString(" ").ifEmpty { a.kids("nickname").firstOrNull()?.plain().orEmpty() }
}

/**
 * Reads a FictionBook 2 file (docs/reader.md): each top-level section of the main body is a chapter and the notes body the last one, notes
 * link to it; the declared encoding decodes the text. Throws [BookRejected] when it is not FB2.
 */
public fun readFb2(bytes: ByteArray): Fb2Book {
    try {
        return read(bytes)
    } catch (e: StackOverflowError) {
        throw broken("elements nested too deep", e)
    }
}

private fun read(bytes: ByteArray): Fb2Book {
    val utf16 = bytes.size >= 2 && ((bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) || (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()))
    // why: a UTF-16 file cannot be searched for its encoding declaration as bytes, so its byte order mark decides
    val xml = (if (utf16) decodeText(bytes) else decodeDeclared(bytes)).trimStart(Char(0xFEFF))
    val root = Ksoup.parse(xml, parser = Parser.xmlParser()).getAllElements().firstOrNull { it.local() == "fictionbook" } ?: throw broken("not a FictionBook document")
    val bodies = root.kids("body")
    if (bodies.isEmpty()) throw broken("no body")
    val binaries = HashMap<String, ByteArray>()
    for (b in root.kids("binary")) {
        val data = runCatching { Base64.Mime.withPadding(Base64.PaddingOption.PRESENT_OPTIONAL).decode(b.text().trim()) }.getOrNull()
        if (data != null && b.attr("id").isNotEmpty()) binaries[IMAGE_PREFIX + b.attr("id")] = data
    }
    val specs = specs(bodies)
    val chapterOf = HashMap<String, String>()
    for (s in specs) {
        for (el in s.source + s.lead) {
            if (el.hasAttr("id")) chapterOf.putIfAbsent(el.attr("id"), s.href)
            el.select("[id]").forEach { chapterOf.putIfAbsent(it.attr("id"), s.href) }
        }
    }
    val resolve = { raw: String ->
        val t = raw.trim()
        when {
            t.isWebUrl() -> t
            t.startsWith("#") -> chapterOf[t.substring(1)]?.let { "$it$t" }
            t in binaries -> t
            else -> null
        }
    }
    val toc = ArrayList<TocEntry>()
    val chapters = specs.mapIndexed { index, spec ->
        val html = Html(record = spec.depth == 1)
        html.out.append("<body>")
        spec.lead.forEach { html.block(it, 1, 1) }
        spec.source.forEach { html.block(it, spec.depth, 1) }
        html.out.append("</body>")
        val parsed = htmlBlocks(html.out.toString(), resolve)
        html.headings.forEach { (id, text, level) ->
            parsed.anchors[id]?.let { toc += TocEntry(text, index, it, (level - spec.depth).coerceAtLeast(0)) }
        }
        BookChapter(spec.href, spec.title, parsed.blocks, parsed.anchors)
    }
    val info = root.select("title-info").firstOrNull { it.local() == "title-info" }
    val authors = info?.kids("author")?.map { person(it) }?.filter { it.isNotEmpty() }.orEmpty()
    val description = info?.kids("annotation")?.firstOrNull()?.kids("p")?.joinToString("\n") { it.plain() }?.takeIf { it.isNotBlank() }
    val title = info?.kids("book-title")?.firstOrNull()?.plain()?.takeIf { it.isNotEmpty() } ?: "Untitled"
    val language = info?.kids("lang")?.firstOrNull()?.plain()?.takeIf { it.isNotEmpty() }
    val used = binaries.filterKeys { k -> chapters.any { c -> c.blocks.any { it is Block.Image && it.src == k } } }
    // why: a book whose sections have no titles still gets a table of contents, named by the first words of each chapter
    if (toc.isEmpty()) {
        specs.forEachIndexed { i, s ->
            if (s.depth == 1) toc += TocEntry(s.title ?: chapters[i].blocks.firstOrNull { it.text.isNotBlank() }?.text?.take(TOC_TITLE_MAX) ?: "Chapter ${toc.size + 1}", i)
        }
    }
    return Fb2Book(BookDocument(title, authors, language, description, chapters, toc), used)
}
