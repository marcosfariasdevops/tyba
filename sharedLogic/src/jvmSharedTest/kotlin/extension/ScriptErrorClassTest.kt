package io.gitlab.marcosfariasdev.tyba.sharedlogic.extension

import com.dokar.quickjs.QuickJsException
import kotlinx.coroutines.test.runTest
import java.nio.file.Files
import kotlin.io.path.deleteIfExists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** docs/extensions.md, "Sandbox": what a bundle throws never names a class of the app for the engine to create. */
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
}
