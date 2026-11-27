package io.gitlab.marcosfariasdev.tyba.sharedui

import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsGroupsTest {
    @Test fun groupsHoldTheirCategoriesInTheOrderOfTheSpec() = assertEquals(
        mapOf(
            CategoryGroup.WATCHING to listOf(SettingsCategory.PLAYBACK, SettingsCategory.READER, SettingsCategory.LANGUAGE, SettingsCategory.DISTRACTIONS, SettingsCategory.INTEGRATIONS),
            CategoryGroup.LIBRARY to listOf(SettingsCategory.DATA, SettingsCategory.DOWNLOADS, SettingsCategory.UPDATES, SettingsCategory.EXTENSIONS),
            CategoryGroup.APP to listOf(SettingsCategory.APPEARANCE, SettingsCategory.ACCESSIBILITY, SettingsCategory.DATA_SAVER, SettingsCategory.PRIVACY, SettingsCategory.DEVICES, SettingsCategory.SHORTCUTS),
            CategoryGroup.ABOUT to listOf(SettingsCategory.ABOUT),
        ),
        SettingsCategory.entries.groupBy { it.group },
    )

    @Test fun categoriesAreListedGroupByGroup() = assertEquals(
        CategoryGroup.entries,
        SettingsCategory.entries.map { it.group }.distinct(),
    )
}
