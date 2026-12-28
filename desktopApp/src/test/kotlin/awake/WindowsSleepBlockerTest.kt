package io.gitlab.marcosfariasdev.tyba.desktop.awake

import com.sun.jna.Pointer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Awake
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowsSleepBlockerTest {
    @Test
    fun oneRequestObjectServesTheWholeRun() {
        val windows = RecordedWindows()
        listOf(Awake.SCREEN, Awake.NONE, Awake.SYSTEM).forEach(windows.blocker::hold)
        assertEquals(1, windows.created)
    }

    @Test
    fun anInvalidHandleHoldsNothing() {
        var set = 0
        val blocker = windowsSleepBlocker(
            {
                object : PowerRequests {
                    override fun PowerCreateRequest(context: ReasonContext): Pointer = Pointer.createConstant(-1L)

                    override fun PowerSetRequest(request: Pointer, type: Int): Boolean = true.also { set++ }

                    override fun PowerClearRequest(request: Pointer, type: Int): Boolean = true
                }
            },
        )
        blocker.hold(Awake.SCREEN)
        assertEquals(0, set)
    }

    @Test
    fun theReasonHasTheSizeOfTheWindowsStructure() {
        // why: REASON_CONTEXT is two 32-bit fields and a union whose larger member is a pointer, two 32-bit fields and a pointer
        assertEquals(8 + 2 * com.sun.jna.Native.POINTER_SIZE + 8, ReasonContext("x").size())
    }
}
