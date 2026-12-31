package io.gitlab.marcosfariasdev.tyba.desktop.awake

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DesktopOs
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Awake
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** A system that records what is held off: [held] answers whether the computer and the screen are kept awake now. */
internal interface RecordedSystem {
    val blocker: SleepBlocker
    var refuses: Boolean
    fun held(): Pair<Boolean, Boolean>
}

private val NOTHING = false to false
private val COMPUTER = true to false
private val BOTH = true to true

class SleepBlockerContractTest {
    private fun systems(): List<RecordedSystem> = listOf(RecordedPortal(), RecordedMac(), RecordedWindows())

    private fun RecordedSystem.after(awake: Awake): Pair<Boolean, Boolean> {
        blocker.hold(awake)
        return held()
    }

    @Test
    fun whatIsHeldFollowsWhatPlaybackNeeds() = systems().forEach { system ->
        val steps = listOf(Awake.NONE, Awake.SYSTEM, Awake.SCREEN, Awake.SYSTEM, Awake.NONE, Awake.SCREEN, Awake.NONE)
        val name = system::class.simpleName
        assertEquals(listOf(NOTHING, COMPUTER, BOTH, COMPUTER, NOTHING, BOTH, NOTHING), steps.map { system.after(it) }, name)
    }

    @Test
    fun aRefusedRequestIsAskedAgainAtTheNextChange() = systems().forEach { system ->
        system.refuses = true
        assertEquals(NOTHING, system.after(Awake.SCREEN), system::class.simpleName)
        system.refuses = false
        assertEquals(NOTHING, system.after(Awake.NONE), system::class.simpleName)
        assertEquals(BOTH, system.after(Awake.SCREEN), system::class.simpleName)
    }

    @Test
    fun macosAndWindowsHaveABlockerAndAnUnknownSystemNone() {
        // why: the frameworks load on first use, so building one works on any system
        assertNotNull(sleepBlocker(DesktopOs.MACOS))
        assertNotNull(sleepBlocker(DesktopOs.WINDOWS))
        assertNull(sleepBlocker(DesktopOs.OTHER))
    }
}
