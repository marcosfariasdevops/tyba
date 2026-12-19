package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import okio.Path.Companion.toPath
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals

class DiagnosticsEnvironmentTest {
    private val dir = createTempDirectory("diagnostics-env").toString()

    @Test fun setupOrderIsKeptAndFactsAreSortedAfterIt() {
        Diagnostics.open(dir.toPath()) { linkedMapOf("z" to "setup-z", "a" to "setup-a", "shared" to "setup") }
        Diagnostics.fact("y", "fact-y")
        Diagnostics.fact("x", "fact-x")
        Diagnostics.fact("shared", "fact-shared")
        Diagnostics.fact("shared", "fact-shared-again")

        assertEquals(
            listOf("z" to "setup-z", "a" to "setup-a", "shared" to "fact-shared-again", "x" to "fact-x", "y" to "fact-y"),
            Diagnostics.environment().entries.map { it.key to it.value },
        )
    }
}
