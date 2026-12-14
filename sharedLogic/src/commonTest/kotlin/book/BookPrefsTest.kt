package io.gitlab.marcosfariasdev.tyba.sharedlogic.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.resetWorkReader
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
        assertEquals(PagesPerScreen.AUTO, BookPagesPerScreenPref.default)
        assertEquals(BookFont.SERIF, BookFontPref.default)
        assertEquals(18, BookTextSizePref.default)
        assertEquals(BookAlignment.LEFT, BookAlignmentPref.default)
        assertEquals(BookLineSpacing.NORMAL, BookLineSpacingPref.default)
        assertEquals(BookParagraphSpacing.NORMAL, BookParagraphSpacingPref.default)
        assertEquals(BookMargins.NORMAL, BookMarginsPref.default)
        assertEquals(BookColumnWidth.NORMAL, BookColumnWidthPref.default)
        assertEquals(BookTheme.APP, BookThemePref.default)
        assertTrue(BookStatusBarPref.default)
    }

    @Test fun textSizeDecodesBothIntegersAndLegacyEnumNames() {
        assertEquals(12, decodeBookTextSize("12"))
        assertEquals(24, decodeBookTextSize("24"))
        assertEquals(36, decodeBookTextSize("36"))
        assertNull(decodeBookTextSize("11"))
        assertNull(decodeBookTextSize("37"))
        assertNull(decodeBookTextSize("bogus"))
        assertEquals(14, decodeBookTextSize("XS"))
        assertEquals(16, decodeBookTextSize("S"))
        assertEquals(18, decodeBookTextSize("M"))
        assertEquals(20, decodeBookTextSize("L"))
        assertEquals(24, decodeBookTextSize("XL"))
        assertEquals(28, decodeBookTextSize("XXL"))
    }

    @Test fun aWorkOverridesOnlyItself() = runBlocking {
        val l = testLibrary()
        l.prefs.set(workReaderPref(BookTextSizePref, "s", "w"), 24)
        l.prefs.set(workReaderPref(BookFontPref, "s", "w"), BookFont.LITERATA)
        l.prefs.set(workReaderPref(BookPagesPerScreenPref, "s", "w"), PagesPerScreen.TWO)
        assertEquals(24, l.workReaderSetting(BookTextSizePref, "s", "w").first())
        assertEquals(18, l.workReaderSetting(BookTextSizePref, "s", "other").first())
        assertEquals(18, l.prefs.pref(BookTextSizePref).first())
        assertEquals(BookFont.LITERATA, l.workReaderSetting(BookFontPref, "s", "w").first())
        assertEquals(PagesPerScreen.TWO, l.workReaderSetting(BookPagesPerScreenPref, "s", "w").first())
        assertNull(l.prefs.pref(workReaderPref(BookThemePref, "s", "w")).first())
    }

    @Test fun overriddenThenResetFollowsTheDefault() = runBlocking {
        val l = testLibrary()
        assertFalse(l.workReaderOverridden("s", "w").first())
        l.prefs.set(workReaderPref(BookTextSizePref, "s", "w"), 24)
        assertTrue(l.workReaderOverridden("s", "w").first())
        l.resetWorkReader("s", "w")
        assertFalse(l.workReaderOverridden("s", "w").first())
        assertEquals(18, l.workReaderSetting(BookTextSizePref, "s", "w").first())
    }

    @Test fun aWorkCanDisableTheDefaultCustomFontAndResetToIt() = runBlocking {
        val library = testLibrary()
        val defaultFont = customFontRef("a".repeat(64))
        val otherFont = customFontRef("b".repeat(64))
        val workFont = workReaderPref(BookCustomFontPref, "s", "w")
        library.prefs.set(BookCustomFontPref, defaultFont)
        library.prefs.set(workReaderPref(BookCustomFontPref, "s", "other"), otherFont)

        library.prefs.set(workFont, "")
        assertTrue(library.workReaderOverridden("s", "w").first())
        assertEquals("", library.workReaderSetting(BookCustomFontPref, "s", "w").first())
        assertEquals(defaultFont, library.prefs.pref(BookCustomFontPref).first())

        library.resetWorkReader("s", "w")
        assertNull(library.prefs.pref(workFont).first())
        assertFalse(library.workReaderOverridden("s", "w").first())
        assertEquals(defaultFont, library.workReaderSetting(BookCustomFontPref, "s", "w").first())
        assertEquals(otherFont, library.workReaderSetting(BookCustomFontPref, "s", "other").first())
    }

    @Test fun aWorkCanDisableHyphenationAndResetToTheDefault() = runBlocking {
        val library = testLibrary()
        val workHyphenation = workReaderPref(BookHyphenationPref, "s", "w")

        library.prefs.set(workHyphenation, false)
        assertTrue(library.workReaderOverridden("s", "w").first())
        assertFalse(library.workReaderSetting(BookHyphenationPref, "s", "w").first())
        assertTrue(library.workReaderSetting(BookHyphenationPref, "s", "other").first())
        assertTrue(library.prefs.pref(BookHyphenationPref).first())

        library.resetWorkReader("s", "w")
        assertNull(library.prefs.pref(workHyphenation).first())
        assertFalse(library.workReaderOverridden("s", "w").first())
        assertTrue(library.workReaderSetting(BookHyphenationPref, "s", "w").first())
    }

    @Test fun everyBookPrefIsSynced() {
        assertTrue(BookReaderPrefs.all { it.scope == PrefScope.SYNCED })
    }
}
