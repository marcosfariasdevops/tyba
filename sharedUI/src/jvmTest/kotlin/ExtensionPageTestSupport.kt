package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_uninstall
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString

/** How long a test waits for what ExtensionsViewModel loads from the database. */
internal const val EXTENSIONS_WAIT = 10_000L

/**
 * Opens the page of the installed extension [name] from Settings › Extensions › Installed, already on screen. The list and the page come from the
 * database through ExtensionsViewModel, whose scope runs on the real Main dispatcher and not the test's clock, so this waits for the row, then the page.
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.openInstalledExtension(name: String) {
    waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(name, substring = true).fetchSemanticsNodes().isNotEmpty() }
    onNodeWithText(name, substring = true).performClick()
    val uninstall = runBlocking { getString(Res.string.ext_uninstall) }
    waitUntil(timeoutMillis = EXTENSIONS_WAIT) { onAllNodesWithText(uninstall).fetchSemanticsNodes().isNotEmpty() }
}
