package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class BookHyphenationTest {
    private fun style(align: TextAlign) = BookStyle(
        body = TextStyle(textAlign = align),
        headings = listOf(TextStyle(), TextStyle()),
        caption = TextStyle(),
        mono = TextStyle(),
        background = Color.White,
        content = Color.Black,
        link = Color.Blue,
        margin = 24.dp,
        paragraphGap = 8.dp,
    )

    @Test fun justifiedBodyHyphenatesInTheBooksLanguage() {
        val s = style(TextAlign.Justify).hyphenated("pt-BR", true)
        assertEquals(Hyphens.Auto, s.body.hyphens)
        assertEquals("pt", s.body.localeList!!.first().language)
    }

    @Test fun leftAlignedTextDoesNotHyphenate() {
        val s = style(TextAlign.Start)
        assertEquals(s, s.hyphenated("en", true))
    }

    @Test fun offLeavesTheStyleAlone() {
        val s = style(TextAlign.Justify)
        assertEquals(s, s.hyphenated("en", false))
        assertNotEquals(Hyphens.Auto, s.hyphenated("en", false).body.hyphens)
    }

    @Test fun anUnknownLanguageKeepsTheDefaultLocale() {
        val s = style(TextAlign.Justify).hyphenated(null, true)
        assertEquals(Hyphens.Auto, s.body.hyphens)
        assertEquals(null, s.body.localeList)
    }

    @Test fun headingsAndCaptionsAreNeverHyphenated() {
        val s = style(TextAlign.Justify).hyphenated("en", true)
        assertNotEquals(Hyphens.Auto, s.headings[0].hyphens)
        assertNotEquals(Hyphens.Auto, s.caption.hyphens)
    }
}
