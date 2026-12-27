package io.gitlab.marcosfariasdev.tyba.sharedlogic.translation

import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TranslationUsageTest {
    @Test fun concurrentRequestsRespectDeviceLimitAndResetTheNextDay() = runTest {
        val graph = testGraph()
        val prefs = graph.prefs
        assertFalse(prefs.prefValue(AiEnabledPref))
        assertEquals("auto", prefs.prefValue(AiTitlesPref))
        assertEquals("manual", prefs.prefValue(AiDescriptionsPref))
        prefs.set(AiDailyLimitPref, "2")
        prefs.set(AiLengthPref, "5")
        assertFalse(prefs.reserveTranslation(6, "2026-05-18"))
        val results = List(4) { async { prefs.reserveTranslation(5, "2026-05-18") } }.awaitAll()
        assertEquals(2, results.count { it })
        assertEquals(2, translationCount(prefs.prefValue(AiUsagePref), "2026-05-18"))
        assertTrue(prefs.reserveTranslation(1, "2026-05-19"))
        assertEquals(1, translationCount(prefs.prefValue(AiUsagePref), "2026-05-19"))
        graph.stop()
        graph.db.close()
    }
}
