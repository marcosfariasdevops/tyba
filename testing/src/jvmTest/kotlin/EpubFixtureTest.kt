package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import java.io.ByteArrayInputStream
import java.time.LocalDateTime
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class EpubFixtureTest {
    @Test fun everyEntryHasTheSameFixedTimeSoTheSameArgumentsGiveTheSameBytes() {
        val times = ZipInputStream(ByteArrayInputStream(testEpub(drm = EpubDrm.FONT_OBFUSCATION))).use { zip ->
            generateSequence { zip.nextEntry }.map { it.timeLocal }.toSet()
        }
        assertEquals(setOf(LocalDateTime.of(2020, 1, 1, 0, 0)), times)
    }
}
