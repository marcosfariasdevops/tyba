package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toJavaLocalDateTime
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Which DRM-like files [testEpub] adds. */
public enum class EpubDrm { NONE, RIGHTS, ENCRYPTED, FONT_OBFUSCATION }

/** A valid 1x1 PNG. */
public val TINY_PNG: ByteArray = (
    "89504E470D0A1A0A0000000D49484452000000010000000108060000001F15C489" +
        "0000000A49444154789C63000100000500010D0A2DB40000000049454E44AE426082"
    ).chunked(2).map { it.toInt(16).toByte() }.toByteArray()

private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private val TEST_EPUB_ENTRY_TIME: LocalDateTime = LocalDateTime(2020, 1, 1, 0, 0)

// why: a ZipEntry with no time takes the clock's, so two calls a 2-second tick apart gave different bytes and a different book hash (#518)
private fun entry(name: String) = ZipEntry(name).apply { timeLocal = TEST_EPUB_ENTRY_TIME.toJavaLocalDateTime() }

private fun ZipOutputStream.put(name: String, data: ByteArray) {
    putNextEntry(entry(name))
    write(data)
    closeEntry()
}

/**
 * A tiny EPUB as bytes. [chapters] are (href relative to [opfDir], body markup) pairs, [images] and [cover] paths are relative to [opfDir] too.
 * [tocXml] replaces the whole nav (version 3) or NCX (version 2) file when given.
 */
public fun testEpub(
    title: String = "A Test Book",
    authors: List<String> = listOf("Ann Author"),
    language: String = "en",
    chapters: List<Pair<String, String>> = listOf(
        "c1.xhtml" to "<h1>One</h1><p>First chapter.</p>",
        "c2.xhtml" to "<h1>Two</h1><p>Second chapter.</p>",
    ),
    version: Int = 3,
    images: Map<String, ByteArray> = emptyMap(),
    cover: String? = null,
    fixedLayout: Boolean = false,
    rightToLeft: Boolean = false,
    drm: EpubDrm = EpubDrm.NONE,
    opfDir: String = "OEBPS",
    withToc: Boolean = true,
    tocXml: String? = null,
): ByteArray {
    fun path(name: String) = if (opfDir.isEmpty()) name else "$opfDir/$name"
    val tocName = if (version >= 3) "nav.xhtml" else "toc.ncx"
    fun heading(body: String, href: String) = Regex("<h1>(.*?)</h1>").find(body)?.groupValues?.get(1) ?: href
    val nav = tocXml ?: if (version >= 3) {
        val lis = chapters.joinToString("") { (href, body) -> "<li><a href=\"$href\">${heading(body, href)}</a></li>" }
        """<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops"><head><title>Contents</title></head><body><nav epub:type="toc"><ol>$lis</ol></nav></body></html>"""
    } else {
        val points = chapters.withIndex().joinToString("") { (i, c) ->
            "<navPoint id=\"n$i\" playOrder=\"${i + 1}\"><navLabel><text>${heading(c.second, c.first)}</text></navLabel><content src=\"${c.first}\"/></navPoint>"
        }
        """<?xml version="1.0" encoding="UTF-8"?><ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1"><head/><docTitle><text>${esc(title)}</text></docTitle><navMap>$points</navMap></ncx>"""
    }
    val manifest = buildString {
        if (withToc) {
            append(
                if (version >= 3) {
                    "<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>"
                } else {
                    "<item id=\"ncx\" href=\"toc.ncx\" media-type=\"application/x-dtbncx+xml\"/>"
                },
            )
        }
        chapters.forEachIndexed { i, (href, _) -> append("<item id=\"c$i\" href=\"$href\" media-type=\"application/xhtml+xml\"/>") }
        images.keys.forEachIndexed { i, href ->
            val type = if (href.endsWith(".png")) "image/png" else "image/jpeg"
            val props = if (href == cover && version >= 3) " properties=\"cover-image\"" else ""
            append("<item id=\"img$i\" href=\"$href\" media-type=\"$type\"$props/>")
        }
    }
    val coverId = cover?.let { c -> images.keys.indexOf(c).takeIf { it >= 0 }?.let { "img$it" } }
    val metadata = buildString {
        append("<dc:title>${esc(title)}</dc:title>")
        authors.forEach { append("<dc:creator>${esc(it)}</dc:creator>") }
        append("<dc:language>$language</dc:language><dc:identifier id=\"uid\">urn:uuid:test</dc:identifier>")
        if (fixedLayout) append("<meta property=\"rendition:layout\">pre-paginated</meta>")
        if (version < 3 && coverId != null) append("<meta name=\"cover\" content=\"$coverId\"/>")
    }
    val dir = if (rightToLeft) " page-progression-direction=\"rtl\"" else ""
    val tocAttr = if (version < 3 && withToc) " toc=\"ncx\"" else ""
    val spine = chapters.indices.joinToString("") { "<itemref idref=\"c$it\"/>" }
    val opf = """<?xml version="1.0" encoding="UTF-8"?><package xmlns="http://www.idpf.org/2007/opf" version="$version.0" unique-identifier="uid"><metadata xmlns:dc="http://purl.org/dc/elements/1.1/">$metadata</metadata><manifest>$manifest</manifest><spine$tocAttr$dir>$spine</spine></package>"""

    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        val mime = "application/epub+zip".encodeToByteArray()
        zip.putNextEntry(
            entry("mimetype").apply {
                method = ZipEntry.STORED
                size = mime.size.toLong()
                compressedSize = mime.size.toLong()
                crc = CRC32().apply { update(mime) }.value
            },
        )
        zip.write(mime)
        zip.closeEntry()
        zip.put(
            "META-INF/container.xml",
            """<?xml version="1.0"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="${path("content.opf")}" media-type="application/oebps-package+xml"/></rootfiles></container>""".encodeToByteArray(),
        )
        zip.put(path("content.opf"), opf.encodeToByteArray())
        for ((href, body) in chapters) {
            val doc = """<?xml version="1.0" encoding="UTF-8"?><html xmlns="http://www.w3.org/1999/xhtml"><head><title>${esc(href)}</title></head><body>$body</body></html>"""
            zip.put(path(href), doc.encodeToByteArray())
        }
        images.forEach { (href, data) -> zip.put(path(href), data) }
        if (withToc) zip.put(path(tocName), nav.encodeToByteArray())
        when (drm) {
            EpubDrm.NONE -> Unit

            EpubDrm.RIGHTS -> zip.put("META-INF/rights.xml", "<rights/>".encodeToByteArray())

            EpubDrm.ENCRYPTED -> zip.put("META-INF/encryption.xml", encryption("http://www.w3.org/2001/04/xmlenc#aes128-cbc", path("c1.xhtml")).encodeToByteArray())

            EpubDrm.FONT_OBFUSCATION -> {
                zip.put("META-INF/encryption.xml", encryption("http://www.idpf.org/2008/embedding", path("font.otf")).encodeToByteArray())
                zip.put(path("font.otf"), byteArrayOf(1, 2, 3))
            }
        }
    }
    return out.toByteArray()
}

private fun encryption(algorithm: String, uri: String) = """<?xml version="1.0"?><encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container" xmlns:enc="http://www.w3.org/2001/04/xmlenc#"><enc:EncryptedData><enc:EncryptionMethod Algorithm="$algorithm"/><enc:CipherData><enc:CipherReference URI="$uri"/></enc:CipherData></enc:EncryptedData></encryption>"""
