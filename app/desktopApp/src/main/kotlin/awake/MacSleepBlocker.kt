package io.gitlab.marcosfariasdev.tyba.desktop.awake

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference

/** IOKit's power assertions. */
internal interface PowerAssertions {
    /** The id of a new assertion of [type], or null when the system refuses it. */
    fun create(type: String, name: String): Int?

    fun release(id: Int)
}

/** macOS drops a process's assertions when it ends; `pmset -g assertions` lists them. */
internal fun macSleepBlocker(assertions: PowerAssertions = IoKitAssertions()): SleepBlocker = HoldPerSleep(
    take = { sleep ->
        val type = when (sleep) {
            IdleSleep.COMPUTER -> "PreventUserIdleSystemSleep"
            IdleSleep.SCREEN -> "PreventUserIdleDisplaySleep"
        }
        assertions.create(type, AWAKE_REASON)
    },
    release = assertions::release,
)

private const val LEVEL_ON = 255
private const val UTF8 = 0x08000100

// why: JNA binds a method to the C function of the same name, so the names are the framework's, not camel case
@Suppress("FunctionName")
private interface CoreFoundationStrings : Library {
    fun CFStringCreateWithCString(alloc: Pointer?, value: String, encoding: Int): Pointer?
    fun CFRelease(ref: Pointer)
}

// why: JNA binds a method to the C function of the same name, so the names are the framework's, not camel case
@Suppress("FunctionName")
private interface IoKit : Library {
    fun IOPMAssertionCreateWithName(type: Pointer, level: Int, name: Pointer, id: IntByReference): Int
    fun IOPMAssertionRelease(id: Int): Int
}

private class IoKitAssertions : PowerAssertions {
    private val cf: CoreFoundationStrings by lazy { Native.load("CoreFoundation", CoreFoundationStrings::class.java) }
    private val ioKit: IoKit by lazy { Native.load("IOKit", IoKit::class.java) }

    override fun create(type: String, name: String): Int? = withString(type) { cfType ->
        withString(name) { cfName ->
            val id = IntByReference()
            if (ioKit.IOPMAssertionCreateWithName(cfType, LEVEL_ON, cfName, id) == 0) id.value else null
        }
    }

    override fun release(id: Int) {
        ioKit.IOPMAssertionRelease(id)
    }

    // why: a NULL string is not released, since CFRelease(NULL) aborts
    private fun <T> withString(value: String, block: (Pointer) -> T?): T? {
        val string = cf.CFStringCreateWithCString(null, value, UTF8) ?: return null
        return try {
            block(string)
        } finally {
            cf.CFRelease(string)
        }
    }
}
