package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resetWorkReader
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.set
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.testLibrary
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderOverridden
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.workReaderSetting
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookPrefsTest {
    @Test fun defaults() {
        assertEquals(BookFlow.PAGED, BookFlowPref.default)
        assertEquals(BookFont.SERIF, BookFontPref.default)
        assertEquals(BookTextSize.M, BookTextSizePref.default)
        assertEquals(BookLineSpacing.NORMAL, BookLineSpacingPref.default)
        assertEquals(BookMargins.NORMAL, BookMarginsPref.default)
        assertEquals(BookTheme.APP, BookThemePref.default)
    }

    @Test fun aWorkOverridesOnlyItself() = runBlocking {
        val l = testLibrary()
        l.set(workReaderPref(BookTextSizePref, "s", "w"), BookTextSize.XL)
        assertEquals(BookTextSize.XL, l.workReaderSetting(BookTextSizePref, "s", "w").first())
        assertEquals(BookTextSize.M, l.workReaderSetting(BookTextSizePref, "s", "other").first())
        assertEquals(BookTextSize.M, l.pref(BookTextSizePref).first())
        assertNull(l.pref(workReaderPref(BookFontPref, "s", "w")).first())
    }

    @Test fun overriddenThenResetFollowsTheDefault() = runBlocking {
        val l = testLibrary()
        assertFalse(l.workReaderOverridden("s", "w").first())
        l.set(workReaderPref(BookTextSizePref, "s", "w"), BookTextSize.XL)
        assertTrue(l.workReaderOverridden("s", "w").first())
        l.resetWorkReader("s", "w")
        assertFalse(l.workReaderOverridden("s", "w").first())
        assertEquals(BookTextSize.M, l.workReaderSetting(BookTextSizePref, "s", "w").first())
    }

    @Test fun everyBookPrefIsSynced() {
        assertTrue(BookReaderPrefs.all { it.scope == PrefScope.SYNCED })
    }
}
