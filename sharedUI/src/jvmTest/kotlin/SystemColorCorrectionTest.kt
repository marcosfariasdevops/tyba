package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.core.OsCorrection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OsCorrectionType
import io.gitlab.marcosfariasdev.tyba.sharedui.core.parseKwinrc
import io.gitlab.marcosfariasdev.tyba.sharedui.core.parseRegQuery
import io.gitlab.marcosfariasdev.tyba.sharedui.core.wholeAppOffered
import kotlin.test.Test
import kotlin.test.assertEquals

class SystemColorCorrectionTest {
    private fun kwin(enabled: String?, mode: String?): String = buildString {
        if (enabled != null) append("[Plugins]\ncolorblindnesscorrectionEnabled=$enabled\n")
        if (mode != null) append("[ColorBlindnessCorrection]\nMode=$mode\n")
    }

    private fun reg(vararg values: Pair<String, String>): String = "\r\nHKEY_CURRENT_USER\\Software\\Microsoft\\ColorFiltering\r\n" + values.joinToString("") { "    ${it.first}    REG_DWORD    ${it.second}\r\n" }

    @Test fun kwinrcOnWithEachMode() {
        assertEquals(OsCorrection.Known(true, OsCorrectionType.PROTANOPIA, true), parseKwinrc(kwin("true", "0")))
        assertEquals(OsCorrection.Known(true, OsCorrectionType.DEUTERANOPIA, true), parseKwinrc(kwin("true", "1")))
        assertEquals(OsCorrection.Known(true, OsCorrectionType.TRITANOPIA, true), parseKwinrc(kwin("true", "2")))
    }

    @Test fun kwinrcOffAndAbsent() {
        assertEquals(OsCorrection.Known(false, OsCorrectionType.PROTANOPIA, true), parseKwinrc(kwin("false", null)))
        assertEquals(OsCorrection.Known(false, OsCorrectionType.PROTANOPIA, true), parseKwinrc(kwin(null, null)))
        assertEquals(OsCorrection.Known(false, OsCorrectionType.PROTANOPIA, true), parseKwinrc(""))
        assertEquals(OsCorrection.Known(false, OsCorrectionType.DEUTERANOPIA, true), parseKwinrc(kwin(null, "1")))
    }

    @Test fun kwinrcIgnoresOtherSections() {
        val text = "[Compositing]\ncolorblindnesscorrectionEnabled=true\nMode=2\n" + kwin("false", "1")
        assertEquals(OsCorrection.Known(false, OsCorrectionType.DEUTERANOPIA, true), parseKwinrc(text))
    }

    @Test fun kwinrcUnknownModeHasNoType() {
        assertEquals(OsCorrection.Known(true, null, true), parseKwinrc(kwin("true", "7")))
        assertEquals(OsCorrection.Known(true, null, true), parseKwinrc(kwin("true", "x")))
    }

    @Test fun kwinrcGarbageIsUnknown() {
        assertEquals(OsCorrection.Unknown, parseKwinrc("\u0000\u0001 not an ini"))
    }

    @Test fun regActiveWithEachFilterType() {
        assertEquals(OsCorrection.Known(true, OsCorrectionType.DEUTERANOPIA), parseRegQuery(reg("Active" to "0x1", "FilterType" to "0x4"), 0))
        assertEquals(OsCorrection.Known(true, OsCorrectionType.PROTANOPIA), parseRegQuery(reg("Active" to "0x1", "FilterType" to "0x5"), 0))
        assertEquals(OsCorrection.Known(true, OsCorrectionType.TRITANOPIA), parseRegQuery(reg("Active" to "0x1", "FilterType" to "0x6"), 0))
        assertEquals(OsCorrection.Known(true, null), parseRegQuery(reg("Active" to "0x1", "FilterType" to "0x1"), 0))
    }

    @Test fun regInactive() {
        assertEquals(OsCorrection.Known(false, OsCorrectionType.PROTANOPIA), parseRegQuery(reg("Active" to "0x0", "FilterType" to "0x5"), 0))
    }

    @Test fun regKeyMissingIsOff() {
        val out = "ERROR: The system was unable to find the specified registry key or value.\r\n"
        assertEquals(OsCorrection.Known(false, null), parseRegQuery(out, 1))
    }

    @Test fun regGarbageIsUnknown() {
        assertEquals(OsCorrection.Unknown, parseRegQuery("garbage", 0))
        assertEquals(OsCorrection.Unknown, parseRegQuery("ERROR: Access is denied.", 1))
    }

    @Test fun wholeAppOfferedTable() {
        val cases = listOf(
            OsCorrection.Loading to false,
            OsCorrection.None to true,
            OsCorrection.Unknown to true,
            OsCorrection.Known(false, null, kde = true) to true,
            OsCorrection.Known(true, OsCorrectionType.PROTANOPIA, kde = true) to false,
            OsCorrection.Known(false, null) to false,
            OsCorrection.Known(true, OsCorrectionType.TRITANOPIA) to false,
        )
        for ((state, offered) in cases) assertEquals(offered, state.wholeAppOffered(), "$state")
    }
}
