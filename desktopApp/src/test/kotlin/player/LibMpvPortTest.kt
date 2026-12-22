package io.gitlab.marcosfariasdev.tyba.desktop.player

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlin.test.Test

class LibMpvPortTest {
    // why: the runners have no libmpv, as a developer's machine may not; the settings applied at start must not crash there
    @Test
    fun aSettingAppliedAtStartNeedsNoLibmpv() {
        LibMpvPort(CoroutineScope(UnconfinedTestDispatcher())).set("af", "")
    }
}
