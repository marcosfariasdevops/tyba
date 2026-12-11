package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class FontSizeCapTest {
    private fun ttf(size: Int) = byteArrayOf(0, 1, 0, 0) + ByteArray(size - 4)

    @Test fun theCapIsTwentyMegabytes() = assertEquals(20L * 1024 * 1024, MAX_FONT_BYTES)

    @Test fun aFileOverTheCapIsRefusedBeforeItIsStored() = runBlocking {
        val lib = testLibrary()
        assertFailsWith<InvalidFont> { lib.importCustomFont(ttf(MAX_FONT_BYTES.toInt() + 1)) { true } }
        assertEquals(0, lib.fontsDir.listFiles().orEmpty().count { it.name.endsWith(".font") && it.length() > MAX_FONT_BYTES })
    }
}
