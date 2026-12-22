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
    }

    @Test fun aBlankTextFindsEverything() {
        assertTrue(TextSearch("").isBlank)
        assertTrue(TextSearch(" \t ").isBlank)
        assertTrue(TextSearch(" ").matches(null))
        assertEquals("[]", TextSearch(" ").globs())
    }
}
