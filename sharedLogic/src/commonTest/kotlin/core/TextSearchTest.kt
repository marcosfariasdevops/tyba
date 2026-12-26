package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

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

    // why: SQLite refuses a GLOB pattern of more than 50,000 bytes
    @Test fun aLongPastedWordIsFoundByItsStartWithAPatternSqliteTakes() {
        val search = TextSearch("a".repeat(5_000))
        assertTrue(search.matches("a".repeat(500)))
        assertFalse(search.matches("a".repeat(20)))
        assertTrue(search.globs().encodeToByteArray().size < 50_000)
    }

    @Test fun aBlankTextFindsEverything() {
        assertTrue(TextSearch("").isBlank)
        assertTrue(TextSearch(" \t ").isBlank)
        assertTrue(TextSearch(" ").matches(null))
        assertEquals("[]", TextSearch(" ").globs())
    }
}
