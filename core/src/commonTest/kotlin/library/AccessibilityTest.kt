package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AccessibilityTest {
    @Test fun defaults() = runTest {
        val lib = testLibrary()
        assertFalse(lib.highContrast().first())
        assertEquals(Animations.SYSTEM, lib.animations().first())
    }

    @Test fun roundTrip() = runTest {
        val lib = testLibrary()
        lib.setHighContrast(true)
        lib.setAnimations(Animations.OFF)
        assertTrue(lib.highContrast().first())
        assertEquals(Animations.OFF, lib.animations().first())
        lib.setAnimations(Animations.ON)
        assertEquals(Animations.ON, lib.animations().first())
    }

    @Test fun systemRemovesTheKey() = runTest {
        val lib = testLibrary()
        lib.setAnimations(Animations.ON)
        lib.setAnimations(Animations.SYSTEM)
        assertNull(lib.db.settings().get(ANIMATIONS_SETTING))
    }

    @Test fun garbageReadsAsSystem() = runTest {
        val lib = testLibrary()
        lib.db.settings().put(Setting(ANIMATIONS_SETTING, "bogus"))
        assertEquals(Animations.SYSTEM, lib.animations().first())
    }

    @Test fun reducedTruthTable() {
        assertTrue(Animations.SYSTEM.reduced(true))
        assertFalse(Animations.SYSTEM.reduced(false))
        assertFalse(Animations.ON.reduced(true))
        assertTrue(Animations.OFF.reduced(false))
    }

    @Test fun backupKeepsBoth() = runTest {
        val a = testLibrary()
        a.setHighContrast(true)
        a.setAnimations(Animations.OFF)
        val b = testLibrary()
        b.restoreBackup(a.exportBackup())
        assertTrue(b.highContrast().first())
        assertEquals(Animations.OFF, b.animations().first())
    }
}
