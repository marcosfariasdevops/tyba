package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Measure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.OpensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.archivable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.downloadable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.hasDuration
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.measure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.opensIn
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.paged
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.portraitArt
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.readable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resumes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.seeksByTime
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.squareArt
import kotlin.test.Test
import kotlin.test.assertEquals

class ItemTraitsTest {
    private data class Row(
        val resumes: Boolean,
        val paged: Boolean,
        val hasDuration: Boolean,
        val seeksByTime: Boolean,
        val downloadable: Boolean,
        val archivable: Boolean,
        val squareArt: Boolean,
        val opensIn: OpensIn,
        val measure: Measure,
        val readable: Boolean,
        val portraitArt: Boolean,
    )

    // why: one row per type, so a new ContentType fails the test until its capabilities are decided here
    private val table = mapOf(
        ContentType.VIDEO to Row(true, false, true, true, true, true, false, OpensIn.PLAYER, Measure.TIME, false, false),
        ContentType.LIVE to Row(false, false, true, false, false, false, false, OpensIn.PLAYER, Measure.TIME, false, false),
        ContentType.PODCAST to Row(true, false, true, true, true, true, true, OpensIn.PLAYER, Measure.TIME, false, false),
        ContentType.MUSIC to Row(true, false, true, true, true, true, true, OpensIn.PLAYER, Measure.TIME, false, false),
        ContentType.COMIC to Row(true, true, false, false, true, false, false, OpensIn.READER, Measure.PAGES, true, true),
        ContentType.BOOK to Row(true, false, false, false, true, false, false, OpensIn.BOOK, Measure.TEXT, true, true),
        ContentType.AUDIOBOOK to Row(true, false, true, true, true, false, true, OpensIn.PLAYER, Measure.TIME, false, false),
    )

    @Test
    fun everyTypeHasARow() {
        assertEquals(ContentType.entries.toSet(), table.keys)
    }

    @Test
    fun everyCapabilityMatchesItsRow() {
        for (t in ContentType.entries) {
            val actual = Row(t.resumes, t.paged, t.hasDuration, t.seeksByTime, t.downloadable, t.archivable, t.squareArt, t.opensIn, t.measure, t.readable, t.portraitArt)
            assertEquals(table.getValue(t), actual, "$t")
        }
    }
}
