package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TextEncodingTest {
    private val sample = "Ab" + Char(0xE9) + Char(0x20AC)

    private fun utf16(be: Boolean, text: String) = text.flatMap { c ->
        val hi = (c.code shr 8).toByte()
        val lo = c.code.toByte()
        if (be) listOf(hi, lo) else listOf(lo, hi)
    }.toByteArray()

    @Test fun utf16WithoutAByteOrderMarkDecodesInTheNamedOrder() {
        assertEquals(sample, decodeCharset(utf16(be = false, sample), 0, sample.length * 2, "UTF-16LE"))
        assertEquals(sample, decodeCharset(utf16(be = true, sample), 0, sample.length * 2, "UTF-16BE"))
    }

    @Test fun utf16WithAByteOrderMarkDecodesTextAndDropsTheMark() {
        assertEquals(sample, decodeText(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + utf16(be = false, sample)))
        assertEquals(sample, decodeText(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + utf16(be = true, sample)))
    }

    @Test fun windows1252MapsTheBytesIso88591LeavesAsControls() {
        assertEquals("" + Char(0x20AC) + Char(0x201C) + Char(0x2122), decodeCharset(byteArrayOf(0x80.toByte(), 0x93.toByte(), 0x99.toByte()), 0, 3, "windows-1252"))
        assertEquals("" + Char(0xE9), decodeCharset(byteArrayOf(0xE9.toByte()), 0, 1, "windows-1252"))
    }

    @Test fun decodesOnlyTheRequestedRange() {
        assertEquals("bc", decodeCharset("abcd".encodeToByteArray(), 1, 2, "UTF-8"))
    }

    @Test fun malformedBytesAreReplacedNotThrown() {
        val text = decodeCharset(byteArrayOf(0x61, 0xC3.toByte(), 0x28), 0, 3, "UTF-8")
        assertTrue(text != null && text.startsWith("a") && Char(0xFFFD) in text && text.endsWith("("))
    }

    @Test fun anUnknownOrIllegalCharsetNameGivesNull() {
        assertNull(decodeCharset(byteArrayOf(0x61), 0, 1, "no-such-charset"))
        assertNull(decodeCharset(byteArrayOf(0x61), 0, 1, "a:b"))
    }

    @Test fun legacyTextThatIsNotUtf8DecodesAsWindows1252() {
        assertEquals("caf" + Char(0xE9) + " " + Char(0x20AC), decodeText(byteArrayOf(0x63, 0x61, 0x66, 0xE9.toByte(), 0x20, 0x80.toByte())))
    }

    @Test fun anFb2DeclaringAnUnknownOrIllegalEncodingIsReadAsUtf8() {
        for (name in listOf("no-such-charset", "a:b")) {
            val xml = """<?xml version="1.0" encoding="$name"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>""" +
                "Kniga " + Char(0x0416) + """</book-title></title-info></description><body><section><p>x</p></section></body></FictionBook>"""
            assertEquals("Kniga " + Char(0x0416), readFb2(xml.encodeToByteArray()).document.title, name)
        }
    }

    @Test fun anFb2DeclaringWindows1251IsDecodedWithIt() {
        val head = """<?xml version="1.0" encoding="windows-1251"?><FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0"><description><title-info><book-title>"""
        val tail = """</book-title></title-info></description><body><section><p>x</p></section></body></FictionBook>"""
        val title = byteArrayOf(0xCA.toByte(), 0xED.toByte(), 0xE8.toByte(), 0xE3.toByte(), 0xE0.toByte())
        assertEquals("" + Char(0x041A) + Char(0x043D) + Char(0x0438) + Char(0x0433) + Char(0x0430), readFb2(head.encodeToByteArray() + title + tail.encodeToByteArray()).document.title)
    }
}
