package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_delete_all
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_prompt_dismiss
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_prompt_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.crash_reports_empty
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashEnvironment
import io.gitlab.marcosfariasdev.tyba.sharedlogic.crash.CrashReports
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CrashReportsTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }
    private val store = CrashReports.open(createTempDirectory("reports").toFile().toOkioPath()) { CrashEnvironment("1", "Linux", "pc") }

    @AfterTest fun reset() {
        CrashReports.store = null
        CrashReports.errors = null
    }

    @Test fun reportsListWithTheirFirstLineAndDeleteAllEmptiesThem() = runComposeUiTest {
        store.record("main", IllegalStateException("kaboom"))
        setContent { TestHost(testGraph()) { CrashReportsPage {} } }
        onNodeWithText("java.lang.IllegalStateException: kaboom").assertIsDisplayed()
        onNodeWithText(str(SettingsRes.string.crash_delete_all)).performClick()
        onAllNodesWithText(str(SettingsRes.string.crash_delete_all)).onLast().performClick()
        onNodeWithText(str(SettingsRes.string.crash_reports_empty)).assertIsDisplayed()
        assertTrue(store.reports().isEmpty())
    }

    @Test fun theNextStartAsksOnceAndDismissingStopsAsking() = runComposeUiTest {
        store.record("main", RuntimeException("x"))
        assertTrue(store.hasUnseen())
        setContent { TestHost(testGraph()) { CrashPrompt() } }
        onNodeWithText(str(SettingsRes.string.crash_prompt_title)).assertIsDisplayed()
        onNodeWithText(str(SettingsRes.string.crash_prompt_dismiss)).performClick()
        assertFalse(store.hasUnseen())
        assertEquals(1, store.reports().size)
    }

    @Test fun noPromptWithoutACrash() = runComposeUiTest {
        setContent { TestHost(testGraph()) { CrashPrompt() } }
        onNodeWithText(str(SettingsRes.string.crash_prompt_title)).assertDoesNotExist()
    }
}
