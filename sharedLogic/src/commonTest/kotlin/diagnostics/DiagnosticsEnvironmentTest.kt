package io.gitlab.marcosfariasdev.tyba.sharedlogic.diagnostics

import io.gitlab.marcosfariasdev.tyba.sharedlogic.tempDirectory
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DiagnosticsEnvironmentTest {
    private val dir = tempDirectory("diagnostics-env")

    // why: a player test that ran before this one leaves its facts in the singleton
    @BeforeTest
    @AfterTest
    fun resetSingleton() = Diagnostics.resetForTest()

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
