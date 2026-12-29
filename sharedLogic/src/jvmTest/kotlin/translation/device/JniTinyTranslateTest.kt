package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.jupiter.api.Assumptions.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val toPortuguese = LanguagePair("en", "pt-BR")

/** The library itself, which the translation-library workflow builds and names with -PtranslationLibrary, and its models with -PtranslationModels. */
class JniTinyTranslateTest {
    private fun given(property: String): String {
        val path = System.getProperty(property)
        assumeTrue(path != null, "only with the library built (docs/translation.md)")
        return path
    }

    private fun library(): JniTinyTranslate {
        val path = given("tyba.translation.library")
        return JniTinyTranslate { System.load(path) }
    }

    @Test fun `a library that is not there is unavailable`() {
        assertFalse(JniTinyTranslate { System.load("/nowhere/libtybatranslation.so") }.available)
    }

    @Test fun `files that hold no model say why`() = runBlocking<Unit> {
        val library = library()
        val directory = tempDirectory("no-models")
        modelFiles(toPortuguese).forEach { systemFileSystem().writeText(directory / it, "TTPACK03 and nothing of a model") }

        val e = assertFailsWith<DeviceTranslationException> { TinyTranslateAdapter(library).load(directory, toPortuguese) }

        assertTrue(e.message!!.isNotBlank() && e.message != "The model did not load", e.message)
    }

    @Test fun `a model translates`() = runBlocking {
        val model = TinyTranslateAdapter(library()).load(given("tyba.translation.models").toPath(), toPortuguese)
        try {
            assertEquals(listOf("Bom dia!", "Obrigado."), model.translate(listOf("Good morning!", "Thank you.")))
            // why: characters outside the first plane cross JNI as plain UTF-8
            assertTrue("🧝" in model.translate(listOf("The elven mage 🧝 sets out on a journey.")).single())
        } finally {
            model.close()
        }
    }
}
