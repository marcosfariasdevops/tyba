import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GenerateTrackerClientIdsTest {
    @TempDir
    lateinit var dir: Path

    private val allIds = mapOf(
        "anilist.clientId.desktop" to "al-desktop",
        "anilist.clientId.android" to "al-android",
        "mal.clientId.desktop" to "mal-desktop",
        "mal.clientId.android" to "mal-android",
    )

    private fun generate(ids: Map<String, String>): String {
        val task = project(dir).tasks.register("generate", GenerateTrackerClientIds::class.java).get()
        task.ids.set(ids)
        task.outputDir.set(dir.resolve("out").toFile())
        task.generate()
        return dir.resolve("out/trackers/TrackerClientIds.kt").readText()
    }

    @Test
    fun writesOneConstantPerClientId() {
        val source = generate(allIds)
        assertTrue(source.startsWith("package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers\n"))
        assertTrue("public const val ANILIST_DESKTOP: String = \"al-desktop\"" in source)
        assertTrue("public const val ANILIST_ANDROID: String = \"al-android\"" in source)
        assertTrue("public const val MAL_DESKTOP: String = \"mal-desktop\"" in source)
        assertTrue("public const val MAL_ANDROID: String = \"mal-android\"" in source)
    }

    @Test
    fun aBlankIdStaysAnEmptyLiteral() {
        val source = generate(allIds + ("mal.clientId.android" to ""))
        assertTrue("public const val MAL_ANDROID: String = \"\"\n" in source)
    }

    @Test
    fun escapesWhatWouldEndOrInterpolateTheLiteral() {
        val source = generate(allIds + ("anilist.clientId.desktop" to "a\"b\\c\$d"))
        assertTrue("ANILIST_DESKTOP: String = \"a\\\"b\\\\c\\\$d\"\n" in source, source)
    }

    @Test
    fun theFileEndsWithOneNewline() {
        val source = generate(allIds)
        assertTrue(source.endsWith("}\n"))
        assertEquals(source.trimEnd() + "\n", source)
    }

    @Test
    fun aMissingIdFailsInsteadOfWritingAnEmptyOne() {
        assertFailsWith<NoSuchElementException> { generate(allIds - "mal.clientId.desktop") }
    }
}
