package io.gitlab.marcosfariasdev.tyba.desktop.player

import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LibMpvPortTest {
    // why: the runners have no libmpv, as a developer's machine may not; the settings applied at start must not crash there
    @Test
    fun aSettingAppliedAtStartNeedsNoLibmpv() {
        LibMpvPort(CoroutineScope(UnconfinedTestDispatcher())).set("af", "")
    }

    // why: #1666, libmpv's curl reads both from the environment of the process and opens the hosts they list past http-proxy
    @Test
    fun aProxyLeavesNoHostOutsideIt() {
        val libc = NativeLibrary.getInstance("c")
        fun call(name: String): Function = libc.getFunction(name)
        val names = listOf("no_proxy", "NO_PROXY")
        names.forEach { call("setenv").invokeInt(arrayOf<Any>(it, "127.0.0.1,h.example", 1)) }
        val port = LibMpvPort(CoroutineScope(UnconfinedTestDispatcher()))
        port.set("http-proxy", "")
        names.forEach { assertEquals("127.0.0.1,h.example", call("getenv").invokeString(arrayOf<Any>(it), false)) }
        port.set("http-proxy", "http://127.0.0.1:1")
        names.forEach { assertNull(call("getenv").invokeString(arrayOf<Any>(it), false)) }
    }
}
