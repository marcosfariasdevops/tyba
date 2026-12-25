package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.ui.test.ComposeUiTest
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
import io.gitlab.marcosfariasdev.tyba.sharedui.tempDirectory
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.CoroutineContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Runs work where it is dispatched, so a screen has read its files by the time the test looks; the graph's own IO dispatcher is a real thread pool. */
internal object ImmediateDispatcher : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) = block.run()
}

/** An IO dispatcher that keeps its work until [runHeld], so a test sees what the screen shows and changes before any of it ran. */
internal class HeldDispatcher : CoroutineDispatcher() {
    private val held = mutableListOf<Runnable>()

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        held.add(block)
    }

    /** Runs what is held, on the calling thread; false when there was nothing. */
    fun runHeld(): Boolean {
        val work = held.toList()
        held.clear()
        work.forEach { it.run() }
        return work.isNotEmpty()
    }
}

/** Runs [io]'s work, and whatever it leads the screen to ask of it next, until none is left. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.release(io: HeldDispatcher) {
    do waitForIdle() while (io.runHeld())
}

@OptIn(ExperimentalTestApi::class)
class CrashReportsTest : UiTest() {
    private fun str(r: StringResource) = runBlocking { getString(r) }
    private val store = CrashReports.open(tempDirectory("reports")) { CrashEnvironment("1", "Linux", "pc") }

    @AfterTest fun reset() {
        CrashReports.store = null
        CrashReports.errors = null
    }

    @Test fun reportsListWithTheirFirstLineAndDeleteAllEmptiesThem() = runComposeUiTest {
        store.record("main", IllegalStateException("kaboom"))
        setContent { TestHost(testGraph()) { CrashReportsPage(ImmediateDispatcher) {} } }
        onNodeWithText("java.lang.IllegalStateException: kaboom").assertIsDisplayed()
        onNodeWithText(str(SettingsRes.string.crash_delete_all)).performClick()
        onAllNodesWithText(str(SettingsRes.string.crash_delete_all)).onLast().performClick()
        onNodeWithText(str(SettingsRes.string.crash_reports_empty)).assertIsDisplayed()
        assertTrue(store.reports().isEmpty())
    }

    @Test fun theNextStartAsksOnceAndDismissingStopsAsking() = runComposeUiTest {
        store.record("main", RuntimeException("x"))
        assertTrue(store.hasUnseen())
        setContent { TestHost(testGraph()) { CrashPrompt(ImmediateDispatcher) } }
        onNodeWithText(str(SettingsRes.string.crash_prompt_title)).assertIsDisplayed()
        onNodeWithText(str(SettingsRes.string.crash_prompt_dismiss)).performClick()
        waitForIdle()
        assertFalse(store.hasUnseen())
        assertEquals(1, store.reports().size)
    }

    @Test fun noPromptWithoutACrash() = runComposeUiTest {
        setContent { TestHost(testGraph()) { CrashPrompt(ImmediateDispatcher) } }
        onNodeWithText(str(SettingsRes.string.crash_prompt_title)).assertDoesNotExist()
    }

    @Test fun thePageListsOnTheIoDispatcherAndDoesNotSayThereAreNoReportsWhileItDoes() = runComposeUiTest {
        store.record("main", IllegalStateException("kaboom"))
        val io = HeldDispatcher()
        setContent { TestHost(testGraph()) { CrashReportsPage(io) {} } }
        onNodeWithText("java.lang.IllegalStateException: kaboom").assertDoesNotExist()
        onNodeWithText(str(SettingsRes.string.crash_reports_empty)).assertDoesNotExist()
        release(io)
        onNodeWithText("java.lang.IllegalStateException: kaboom").assertIsDisplayed()
    }

    @Test fun deleteAllDeletesOnTheIoDispatcher() = runComposeUiTest {
        store.record("main", IllegalStateException("kaboom"))
        val io = HeldDispatcher()
        setContent { TestHost(testGraph()) { CrashReportsPage(io) {} } }
        release(io)
        onNodeWithText(str(SettingsRes.string.crash_delete_all)).performClick()
        onAllNodesWithText(str(SettingsRes.string.crash_delete_all)).onLast().performClick()
        waitForIdle()
        assertEquals(1, store.reports().size)
        release(io)
        assertTrue(store.reports().isEmpty())
        onNodeWithText(str(SettingsRes.string.crash_reports_empty)).assertIsDisplayed()
    }

    @Test fun thePromptLooksForACrashAndAcknowledgesItOnTheIoDispatcher() = runComposeUiTest {
        store.record("main", RuntimeException("x"))
        val io = HeldDispatcher()
        setContent { TestHost(testGraph()) { CrashPrompt(io) } }
        onNodeWithText(str(SettingsRes.string.crash_prompt_title)).assertDoesNotExist()
        release(io)
        onNodeWithText(str(SettingsRes.string.crash_prompt_dismiss)).performClick()
        waitForIdle()
        assertTrue(store.hasUnseen())
        release(io)
        assertFalse(store.hasUnseen())
    }
}
