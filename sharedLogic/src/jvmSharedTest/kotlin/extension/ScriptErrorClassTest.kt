package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import com.dokar.quickjs.QuickJsException
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** docs/extensions.md, "Sandbox": an error a bundle names `java.io.PrintWriter` does not make the engine create one, which would empty a file, and one it names after an `Error` or a cancellation is still that call's failure. */
class ScriptErrorClassTest {
    private val file = Files.createTempFile("tyba-script-error", ".txt").apply { writeText("kept") }

    @AfterTest
    fun deleteFile() {
        file.deleteIfExists()
    }

    @Test fun anErrorNamedAfterAClassThatOpensAFileLeavesTheFileAlone() = runTest {
        val bundle = """
            globalThis.extension = {
              async search() { throw Object.assign(new Error(${lenientJson.encodeToString(file.toString())}), { name: "java.io.PrintWriter" }); },
            };
        """
        ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), { error("no request") }, MemoryStore()).use { rt ->
            assertFailsWith<QuickJsException> { rt.search("q") }
        }
        assertEquals("kept", file.readText())
    }

    private suspend fun load(bundle: String) = ExtensionRuntime.load(VerifiedExtension(manifest(), bundle), { error("no request") }, MemoryStore())

    @Test fun anErrorNamedAfterAFatalErrorOrACancellationFailsOnlyItsCall() = runTest {
        for (name in listOf("java.lang.OutOfMemoryError", "java.lang.StackOverflowError", "java.util.concurrent.CancellationException")) {
            val bundle = """
                const named = () => Object.assign(new Error("made up"), { name: "$name" });
                globalThis.extension = {
                  async search() { throw named(); },
                  async feed() { Promise.reject(named()); await null; throw named(); },
                  async uploads() { return { items: [], nextCursor: null }; },
                };
            """
            load(bundle).use { rt ->
                assertContains(assertFailsWith<ExtensionRejected>(name) { rt.search("q") }.message.orEmpty(), "made up")
                assertFailsWith<ExtensionRejected>(name) { rt.feed(null, null) }
                assertEquals(emptyList(), rt.uploads("c").items)
            }
        }
    }

    @Test fun aBundleThatThrowsAFatalErrorAsItLoadsIsRejected() = runTest {
        assertFailsWith<ExtensionRejected> { load("""throw Object.assign(new Error("made up"), { name: "java.lang.OutOfMemoryError" });""") }
    }

    @Test fun aGetterThatThrowsAFatalErrorFailsOnlyItsCall() = runTest {
        // why: the script's own value is the 0, so the engine does not read the getter as the bundle loads
        val bundle = """globalThis.extension = { get feeds() { throw Object.assign(new Error("made up"), { name: "java.lang.OutOfMemoryError" }); } }; 0;"""
        load(bundle).use { rt -> assertFailsWith<ExtensionRejected> { rt.feeds() } }
    }
}
