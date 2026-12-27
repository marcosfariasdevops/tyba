package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.sharedui.reader.PageAction
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.available
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.pageAtFraction
import kotlin.test.Test
import kotlin.test.assertEquals

class PageActionsTest {
    private class Save : PageActions {
        override val canSave = true
        override val canCopy = true
    }

    @Test fun aPlatformWithNothingOffersNoMenu() {
        assertEquals(emptyList(), PageActions.None.available())
    }

    @Test fun theMenuListsOnlyWhatThePlatformCanDo() {
        assertEquals(listOf(PageAction.SAVE, PageAction.COPY), Save().available())
    }

    @Test fun theFileNameHoldsWorkChapterAndPage() {
        assertEquals("Berserk - Ch. 12 - p. 7.png", pageFileName("Berserk", "Ch. 12", 7))
    }

    @Test fun charactersAFileSystemRefusesBecomeUnderscores() {
        assertEquals("Re_Zero_ - Vol. 1_2 - p. 1.png", pageFileName("Re:Zero?", "Vol. 1/2", 1))
    }

    @Test fun aBlankTitleStillGivesAName() {
        assertEquals("page - p. 3.png", pageFileName("", " ", 3))
    }

    @Test fun aLongTitleIsCut() {
        assertEquals(120 + " - p. 1.png".length, pageFileName("x".repeat(300), "", 1).length)
    }

    @Test fun aSpreadPageIsPickedByWhereThePointerIs() {
        assertEquals(4, pageAtFraction(listOf(4, 5), 0.2f))
        assertEquals(5, pageAtFraction(listOf(4, 5), 0.8f))
        assertEquals(5, pageAtFraction(listOf(4, 5), 1.5f))
        assertEquals(7, pageAtFraction(listOf(7), 0.9f))
    }
}
