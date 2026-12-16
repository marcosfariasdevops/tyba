package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.Chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.player.withoutChapterLines
import kotlin.test.Test
import kotlin.test.assertEquals

class ChapterLinesTest {
    private val chapters = listOf(Chapter("Intro", 0.0), Chapter("Setup", 95.0), Chapter("Outro", 3725.0))

    @Test
    fun dropsTheChapterListAndKeepsTheRest() {
        val d = "A video about things.\n\nChapters:\n0:00 Intro\n1:35 - Setup\nOutro (1:02:05)\n\nSee 4:20 for the bloopers."
        assertEquals("A video about things.\n\nSee 4:20 for the bloopers.", withoutChapterLines(d, chapters))
    }

    @Test
    fun leavesTheDescriptionAloneWithoutChapters() {
        val d = "0:00 Intro\n1:35 Setup"
        assertEquals(d, withoutChapterLines(d, emptyList()))
    }
}
