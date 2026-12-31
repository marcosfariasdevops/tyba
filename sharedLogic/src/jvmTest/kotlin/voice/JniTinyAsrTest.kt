package io.gitlab.marcosfariasdev.tyba.sharedlogic.voice

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.writeText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val GROUP = "en-es-it-pt"
private const val PIECE = 800
private const val FULL_SCALE = 32_768f

/** The library itself, which the device-libraries workflow builds and names with -PspeechLibrary, and its models with -PspeechModels. */
class JniTinyAsrTest {
    private fun given(property: String): String {
        val path = System.getProperty(property)
        assumeTrue(path != null, "only with the library built (docs/speech-recognition.md)")
        return path
    }

    private fun library(): JniTinyAsr {
        val path = given("tyba.speech.library")
        return JniTinyAsr { System.load(path) }
    }

    @Test fun `a library that is not there is unavailable`() {
        assertFalse(JniTinyAsr { System.load("/nowhere/libtybaspeech.so") }.available)
    }

    @Test fun `files that hold no model say why`() = runBlocking<Unit> {
        val library = library()
        val directory = tempDirectory("no-models")
        listOf(speechModel(GROUP), ACTIVITY_MODEL).forEach { systemFileSystem().writeText(directory / it, "TZF7 and nothing of a model") }

        val e = assertFailsWith<SpeechException> { TinyAsrAdapter(library).load(directory, GROUP) }

        assertTrue(e.message!!.isNotBlank() && e.message != "The model did not load", e.message)
    }

    @Test fun `a model writes what it hears and has no language of another`() = runBlocking {
        val models = given("tyba.speech.models")
        val bytes = ByteBuffer.wrap(File(models, "english.pcm").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val samples = List(bytes.remaining()) { bytes[it] / FULL_SCALE }
        val model = TinyAsrAdapter(library()).load(models.toPath(), GROUP)
        try {
            assertEquals("the model does not have this language", assertFailsWith<SpeechException> { model.listen("ja") }.message)
            val session = model.listen("en-US")
            val heard = samples.chunked(PIECE).map { session.hear(it.toFloatArray()) }
            assertTrue(heard.any { it.partial.isNotEmpty() })
            val _ = heard.zipWithNext { before, after -> assertTrue(after.committed.startsWith(before.committed)) }
            val said = session.finish()
            assertTrue("what you can do for your country" in said.committed, said.committed)
            assertEquals("", said.partial)
        } finally {
            model.close()
        }
    }
}
