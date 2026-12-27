package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.children
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FontSizeCapTest {
    private fun ttf(size: Int) = byteArrayOf(0, 1, 0, 0) + ByteArray(size - 4)

    @Test fun theCapIsTwentyMegabytes() = assertEquals(20L * 1024 * 1024, MAX_FONT_BYTES)

    @Test fun aFileOverTheCapIsRefusedBeforeItIsStored() = runBlocking {
        val lib = testGraph()
        // why: the test library's directory is shared with other tests, so compare with what was stored before
        val before = lib.localBooks.fontsDir.children().map { it.name }.toSet()
        assertFailsWith<InvalidFont> { lib.localBooks.importFont(ttf(MAX_FONT_BYTES.toInt() + 1)) { true } }
        assertEquals(before, lib.localBooks.fontsDir.children().map { it.name }.toSet())
    }
}
