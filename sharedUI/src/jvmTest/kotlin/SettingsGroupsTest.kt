package io.gitlab.marcosfariasdev.tyba.sharedui

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsGroupsTest {
    @Test fun groupsHoldTheirCategoriesInTheOrderOfTheSpec() = assertEquals(
        mapOf(
            CategoryGroup.WATCHING to listOf(SettingsCategory.PLAYBACK, SettingsCategory.DISTRACTIONS),
            CategoryGroup.READING to listOf(SettingsCategory.READER),
            CategoryGroup.LIBRARY to listOf(SettingsCategory.DATA, SettingsCategory.DOWNLOADS, SettingsCategory.UPDATES, SettingsCategory.EXTENSIONS),
            CategoryGroup.INTEGRATIONS to listOf(SettingsCategory.TRACKERS, SettingsCategory.YOUTUBE, SettingsCategory.ANISKIP),
            CategoryGroup.DEVICES to listOf(SettingsCategory.DEVICES),
            CategoryGroup.APP to listOf(SettingsCategory.LANGUAGE, SettingsCategory.APPEARANCE, SettingsCategory.ACCESSIBILITY, SettingsCategory.DATA_SAVER, SettingsCategory.PRIVACY, SettingsCategory.SHORTCUTS),
            CategoryGroup.ABOUT to listOf(SettingsCategory.ABOUT),
        ),
        SettingsCategory.entries.groupBy { it.group },
    )

    @Test fun categoriesAreListedGroupByGroup() = assertEquals(
        CategoryGroup.entries,
        SettingsCategory.entries.map { it.group }.distinct(),
    )

    @Test fun theTrackersCategoryHoldsTheTrackersSection() = assertEquals(listOf(SettingsSection.TRACKERS), SettingsCategory.TRACKERS.sections)

    @Test fun theYouTubeCategoryHoldsItsThreeSections() = assertEquals(
        listOf(SettingsSection.SPONSORBLOCK, SettingsSection.DEARROW, SettingsSection.RYD),
        SettingsCategory.YOUTUBE.sections,
    )

    @Test fun theAniSkipCategoryHoldsItsSection() = assertEquals(
        listOf(SettingsSection.ANISKIP),
        SettingsCategory.ANISKIP.sections,
    )
}
