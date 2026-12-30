package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.FeedDensity
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.density
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_view
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_columns
import io.gitlab.marcosfariasdev.tyba.uicore.resources.layout_columns_title
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ViewColumnSliderTest : UiTest() {
    @Test
    fun viewMenuShowsTheColumnSliderOnAPhoneInPortrait() {
        // why: one card of these fills a phone, so there is no count to choose
        for (screen in LayoutScreen.entries.filterNot { it.rowCard }) {
            runComposeUiTest {
                val lib = testGraph()
                runBlocking { lib.prefs.set(screen.pref, FeedDensity(columns = 2)) }
                val view = runBlocking { getString(CoreRes.string.feed_view) }
                val title = runBlocking { getString(CoreRes.string.layout_columns_title) }
                val count = runBlocking { getString(CoreRes.string.layout_columns, 2) }
                setContent { TestHost(lib) { ViewAction(screen, FeedDensity(columns = 2), 360.dp, { runBlocking { lib.prefs.set(screen.pref, it) } }) } }
                onNodeWithContentDescription(view).performClick()
                onNodeWithText(title).assertExists(screen.name)
                onNodeWithText(count).assertExists(screen.name)
            }
        }
    }

    @Test
    fun listModeOnAPhoneHasNothingToChoose() = runComposeUiTest {
        val lib = testGraph()
        val view = runBlocking { getString(CoreRes.string.feed_view) }
        val title = runBlocking { getString(CoreRes.string.layout_columns_title) }
        setContent { TestHost(lib) { ViewAction(LayoutScreen.FEED, FeedDensity.LIST, 360.dp, {}) } }
        onNodeWithContentDescription(view).performClick()
        onNodeWithText(title).assertDoesNotExist()
    }

    @Test
    fun movingTheSliderChangesTheStoredCount() = runComposeUiTest {
        val lib = testGraph()
        runBlocking { lib.prefs.set(LayoutScreen.FEED.pref, FeedDensity(columns = 2)) }
        val view = runBlocking { getString(CoreRes.string.feed_view) }
        setContent {
            TestHost(lib) {
                val d by remember { lib.prefs.density(LayoutScreen.FEED) }.collectAsState(FeedDensity.AUTO)
                ViewAction(LayoutScreen.FEED, d, 360.dp, { runBlocking { lib.prefs.set(LayoutScreen.FEED.pref, it) } })
            }
        }
        onNodeWithContentDescription(view).performClick()
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).performSemanticsAction(SemanticsActions.SetProgress) { val _ = it(1f) }
        waitForIdle()
        assertEquals(FeedDensity(columns = 1), runBlocking { lib.prefs.density(LayoutScreen.FEED).first() })
    }
}
