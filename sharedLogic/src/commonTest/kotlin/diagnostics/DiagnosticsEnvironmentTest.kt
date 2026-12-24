package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DiagnosticsEnvironmentTest {
    private val dir = tempDirectory("diagnostics-env")

    // why: a test class that ran before this one may have left a fact, as the mpv engine's does
    @BeforeTest fun startEmpty() = Diagnostics.resetForTest()

    @AfterTest fun resetSingleton() = Diagnostics.resetForTest()

    @Test fun setupOrderIsKeptAndFactsAreSortedAfterIt() {
        Diagnostics.open(dir) { linkedMapOf("z" to "setup-z", "a" to "setup-a", "shared" to "setup") }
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
