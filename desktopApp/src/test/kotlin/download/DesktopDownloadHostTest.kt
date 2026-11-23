package io.gitlab.marcosfariasdev.tyba.desktop.download

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class DesktopDownloadHostTest {
    @Test fun unmeteredFollowsTheFlag() {
        val metered = MutableStateFlow(false)
        val host = DesktopDownloadHost(File("."), metered)
        assertEquals(true, host.unmetered())
        metered.value = true
        assertEquals(false, host.unmetered())
        assertNotNull(host.manifests)
    }
}
