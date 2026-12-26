package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.decomposeNfd
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TextSearchTest {
    @Test fun everyWordIsFoundInAnyOfTheTexts() {
        val search = TextSearch("  moon   daily ")
        assertTrue(search.matches("The Moon", "Daily Channel"))
        assertTrue(search.matches("daily moon", null))
        assertFalse(search.matches("The Moon", "Weekly"))
        assertFalse(search.matches(null))
    }

    @Test fun caseAndDiacriticsAreIgnoredOnBothSides() {
        assertTrue(TextSearch("acao").matches("Ação e Reação"))
        assertTrue(TextSearch("AÇÃO").matches("acao"))
        assertTrue(TextSearch("žižek").matches("Zizek"))
        assertTrue(TextSearch("nguoi viet").matches("Người Việt"))
    }

    @Test fun everyAccentedLatinLetterFoldsToItsBaseLetter() {
        // why: Latin-1 and Extended-A, the accented letters of Extended-B, and Latin Extended Additional
        for (c in ('\u00C0'..'\u017E') + ('\u01CD'..'\u0233') + ('\u1E00'..'\u1EF9')) {
            val base = decomposeNfd(c.toString()).first().lowercaseChar()
            if (base in 'a'..'z') assertEquals(base.toString(), foldText(c.toString()), "$c")
        }
        assertEquals("smorgas rozprava tyr", foldText("Smörgås Rozpráva Týr"))
        assertEquals("stiinta nihao ahimsa", foldText("Știință nǐhǎo ahiṃsā"))
    }

    // why: SQLite refuses a GLOB pattern of more than 50,000 bytes
    @Test fun aLongPastedWordIsFoundByItsStartWithAPatternSqliteTakes() {
        val search = TextSearch("a".repeat(5_000))
        assertTrue(search.matches("a".repeat(500)))
        assertFalse(search.matches("a".repeat(20)))
        for (letter in 'a'..'z') assertTrue(TextSearch(letter.toString().repeat(5_000)).globs().encodeToByteArray().size < 50_000, "$letter")
    }

    @Test fun aBlankTextFindsEverything() {
        assertTrue(TextSearch("").isBlank)
        assertTrue(TextSearch(" \t ").isBlank)
        assertTrue(TextSearch(" ").matches(null))
        assertEquals("[]", TextSearch(" ").globs())
    }
}
