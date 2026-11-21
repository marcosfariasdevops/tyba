package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.pref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncPausedPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.core.sync.onPref
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DevicesSettingsTest {
    @Test
    fun categoryHoldsTheSyncSections() = assertEquals(
        listOf(SettingsSection.THIS_DEVICE, SettingsSection.SYNC_DATA, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_STATUS),
        SettingsCategory.DEVICES.sections,
    )

    private fun ComposeUiTest.toggle(tag: String) {
        onNodeWithTag(tag).performScrollTo()
        onNode(hasAnyAncestor(hasTestTag(tag)) and isToggleable(), useUnmergedTree = true).performClick()
    }

    private fun ComposeUiTest.show(library: Library) =
        setContent { TestHost(library, shell = testShell(wide = true)) { SettingsScreen(library, SettingsSection.SYNC_DATA, {}, null) } }

    @Test
    fun aTypeSwitchTurnsThatTypeOffOnThisDevice() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        SyncType.entries.forEach { onNodeWithTag("sync-type-${it.name.lowercase()}").assertExists() }
        toggle("sync-type-history")
        waitUntil { !runBlocking { library.pref(SyncType.HISTORY.onPref).first() } }
    }

    @Test
    fun theScanButtonAppearsOnlyWithAScannerAndOpensIt() = runComposeUiTest {
        val library = testLibrary()
        var scans = 0
        var scanner: QrScanner? = null
        setContent { TestHost(library, shell = testShell(wide = true)) { CompositionLocalProvider(LocalQrScanner provides scanner) { PairDialog(library) {} } } }
        onNodeWithTag("pair-dialog").assertExists()
        onNodeWithTag("pair-scan").assertDoesNotExist()
        scanner = object : QrScanner { override fun scan() { scans++ } }
        setContent { TestHost(library, shell = testShell(wide = true)) { CompositionLocalProvider(LocalQrScanner provides scanner) { PairDialog(library) {} } } }
        onNodeWithTag("pair-scan").performClick()
        assertEquals(1, scans)
    }

    @Test
    fun pauseWritesTheSetting() = runComposeUiTest {
        val library = testLibrary()
        show(library)
        toggle("sync-pause")
        waitUntil { runBlocking { library.pref(SyncPausedPref).first() } }
    }
}
