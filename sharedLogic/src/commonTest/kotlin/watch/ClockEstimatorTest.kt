package io.gitlab.marcosfariasdev.tyba.sharedlogic.watch

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClockEstimatorTest {
    @Test
    fun symmetricDelaysRecoverTheOffsetIncludingHostProcessingTime() {
        val estimator = ClockEstimator()
        assertNull(estimator.offsetMillis)
        estimator.add(t0 = 100, t1 = 640, t2 = 670, t3 = 210)
        assertTrue(abs(assertNotNull(estimator.offsetMillis) - 500) <= 1)
    }

    @Test
    fun asymmetricDelaysBoundTheErrorByHalfTheAsymmetry() {
        val estimator = ClockEstimator()
        estimator.add(t0 = 100, t1 = 660, t2 = 690, t3 = 210)
        assertTrue(abs(assertNotNull(estimator.offsetMillis) - 500) <= 20)
    }

    @Test
    fun rejectsRttOutsideTheBounds() {
        val estimator = ClockEstimator(maxRttMillis = 80)
        estimator.add(t0 = 0, t1 = 40, t2 = 40, t3 = 81)
        estimator.add(t0 = 0, t1 = 40, t2 = 141, t3 = 100)
        assertNull(estimator.offsetMillis)
        estimator.add(t0 = 0, t1 = 45, t2 = 45, t3 = 80)
        assertEquals(5L, estimator.offsetMillis)
    }

    @Test
    fun medianResistsOneOutlierAndEvictsOldSamples() {
        val estimator = ClockEstimator(window = 3)
        fun sample(offset: Long) = estimator.add(t0 = 0, t1 = 40 + offset, t2 = 40 + offset, t3 = 80)
        listOf(20L, 500L, 10L).forEach(::sample)
        assertEquals(20L, estimator.offsetMillis)
        sample(40)
        sample(50)
        assertEquals(40L, estimator.offsetMillis)
    }
}
