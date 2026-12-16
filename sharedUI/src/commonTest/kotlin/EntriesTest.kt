package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.core.entryNumberText
import kotlin.test.Test
import kotlin.test.assertEquals

class EntriesTest {
    @Test fun wholeNumbersLoseTheirDecimal() = assertEquals("3", entryNumberText(3.0))

    @Test fun specialsKeepTheirDecimal() = assertEquals("12.5", entryNumberText(12.5))

    @Test fun termsFollowTheContentType() {
        assertEquals(SectionTerm.SEASON to EntryTerm.EPISODE, Terms.of(ContentType.VIDEO).let { it.section to it.entry })
        assertEquals(SectionTerm.PART to EntryTerm.TRACK, Terms.of(ContentType.MUSIC).let { it.section to it.entry })
    }
}
