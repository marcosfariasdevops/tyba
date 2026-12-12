package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.parser.Parser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import kotlin.coroutines.cancellation.CancellationException

/** Why an EPUB was refused (docs/reader.md). */
public enum class BookRejection { NOT_EPUB, DRM, FIXED_LAYOUT, TOO_LARGE, BROKEN }

/** The only exception the EPUB reader throws for bad input. */
public class BookRejected(public val reason: BookRejection, message: String, cause: Throwable? = null) : Exception(message, cause)

internal const val MAX_EPUB_BYTES: Long = 100L * 1024 * 1024
internal const val MAX_ENTRY_BYTES: Long = 16L * 1024 * 1024
internal const val MAX_ENTRIES: Int = 10_000

private const val CONTAINER = "META-INF/container.xml"
private const val RIGHTS = "META-INF/rights.xml"
private const val ENCRYPTION = "META-INF/encryption.xml"
private const val OPF_TYPE = "application/oebps-package+xml"
private const val NCX_TYPE = "application/x-dtbncx+xml"
private val CONTENT_TYPES = setOf("application/xhtml+xml", "text/html")
private val FONT_OBFUSCATION = setOf("http://www.idpf.org/2008/embedding", "http://ns.adobe.com/pdf/enc#RC")
private const val MAX_TOC_DEPTH = 32
private const val MAX_TOC_ENTRIES = 20_000

/** The entries of an EPUB zip. */
internal interface ZipSource : AutoCloseable {
    val names: Set<String>

    /** The uncompressed size when known. */
    fun size(name: String): Long?

    /** The entry's bytes; [BookRejected] with TOO_LARGE past [max] and BROKEN when it is missing or unreadable. */
    fun read(name: String, max: Long = MAX_ENTRY_BYTES): ByteArray
}

private fun InputStream.readCapped(max: Long): ByteArray {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = read(buf)
        if (n < 0) return out.toByteArray()
        out.write(buf, 0, n)
        if (out.size() > max) throw BookRejected(BookRejection.TOO_LARGE, "a resource is larger than $max bytes")
    }
}

private fun missing(name: String) = BookRejected(BookRejection.BROKEN, "missing entry $name")

internal class FileZip(file: File) : ZipSource {
    private val zip: ZipFile
    override val names: Set<String>

    init {
        if (file.length() > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
        zip = try {
            ZipFile(file)
        } catch (e: IOException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        }
        try {
            if (zip.size() > MAX_ENTRIES) throw BookRejected(BookRejection.TOO_LARGE, "more than $MAX_ENTRIES entries")
            names = zip.entries().asSequence().filterNot { it.isDirectory }.map { it.name }.toSet()
        } catch (e: BookRejected) {
            zip.close()
            throw e
        }
    }

    override fun size(name: String): Long? = try {
        zip.getEntry(name)?.size?.takeIf { it >= 0 }
    } catch (e: IllegalStateException) {
        throw BookRejected(BookRejection.BROKEN, "the archive is closed: ${e.message}", e)
    }

    override fun read(name: String, max: Long): ByteArray = try {
        val entry = zip.getEntry(name) ?: throw missing(name)
        zip.getInputStream(entry).use { it.readCapped(max) }
    } catch (e: IOException) {
        throw BookRejected(BookRejection.BROKEN, "unreadable entry $name: ${e.message}", e)
    } catch (e: IllegalStateException) {
        throw BookRejected(BookRejection.BROKEN, "the archive is closed: ${e.message}", e)
    }

    override fun close() = zip.close()
}

internal class BytesZip(bytes: ByteArray) : ZipSource {
    private val files = HashMap<String, ByteArray>()
    override val names: Set<String> get() = files.keys

    init {
        if (bytes.size > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the file is larger than 100 MB")
        var total = 0L
        var count = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    if (++count > MAX_ENTRIES) throw BookRejected(BookRejection.TOO_LARGE, "more than $MAX_ENTRIES entries")
                    if (e.isDirectory) continue
                    val data = zip.readCapped(MAX_ENTRY_BYTES)
                    total += data.size
                    if (total > MAX_EPUB_BYTES) throw BookRejected(BookRejection.TOO_LARGE, "the archive expands past 100 MB")
                    files[e.name] = data
                }
            }
        } catch (e: IOException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        } catch (e: IllegalArgumentException) {
            throw BookRejected(BookRejection.NOT_EPUB, "not a zip file: ${e.message}", e)
        }
    }

    override fun size(name: String): Long? = files[name]?.size?.toLong()

    override fun read(name: String, max: Long): ByteArray {
        val data = files[name] ?: throw missing(name)
        if (data.size > max) throw BookRejected(BookRejection.TOO_LARGE, "$name is larger than $max bytes")
        return data
    }

    override fun close() = files.clear()
}

public data class EpubTocEntry(val title: String, val href: String, val depth: Int)

/** A parsed EPUB: its metadata, reading order and table of contents, with access to the bytes of each resource. */
public class EpubPackage internal constructor(
    public val version: Int,
    public val title: String,
    public val authors: List<String>,
    public val language: String?,
    public val description: String?,
    /** The resolved hrefs of the content documents, in reading order. */
    public val spine: List<String>,
    public val toc: List<EpubTocEntry>,
    public val coverHref: String?,
    public val rightToLeft: Boolean,
    private val zip: ZipSource,
) : AutoCloseable {
    private fun entry(href: String) = if (href in zip.names) href else href.substringBefore('#')

    public fun has(href: String): Boolean = entry(href) in zip.names

    /** The resource's bytes (a `#fragment` is ignored); throws [BookRejected]. */
    public fun bytes(href: String, max: Long = MAX_ENTRY_BYTES): ByteArray = zip.read(entry(href), max)

    /** The resource as UTF-8 text without a byte-order mark. */
    public fun text(href: String): String = bytes(href).decodeToString().removePrefix("\uFEFF")

    override fun close(): Unit = zip.close()
}

/** Opens the EPUB at [file]; the package keeps the file open until [EpubPackage.close]. Throws [BookRejected] for a file it refuses. */
public fun openEpubPackage(file: File): EpubPackage = open(FileZip(file), file.name)

/** Reads an EPUB held in memory. Throws [BookRejected] for a file it refuses. */
public fun readEpubPackage(bytes: ByteArray): EpubPackage = open(BytesZip(bytes), null)

private fun open(zip: ZipSource, fileName: String?): EpubPackage {
    var ok = false
    try {
        val p = guarded { parse(zip, fileName) }
        ok = true
        return p
    } finally {
        if (!ok) zip.close()
    }
}

// why: ksoup, zip and charset code can throw anything on hostile input, and a refused book must always be a BookRejected
@Suppress("TooGenericExceptionCaught")
private inline fun <T> guarded(block: () -> T): T = try {
    block()
} catch (e: BookRejected) {
    throw e
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    throw BookRejected(BookRejection.BROKEN, "unreadable EPUB: ${e.message}", e)
}

private fun Element.local(): String = tagName().substringAfter(':').lowercase()

private fun Element.kids(name: String): List<Element> = children().filter { it.local() == name }

private fun Element.all(name: String): List<Element> = getAllElements().filter { it.local() == name }

private fun xml(bytes: ByteArray) = Ksoup.parse(bytes.decodeToString().removePrefix("\uFEFF"), parser = Parser.xmlParser())

private data class Item(val id: String, val href: String, val type: String, val properties: Set<String>)

internal fun parse(zip: ZipSource, fileName: String?): EpubPackage {
    val names = zip.names
    val container = if (CONTAINER in names) xml(zip.read(CONTAINER)) else null
    val roots = container?.all("rootfile")?.filter { it.attr("full-path").isNotBlank() }.orEmpty()
    val root = roots.firstOrNull { it.attr("media-type") == OPF_TYPE } ?: roots.firstOrNull()
    if (root == null) {
        val notEpub = container == null && "mimetype" !in names
        throw BookRejected(if (notEpub) BookRejection.NOT_EPUB else BookRejection.BROKEN, "no package document in the container")
    }
    checkDrm(zip)

    val opfPath = root.attr("full-path")
    if (opfPath !in names) throw BookRejected(BookRejection.BROKEN, "the package document $opfPath is missing")
    val opf = xml(zip.read(opfPath))
    val pkg = opf.all("package").firstOrNull() ?: throw BookRejected(BookRejection.BROKEN, "no package element")
    val version = if (pkg.attr("version").trim().startsWith("3")) 3 else 2
    val metadata = pkg.kids("metadata").firstOrNull()
    val meta = metadata?.children().orEmpty()
    fun values(name: String) = meta.filter { it.local() == name }.map { it.text().trim() }.filter { it.isNotEmpty() }

    if (meta.any { it.local() == "meta" && it.attr("property") == "rendition:layout" && it.text().trim() == "pre-paginated" }) {
        throw BookRejected(BookRejection.FIXED_LAYOUT, "fixed-layout books are not supported")
    }

    val items = pkg.kids("manifest").firstOrNull()?.kids("item").orEmpty().mapNotNull { e ->
        val href = resolveHref(opfPath, e.attr("href")) ?: return@mapNotNull null
        Item(e.attr("id"), href, e.attr("media-type").trim().lowercase(), e.attr("properties").split(' ', '\t', '\n').filter { it.isNotEmpty() }.toSet())
    }
    val byId = items.associateBy { it.id }
    val spineEl = pkg.kids("spine").firstOrNull() ?: throw BookRejected(BookRejection.BROKEN, "no spine")
    val itemrefs = spineEl.kids("itemref").mapNotNull { byId[it.attr("idref")] }
    if (itemrefs.isEmpty()) throw BookRejected(BookRejection.BROKEN, "the spine lists no manifest item")
    val spine = itemrefs.filter { it.type in CONTENT_TYPES }.map { it.href }
    if (spine.isEmpty()) throw BookRejected(BookRejection.BROKEN, "the spine has no content document")

    val coverId = meta.firstOrNull { it.local() == "meta" && it.attr("name") == "cover" }?.attr("content")
    val cover = items.firstOrNull { "cover-image" in it.properties } ?: coverId?.let { byId[it] }
    val title = values("title").firstOrNull() ?: fileName?.removeSuffix(".epub")?.takeIf { it.isNotBlank() } ?: "Untitled"
    return EpubPackage(
        version = version,
        title = title,
        authors = values("creator"),
        language = values("language").firstOrNull(),
        description = values("description").firstOrNull()?.let { Ksoup.parse(it).text().trim() }?.takeIf { it.isNotEmpty() },
        spine = spine,
        toc = readToc(zip, items, spineEl.attr("toc")),
        coverHref = cover?.href,
        rightToLeft = spineEl.attr("page-progression-direction").trim().equals("rtl", ignoreCase = true),
        zip = zip,
    )
}

private fun checkDrm(zip: ZipSource) {
    if (RIGHTS in zip.names) throw BookRejected(BookRejection.DRM, "the book carries a rights file")
    if (ENCRYPTION !in zip.names) return
    val other = xml(zip.read(ENCRYPTION)).all("encryptionmethod").any { it.attr("Algorithm").trim() !in FONT_OBFUSCATION }
    if (other) throw BookRejected(BookRejection.DRM, "the book is encrypted")
}

private fun readToc(zip: ZipSource, items: List<Item>, spineToc: String): List<EpubTocEntry> {
    val nav = items.firstOrNull { "nav" in it.properties }
    val ncx = items.firstOrNull { it.id == spineToc && spineToc.isNotEmpty() } ?: items.firstOrNull { it.type == NCX_TYPE }
    val out = ArrayList<EpubTocEntry>()
    when {
        nav != null && nav.href in zip.names -> readNav(zip.read(nav.href).decodeToString().removePrefix("\uFEFF"), nav.href, out)
        ncx != null && ncx.href in zip.names -> readNcx(zip.read(ncx.href), ncx.href, out)
    }
    return out
}

private fun readNav(html: String, base: String, out: MutableList<EpubTocEntry>) {
    val navs = Ksoup.parse(html).all("nav")
    val nav = navs.firstOrNull { "toc" in it.attr("epub:type").split(' ') } ?: navs.firstOrNull() ?: return
    val ol = nav.all("ol").firstOrNull() ?: return
    walkNav(ol, base, 0, out)
}

private fun walkNav(ol: Element, base: String, depth: Int, out: MutableList<EpubTocEntry>) {
    if (depth > MAX_TOC_DEPTH) return
    for (li in ol.kids("li")) {
        if (out.size >= MAX_TOC_ENTRIES) return
        val head = li.kids("a").firstOrNull() ?: li.kids("span").firstOrNull()
        val link = if (head?.local() == "a") head else li.all("a").firstOrNull()
        val title = head?.text()?.trim().orEmpty()
        val href = link?.attr("href")?.let { resolveHref(base, it) }
        if (href != null && title.isNotEmpty()) out += EpubTocEntry(title, href, depth)
        li.kids("ol").forEach { walkNav(it, base, depth + 1, out) }
    }
}

private fun readNcx(bytes: ByteArray, base: String, out: MutableList<EpubTocEntry>) {
    val map = xml(bytes).all("navmap").firstOrNull() ?: return
    walkNcx(map, base, 0, out)
}

private fun walkNcx(parent: Element, base: String, depth: Int, out: MutableList<EpubTocEntry>) {
    if (depth > MAX_TOC_DEPTH) return
    for (point in parent.kids("navpoint")) {
        if (out.size >= MAX_TOC_ENTRIES) return
        val title = point.kids("navlabel").firstOrNull()?.kids("text")?.firstOrNull()?.text()?.trim().orEmpty()
        val href = point.kids("content").firstOrNull()?.attr("src")?.let { resolveHref(base, it) }
        if (href != null && title.isNotEmpty()) out += EpubTocEntry(title, href, depth)
        walkNcx(point, base, depth + 1, out)
    }
}

private val scheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*:")

private fun percentDecode(s: String): String {
    if ('%' !in s) return s
    val out = ByteArrayOutputStream()
    var i = 0
    while (i < s.length) {
        val hi = if (s[i] == '%' && i + 2 < s.length) s[i + 1].digitToIntOrNull(16) else null
        val lo = if (hi != null) s[i + 2].digitToIntOrNull(16) else null
        if (hi != null && lo != null) {
            out.write(hi * 16 + lo)
            i += 3
        } else {
            val end = s.indexOf('%', i + 1).let { if (it < 0) s.length else it }
            out.write(s.substring(i, end).encodeToByteArray())
            i = end
        }
    }
    return out.toByteArray().decodeToString()
}

/** [href] (percent-decoded, fragment kept) resolved against the folder of [base], an entry name; null when it leaves the archive or is absolute (has a scheme). */
public fun resolveHref(base: String, href: String): String? {
    val trimmed = href.trim()
    if (scheme.containsMatchIn(trimmed)) return null
    val fragment = trimmed.substringAfter('#', "").let { if ('#' in trimmed) "#$it" else "" }
    val path = percentDecode(trimmed.substringBefore('#'))
    val folder = if (path.startsWith("/")) "" else base.substringBeforeLast('/', "")
    val parts = ArrayList<String>()
    val joined = if (path.isEmpty()) base else "$folder/$path"
    for (seg in joined.split('/')) {
        when (seg) {
            "", "." -> Unit
            ".." -> if (parts.isEmpty()) return null else parts.removeAt(parts.lastIndex)
            else -> parts += seg
        }
    }
    return parts.joinToString("/") + fragment
}
