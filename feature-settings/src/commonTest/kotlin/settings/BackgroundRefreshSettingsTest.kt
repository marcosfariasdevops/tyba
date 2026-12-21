package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BackgroundRefreshSettingsTest {
    @Test
    fun theCatalogueListsBackgroundRefreshAboveTheRefreshInterval() = runBlocking {
        val refresh = Setting.all.single { it.pref == BackgroundRefreshPref }
        val every = Setting.all.single { it.pref == BackgroundCheckPref }
        assertEquals(SettingsSection.NOTIFICATIONS, refresh.section)
        assertEquals("Background refresh", getString(refresh.title))
        assertEquals("Check followed sources for new releases", refresh.searchHint?.let { getString(it) })
        assertTrue(Setting.all.indexOf(refresh) < Setting.all.indexOf(every))
    }
}
