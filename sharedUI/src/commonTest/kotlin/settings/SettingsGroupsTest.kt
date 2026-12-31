package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.CategoryGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** docs/ui.md: the categories by intent, every row in exactly one of them, and each platform drawing and searching only its own rows. */
class SettingsGroupsTest : UiTest() {
    @Test fun theCategoriesAreTheFourteenIntentsGroupByGroup() = assertEquals(
        listOf(
            CategoryGroup.APP to listOf(SettingsCategory.APPEARANCE, SettingsCategory.PLAYBACK, SettingsCategory.READING),
            CategoryGroup.CONTENT to listOf(SettingsCategory.LIBRARY, SettingsCategory.CONTENT, SettingsCategory.NOTIFICATIONS, SettingsCategory.SOURCES, SettingsCategory.INTEGRATIONS, SettingsCategory.AI),
            CategoryGroup.DATA to listOf(SettingsCategory.DOWNLOADS, SettingsCategory.DEVICES, SettingsCategory.NETWORK),
            CategoryGroup.SAFETY to listOf(SettingsCategory.PRIVACY, SettingsCategory.ABOUT),
        ),
        SettingsCategory.entries.groupBy { it.group }.toList(),
    )

    @Test fun categoriesAreListedGroupByGroup() = assertEquals(SettingsCategory.entries, CategoryGroup.entries.flatMap { group -> SettingsCategory.entries.filter { it.group == group } })

    @Test fun eachCategoryHoldsTheSectionsOfItsIntent() = assertEquals(
        mapOf(
            SettingsCategory.APPEARANCE to listOf(SettingsSection.THEME, SettingsSection.LAYOUT, SettingsSection.ACCESSIBILITY, SettingsSection.SCREEN_LAYOUTS, SettingsSection.SHORTCUTS),
            SettingsCategory.PLAYBACK to listOf(SettingsSection.QUALITY, SettingsSection.AUDIO, SettingsSection.CAPTIONS, SettingsSection.GESTURES, SettingsSection.LINKS),
            SettingsCategory.READING to listOf(SettingsSection.READER_READING, SettingsSection.READER_LAYOUT, SettingsSection.READER_DISPLAY, SettingsSection.READER_BOOKS),
            SettingsCategory.LIBRARY to listOf(SettingsSection.FEED, SettingsSection.LIBRARY, SettingsSection.SUBSCRIPTIONS, SettingsSection.TRACKING, SettingsSection.HISTORY),
            SettingsCategory.CONTENT to listOf(SettingsSection.RATING, SettingsSection.READING, SettingsSection.TITLES, SettingsSection.DISTRACTIONS),
            SettingsCategory.NOTIFICATIONS to listOf(SettingsSection.NOTIFICATIONS, SettingsSection.UPDATES_SMART, SettingsSection.AUTOLOAD),
            SettingsCategory.SOURCES to listOf(SettingsSection.SEARCH_KEYS, SettingsSection.HEALTH, SettingsSection.INSTALLED, SettingsSection.SOURCE_ORDER, SettingsSection.REPOS, SettingsSection.AVAILABLE, SettingsSection.MANUAL_INSTALL),
            SettingsCategory.INTEGRATIONS to listOf(SettingsSection.TRACKERS, SettingsSection.TELEGRAM, SettingsSection.SPONSORBLOCK, SettingsSection.DEARROW, SettingsSection.RYD, SettingsSection.ANISKIP),
            SettingsCategory.AI to listOf(SettingsSection.AI),
            SettingsCategory.DOWNLOADS to listOf(SettingsSection.ARCHIVE, SettingsSection.MANUAL, SettingsSection.DOWNLOAD_SUBTITLES, SettingsSection.CHAPTERS, SettingsSection.LOCATION, SettingsSection.IMAGES, SettingsSection.METERED, SettingsSection.TORRENTS),
            SettingsCategory.DEVICES to listOf(SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION, SettingsSection.BACKUP, SettingsSection.TRANSFER),
            SettingsCategory.NETWORK to listOf(SettingsSection.NETWORK, SettingsSection.WIREGUARD),
            SettingsCategory.PRIVACY to listOf(SettingsSection.APP_LOCK, SettingsSection.SEARCH_PRIVACY),
            SettingsCategory.ABOUT to listOf(SettingsSection.FIRST_STEPS, SettingsSection.ABOUT),
        ),
        SettingsCategory.entries.associateWith { it.sections },
    )

    @Test fun theSectionsFollowTheirCategories() = assertEquals(SettingsCategory.entries.flatMap { it.sections }, SettingsSection.entries)

    @Test fun theLongSelfContainedSectionsArePagesOfTheirOwn() = assertEquals(
        listOf(
            SettingsSection.SCREEN_LAYOUTS, SettingsSection.SHORTCUTS, SettingsSection.SPONSORBLOCK, SettingsSection.DEARROW, SettingsSection.RYD, SettingsSection.ANISKIP,
            SettingsSection.TORRENTS, SettingsSection.BACKUP, SettingsSection.TRANSFER, SettingsSection.WIREGUARD,
        ),
        SettingsSection.entries.filter { it.page != null },
    )

    // why: the tile of a page that is one of another section's rows would show twice if it also stood at the end of the category
    @Test fun thePagesAmongRowsOpenFromTheRowsOfAnotherSection() = assertEquals(listOf(SettingsSection.SCREEN_LAYOUTS, SettingsSection.SHORTCUTS), SettingsSection.entries.filter { it.page?.amongRows == true })

    @Test fun aSectionThatIsItsWholeCategoryIsNotNamedAgain() = assertEquals(listOf(SettingsSection.AI, SettingsSection.NETWORK), SettingsSection.entries.filter { !it.named })

    @Test fun everySettingSitsInExactlyOneCategory() = Setting.all.forEach { s ->
        assertEquals(1, SettingsCategory.entries.count { s.section in it.sections }, s.id)
    }

    @Test fun theSearchListsOnlyTheRowsEachPlatformDraws() {
        listOf(Setting.devicesReachable, Setting.devicesBattery, Setting.devicesBatteryHelp, Setting.devicesNetwork, Setting.notifySystem, Setting.refreshBattery).forEach {
            assertTrue(it.shownOn(desktop = false), it.id)
            assertFalse(it.shownOn(desktop = true), it.id)
        }
        (listOf(Setting.closeMinimizes, Setting.shortcutsResetAll) + Setting.shortcuts.values).forEach {
            assertTrue(it.shownOn(desktop = true), it.id)
            assertFalse(it.shownOn(desktop = false), it.id)
        }
        assertTrue(Setting.all.none { it.androidOnly && it.desktopOnly })
        assertEquals(Setting.all.filter { !it.androidOnly && !it.desktopOnly }, Setting.all.filter { it.shownOn(desktop = false, ios = true) })
    }
}
