package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.regexProblem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.userRegexOrNull
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.measureTime

class SafeRegexTest {
    @Test fun aCatastrophicPatternRunsOutOfTimeAndCountsAsNoMatch() {
        val r = userRegexOrNull("(a+)+$")!!
        val took = measureTime { assertFalse(r.foundIn("a".repeat(40) + "!")) }
        assertTrue(took.inWholeSeconds < 2)
    }

    @Test fun aNormalPatternStillMatches() {
        assertTrue(userRegexOrNull("ep\\.? ?\\d+$")!!.foundIn("Show EP 12"))
        assertNull(userRegexOrNull("("))
    }

    @Test fun nestedQuantifiersAreFlaggedAndPlainPatternsAreNot() {
        for (bad in listOf("(a+)+$", "(a*)*", "(\\w+\\s?)+", "(x{1,3})+")) assertNotNull(regexProblem(bad), bad)
        for (ok in listOf("ep\\.? ?\\d+$", "(ab)+")) assertNull(regexProblem(ok), ok)
        assertNotNull(regexProblem("("))
    }
}
