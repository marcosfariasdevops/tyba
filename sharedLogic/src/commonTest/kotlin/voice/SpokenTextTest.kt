package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SpokenTextTest {
    private fun said(text: String, cursor: Int, vararg words: String): SpokenText = SpokenText(text, cursor).apply { words.forEach(::say) }

    @Test fun whatIsSaidIsReplacedNotRepeated() {
        val text = said("", 0, " frieren", "Frieren além", "Frieren além da jornada.")
        assertEquals("Frieren além da jornada.", text.text)
        assertEquals(text.text.length, text.cursor)
    }

    @Test fun itGoesAtTheCursorWithTheSpacesItNeeds() {
        val text = said("Read  today", 5, "two chapters")
        assertEquals("Read two chapters today", text.text)
        assertEquals("Read two chapters".length, text.cursor)
        assertEquals("one two three", said("one three", 3, "two").text)
        assertEquals("(two", said("(", 1, "two").text)
        assertEquals("one two.", said("one.", 3, "two").text)
        assertEquals("one, two", said("one", 3, ", two").text)
        assertEquals("one two", said("one", 3, "two\n").text)
    }

    @Test fun aScriptWithoutSpacesGetsNone() {
        assertEquals("葬送のフリーレン", said("葬送の", 3, "フリーレン").text)
    }

    @Test fun silenceLeavesTheTextAsItWas() {
        assertEquals("one two", said("one two", 3, " ").text)
    }

    @Test fun typingAroundWhatWasSaidIsKept() {
        val text = said("one", 3, "two")
        assertTrue(text.follow("Well, one two"))
        text.say("two three")
        assertEquals("Well, one two three", text.text)
        assertTrue(text.follow("Well, one two three!"))
        text.say("two three four")
        assertEquals("Well, one two three four!", text.text)
    }

    @Test fun aPlaceInTheTextKeepsItsNeighbours() {
        val text = said("one ! two", 4, "a")
        text.say("a word")
        assertEquals("one a word! two", text.text)
        assertEquals(2, text.moved(2))
        assertEquals("one a word".length, text.moved("one a".length))
        assertEquals("one a word!".length, text.moved("one a!".length))
        text.say("a")
        assertEquals("one a".length, text.moved("one a wo".length))
    }

    @Test fun theSameWordsAgainChangeNothing() {
        val text = said("", 0, "hello")
        assertTrue(text.follow("helloc"))
        text.say("hello")
        assertEquals("helloc", text.text)
        assertEquals("helloc".length, text.moved("helloc".length))
    }

    @Test fun changingWhatWasSaidIsNotFollowed() {
        assertFalse(said("one", 3, "two").follow("one tw"))
        assertFalse(said("one", 3, "two").follow(""))
        assertFalse(said("one", 3, "two words").follow("one too words"))
    }
}
