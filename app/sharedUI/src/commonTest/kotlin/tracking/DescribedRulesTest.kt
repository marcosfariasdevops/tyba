package io.gitlab.marcosfariasdev.tyba.sharedui.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.withTags
import io.gitlab.marcosfariasdev.tyba.sharedui.filter.FacetKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** docs/library.md: what a model's answer to a described list becomes, which is only ever rules the dialog offers. */
class DescribedRulesTest {
    private val works = listOf(
        TrackedWork("x", "a", ContentType.VIDEO, "Paper Moon Station", addedAtMillis = 1, updatedAtMillis = 1).withTags(listOf("With Ana")),
        TrackedWork("x", "b", ContentType.COMIC, "Harbor Lights", addedAtMillis = 1, updatedAtMillis = 1),
    )
    private val facts = CollectionFacts(mapOf(SubKey("x", "a") to listOf("Romance", "Comédia"), SubKey("x", "b") to listOf("Horror")), today = LocalDate(2026, 12, 28))

    private fun read(reply: String) = describedRules(reply, works, facts)

    private fun DescribedRules?.ids(): Map<FacetKind, List<String>>? = this?.picks?.included?.mapValues { (_, values) -> values.map { it.id } }

    @Test fun eachKeyFillsItsRule() {
        val read = read("""{"media":["films","VIDEOS","series"],"status":["COMPLETED"],"genres":["romance"],"score":8,"finished":[2026],"tags":["with ana"]}""")
        val expected = mapOf(
            FacetKind.MEDIA to listOf("FILMS", "VIDEOS", "SERIES"),
            FacetKind.STATUS to listOf("COMPLETED"),
            FacetKind.GENRE to listOf("romance"),
            FacetKind.SCORE to listOf("80"),
            FacetKind.FINISHED_YEAR to listOf("2026"),
            FacetKind.WORK_TAG to listOf("With Ana"),
        )
        assertEquals(expected, read.ids())
        assertEquals(emptyList(), read?.left)
        assertEquals(emptyMap(), read?.picks?.excluded)
    }

    @Test fun aGenreIsFoundByAnyOfItsNames() {
        val read = read("""{"genres":[["comedy","comédia"],["mystery","mistério"]]}""")
        assertEquals(mapOf(FacetKind.GENRE to listOf("comédia")), read.ids())
        assertEquals(listOf("mystery"), read?.left)
    }

    @Test fun whatNoRuleHoldsIsLeftOutAndNamed() {
        val read = read("""{"media":["AUTOMATIC","MOVIES","COMICS"],"status":"LOVED","score":80,"finished":["soon",12],"tags":["cozy"],"other":["by a director"],"sort":{"by":"name"},"genres":null}""")
        assertEquals(mapOf(FacetKind.MEDIA to listOf("COMICS")), read.ids())
        assertEquals(listOf("AUTOMATIC", "MOVIES", "LOVED", "80", "soon", "12", "cozy", "by a director", """{"by":"name"}"""), read?.left)
    }

    @Test fun ofSeveralScoresTheLowestHolds() = assertEquals(mapOf(FacetKind.SCORE to listOf("70")), read("""{"score":[9,7,8]}""").ids())

    @Test fun anAnswerThatIsNoObjectIsNoRules() {
        for (reply in listOf("", "I can't do that", "[]", "\"x\"", """{"media":[""", "} {")) assertNull(read(reply), reply)
        // a model often puts its answer in a block of code
        assertEquals(mapOf(FacetKind.MEDIA to listOf("SERIES")), read("Here:\n```json\n{\"media\":[\"SERIES\"]}\n```").ids())
        assertEquals(emptyMap(), read("{}").ids())
    }

    @Test fun whatIsLeftOutIsShortWhateverTheAnswerHolds() {
        val long = "x".repeat(900)
        val left = read("""{"other":[${List(500) { "\"$it\\n$long\"" }.joinToString()}]}""")?.left.orEmpty()
        assertTrue(left.size in 1..10)
        assertTrue(left.all { it.length <= 40 && '\n' !in it })
    }

    @Test fun theRequestHoldsTheRulesAndNothingOfTheLibrary() {
        val prompt = rulesPrompt(facts)
        for (id in listOf("AUDIOBOOKS", "REPEATING", "2026")) assertTrue(id in prompt, id)
        assertTrue("A film is FILMS" in prompt)
        for (own in listOf("AUTOMATIC", "Paper Moon", "Harbor", "With Ana", "Comédia", "Horror")) assertFalse(own in prompt, own)
    }
}
