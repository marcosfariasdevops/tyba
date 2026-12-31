package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Setting
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// why: samplePref finds another value of an enum by reflection, which only the JVM has
class PrefRoundTripTest {
    /** [unset] reads as the default; [value] round-trips; the default deletes the key; [garbage] reads as the default. */
    private suspend fun <T> check(p: Pref<T>, value: T, garbage: String? = "bogus") {
        val lib = testGraph()
        assertEquals(p.default, lib.prefs.pref(p).first(), p.key)
        lib.prefs.set(p, value)
        assertEquals(value, lib.prefs.pref(p).first(), p.key)
        assertEquals(value, lib.prefs.prefValue(p), p.key)
        assertEquals(p.encode(value), lib.db.settings().get(p.key), p.key)
        lib.prefs.set(p, p.default)
        assertNull(lib.db.settings().get(p.key), p.key)
        if (garbage != null && p.decode(garbage) == null) {
            lib.db.settings().put(Setting(p.key, garbage))
            assertEquals(p.default, lib.prefs.pref(p).first(), p.key)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun Pref<*>.any(): Pref<Any?> = this as Pref<Any?>

    @Test fun everyPrefRoundTrips() = runTest {
        for (p in AllPrefs) check(p.any(), samplePref(p))
    }
}
