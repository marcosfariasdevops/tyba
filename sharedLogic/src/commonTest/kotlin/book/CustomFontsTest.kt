package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomFontsTest {
    private fun ttf(salt: Int = 0) = byteArrayOf(0, 1, 0, 0) + ByteArray(64) { (it + salt).toByte() }
    private fun otf() = "OTTO".encodeToByteArray() + ByteArray(64)
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test fun refsRoundTripAndRejectAnythingElse() {
        val hash = sha(ttf())
        assertEquals("custom:$hash", customFontRef(hash))
        assertEquals(hash, parseCustomFontRef("custom:$hash"))
        assertNull(parseCustomFontRef(""))
        assertNull(parseCustomFontRef("LITERATA"))
        assertNull(parseCustomFontRef("custom:../../etc/passwd"))
        assertNull(parseCustomFontRef("custom:abc"))
    }

    @Test fun trueTypeOpenTypeAndCollectionsAreFontData() {
        assertTrue(isFontData(ttf()))
        assertTrue(isFontData(otf()))
        assertTrue(isFontData("true".encodeToByteArray() + ByteArray(8)))
        assertFalse(isFontData(ByteArray(0)))
        assertFalse(isFontData("<html>".encodeToByteArray()))
    }

    @Test fun importCopiesUnderTheHashAndIsIdempotent() = runBlocking {
        val lib = testLibrary()
        val bytes = ttf(1)
        val ref = lib.localBooks.importFont(bytes) { true }
        assertEquals("custom:" + sha(bytes), ref)
        val file = lib.localBooks.fontFile(ref)!!.toFile()
        assertTrue(file.isFile)
        assertTrue(bytes.contentEquals(file.readBytes()))
        assertEquals(ref, lib.localBooks.importFont(bytes) { true })
    }

    @Test fun aFileThatIsNotAFontOrFailsToLoadLeavesNothing() = runBlocking {
        val lib = testLibrary()
        val junk = "not a font".encodeToByteArray()
        assertFailsWith<InvalidFont> { lib.localBooks.importFont(junk) { true } }
        val bytes = ttf(2)
        assertFailsWith<InvalidFont> { lib.localBooks.importFont(bytes) { false } }
        assertNull(lib.localBooks.fontFile(customFontRef(sha(bytes))))
        assertNull(lib.localBooks.fontFile(customFontRef(sha(junk))))
    }

    @Test fun aMissingOrMalformedRefHasNoFile() {
        val lib = testLibrary()
        assertNull(lib.localBooks.fontFile(customFontRef(sha(ttf(3)))))
        assertNull(lib.localBooks.fontFile("custom:../x"))
        assertNull(lib.localBooks.fontFile(""))
    }

    @Test fun prefsDefaultAndTravelWithAWork() = runBlocking {
        assertEquals("", BookCustomFontPref.default)
        assertTrue(BookHyphenationPref.default)
        assertEquals("reader.book.hyphenation", BookHyphenationPref.key)
        assertTrue(BookCustomFontPref in BookReaderPrefs)
        assertTrue(BookHyphenationPref in BookReaderPrefs)
        val lib = testLibrary()
        lib.set(BookCustomFontPref, "custom:x")
        assertEquals("custom:x", lib.pref(BookCustomFontPref).first())
    }
}
