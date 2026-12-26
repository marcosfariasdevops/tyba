package io.gitlab.marcosfariasdev.tyba.desktop.player

import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Platform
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

    // why: #2026, Windows has no library named "c", so 0.19.0 stopped there before its window. The runners of the unit tests are Linux, so
    // the choice is checked for each system here, and scripts/package/msi-smoke.sh starts the installed app
    @Test
    fun theNumberFormatIsSetInTheCLibraryLibmpvUses() {
        assertEquals(CLocale("c", 1), cLocale(Platform.LINUX))
        assertEquals(CLocale("ucrtbase", 4), cLocale(Platform.WINDOWS))
        assertEquals(CLocale("c", 4), cLocale(Platform.MAC))
    }

    // why: a comma as the decimal sign makes mpv_create refuse to start
    @Test
    fun aPlayerPutsTheDecimalPointBack() {
        val setlocale = NativeLibrary.getInstance(cLocale(Platform.getOSType()).library).getFunction("setlocale")
        val numeric = cLocale(Platform.getOSType()).numeric
        setlocale.invokePointer(arrayOf<Any>(numeric, "C.UTF-8"))
        LibMpvPort(CoroutineScope(UnconfinedTestDispatcher()))
        assertEquals("C", setlocale.invokePointer(arrayOf<Any?>(numeric, null)).getString(0))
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
