package io.gitlab.marcosfariasdev.tyba.desktop.awake

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.WString
import com.sun.jna.win32.StdCallLibrary

/** Windows' `REASON_CONTEXT` with a plain reason; the three last fields only fill the union up to its full size. */
@Structure.FieldOrder("version", "flags", "reason", "reasonId", "stringCount", "strings")
internal class ReasonContext(text: String) : Structure() {
    @JvmField var version: Int = 0

    // why: POWER_REQUEST_CONTEXT_SIMPLE_STRING
    @JvmField var flags: Int = 1

    @JvmField var reason: WString = WString(text)

    @JvmField var reasonId: Int = 0

    @JvmField var stringCount: Int = 0

    @JvmField var strings: Pointer? = null
}

// why: JNA binds a method to the C function of the same name, so the names are the Windows API's, not camel case
@Suppress("FunctionName")
internal interface PowerRequests : StdCallLibrary {
    fun PowerCreateRequest(context: ReasonContext): Pointer?
    fun PowerSetRequest(request: Pointer, type: Int): Boolean
    fun PowerClearRequest(request: Pointer, type: Int): Boolean
}

// why: POWER_REQUEST_TYPE's PowerRequestDisplayRequired and PowerRequestSystemRequired
private const val DISPLAY_REQUIRED = 0
private const val SYSTEM_REQUIRED = 1
private const val INVALID_HANDLE = -1L

/**
 * A power request, closed by Windows when the process ends; `powercfg /requests` lists it. Unlike `SetThreadExecutionState` it belongs to no
 * thread, so a coroutine that resumes on another one still clears it.
 */
internal fun windowsSleepBlocker(load: () -> PowerRequests = { Native.load("Kernel32", PowerRequests::class.java) }): SleepBlocker {
    val kernel32 by lazy(load)
    val request by lazy {
        kernel32.PowerCreateRequest(ReasonContext(AWAKE_REASON))?.takeIf { Pointer.nativeValue(it) != INVALID_HANDLE }
    }
    return HoldPerSleep(
        take = { sleep ->
            val type = when (sleep) {
                IdleSleep.COMPUTER -> SYSTEM_REQUIRED
                IdleSleep.SCREEN -> DISPLAY_REQUIRED
            }
            type.takeIf { request?.let { handle -> kernel32.PowerSetRequest(handle, type) } == true }
        },
        release = { type -> request?.let { kernel32.PowerClearRequest(it, type) } },
    )
}
