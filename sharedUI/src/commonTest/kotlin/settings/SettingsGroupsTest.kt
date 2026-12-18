package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CategoryGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/ui.md: the categories by intent, every row in exactly one of them, and each platform drawing and searching only its own rows. */
@OptIn(ExperimentalTestApi::class)
class SettingsGroupsTest : UiTest() {
    @Test fun theCategoriesAreTheTenIntentsInOrder() = assertEquals(
        listOf(
            SettingsCategory.WATCHING, SettingsCategory.READING, SettingsCategory.LIBRARY, SettingsCategory.CONTENT, SettingsCategory.DATA,
            SettingsCategory.SOURCES, SettingsCategory.DEVICES, SettingsCategory.PRIVACY, SettingsCategory.APPEARANCE, SettingsCategory.ABOUT,
        ),
        SettingsCategory.entries,
    )

    @Test fun categoriesAreListedGroupByGroup() = assertEquals(CategoryGroup.entries, SettingsCategory.entries.map { it.group }.distinct())

    @Test fun eachCategoryHoldsTheSectionsOfItsIntent() = assertEquals(
        mapOf(
            SettingsCategory.WATCHING to listOf(
                SettingsSection.QUALITY, SettingsSection.AUDIO, SettingsSection.CAPTIONS, SettingsSection.GESTURES, SettingsSection.LINKS,
                SettingsSection.SPONSORBLOCK, SettingsSection.DEARROW, SettingsSection.RYD, SettingsSection.ANISKIP,
            ),
            SettingsCategory.READING to listOf(SettingsSection.READER_READING, SettingsSection.READER_LAYOUT, SettingsSection.READER_DISPLAY, SettingsSection.READER_BOOKS),
            SettingsCategory.LIBRARY to listOf(SettingsSection.SUBSCRIPTIONS, SettingsSection.FEED, SettingsSection.NOTIFICATIONS, SettingsSection.UPDATES_SMART, SettingsSection.AUTOLOAD, SettingsSection.HISTORY, SettingsSection.TRACKERS),
            SettingsCategory.CONTENT to listOf(SettingsSection.RATING, SettingsSection.READING, SettingsSection.TITLES, SettingsSection.DISTRACTIONS),
            SettingsCategory.DATA to listOf(SettingsSection.ARCHIVE, SettingsSection.MANUAL, SettingsSection.CHAPTERS, SettingsSection.LOCATION, SettingsSection.IMAGES, SettingsSection.METERED, SettingsSection.BACKUP),
            SettingsCategory.SOURCES to listOf(SettingsSection.SEARCH_KEYS, SettingsSection.INSTALLED, SettingsSection.SOURCE_ORDER, SettingsSection.REPOS, SettingsSection.AVAILABLE, SettingsSection.MANUAL_INSTALL),
            SettingsCategory.DEVICES to listOf(SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION),
            SettingsCategory.PRIVACY to listOf(SettingsSection.APP_LOCK, SettingsSection.SEARCH_PRIVACY, SettingsSection.NETWORK, SettingsSection.WIREGUARD),
            SettingsCategory.APPEARANCE to listOf(SettingsSection.THEME, SettingsSection.LAYOUT, SettingsSection.LANGUAGE, SettingsSection.ACCESSIBILITY, SettingsSection.SHORTCUTS),
            SettingsCategory.ABOUT to listOf(SettingsSection.ABOUT),
        ),
        SettingsCategory.entries.associateWith { it.sections },
    )

    @Test fun theLongSelfContainedSectionsArePagesOfTheirOwn() = assertEquals(
        listOf(SettingsSection.SPONSORBLOCK, SettingsSection.DEARROW, SettingsSection.RYD, SettingsSection.ANISKIP, SettingsSection.SHORTCUTS),
        SettingsSection.entries.filter { it.page != null },
    )

    @Test fun everySettingSitsInExactlyOneCategory() = Setting.all.forEach { s ->
        assertEquals(1, SettingsCategory.entries.count { s.section in it.sections }, s.id)
    }

    @Test fun theSearchListsOnlyTheRowsEachPlatformDraws() {
        listOf(Setting.devicesReachable, Setting.devicesBattery, Setting.devicesBatteryHelp, Setting.devicesNetwork).forEach {
            assertTrue(it.shownOn(desktop = false), it.id)
            assertFalse(it.shownOn(desktop = true), it.id)
        }
        (listOf(Setting.closeMinimizes, Setting.shortcutsResetAll) + Setting.shortcuts.values).forEach {
            assertTrue(it.shownOn(desktop = true), it.id)
            assertFalse(it.shownOn(desktop = false), it.id)
        }
        assertTrue(Setting.all.none { it.androidOnly && it.desktopOnly })
    }

    private fun title(s: Setting) = runBlocking { getString(s.title) }

    // why: a search hit opens its section (onSection(hit.setting.section)), so a row is reachable when opening its section shows the section or one of its rows
    private fun everySectionOpensOnItsPage(desktop: Boolean) = runComposeUiTest(1300, 2400) {
        val graph = testGraph()
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(graph, shell = testShell(rail = true, large = true), desktop = desktop) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        SettingsSection.entries.filter { desktop || !it.desktopOnly }.forEach { s ->
            section = s
            waitForIdle()
            val texts = listOf(runBlocking { getString(s.title) }) + Setting.all.filter { it.section == s && it.shownOn(desktop) }.map(::title)
            assertTrue(texts.any { onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() }, "${s.name} on desktop=$desktop shows none of $texts")
        }
    }

    @Test fun everySectionOpensOnItsPageOnTheDesktop() = everySectionOpensOnItsPage(desktop = true)

    @Test fun everySectionOpensOnItsPageOnAndroid() = everySectionOpensOnItsPage(desktop = false)
}
