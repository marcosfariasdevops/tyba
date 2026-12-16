package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_kept
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_help
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingText
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.settings.searchSettings
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsSearchTest {
    private fun text(title: String, hint: String? = null, section: SettingsSection = SettingsSection.QUALITY, sectionTitle: String? = "Quality") = SettingText(Setting.playbackQuality, title, hint, "Playback", sectionTitle)

    private val texts = listOf(
        text("Skip silence", "Cuts quiet stretches"),
        text("Áudio preferido", "Idioma do áudio"),
        text("Default quality", "Best quality up to this height"),
        text("Pause history", "Nothing is added while paused"),
    )

    private fun titles(query: String) = searchSettings(query, texts).map { it.title }

    @Test fun matchingIgnoresCase() = assertEquals(listOf("Skip silence"), titles("SKIP"))

    @Test fun matchingIgnoresAccentsOnBothSides() {
        assertEquals(listOf("Áudio preferido"), titles("audio"))
        assertEquals(listOf("Áudio preferido"), titles("ÁUDIO"))
        assertEquals(listOf("Áudio preferido"), titles("idioma"))
    }

    @Test fun matchingReadsTheHintToo() = assertEquals(listOf("Skip silence"), titles("quiet"))

    @Test fun matchingReadsTheHelpToo() {
        val withHelp = SettingText(Setting.devicesSectionData, "What this device syncs", null, "Devices", null, help = "Off: this device neither sends nor takes it")
        assertEquals(listOf(withHelp), searchSettings("neither sends", texts + withHelp))
    }

    @Test fun aHeaderEntryCarriesItsSectionsHelp() {
        assertEquals(Res.string.sync_help, Setting.header(SettingsSection.SYNC_DATA)?.help)
        assertEquals(null, Setting.header(SettingsSection.THIS_DEVICE))
    }

    @Test fun everyWordMustMatchInTheTitleOrTheHint() {
        assertEquals(listOf("Default quality"), titles("quality height"))
        assertEquals(emptyList(), titles("quality silence"))
    }

    @Test fun titleMatchesComeBeforeHintMatches() = assertEquals(listOf("Quality", "Other"), searchSettings("quality", listOf(text("Other", "Best quality"), text("Quality"))).map { it.title })

    @Test fun blankQueryAndNoMatchGiveNothing() {
        assertEquals(emptyList(), titles(""))
        assertEquals(emptyList(), titles("   "))
        assertEquals(emptyList(), titles("zzz"))
    }

    @Test fun labelNamesCategoryAndSection() {
        assertEquals("Skip silence — Playback › Quality", text("Skip silence").label)
        assertEquals("Theme — Playback", text("Theme", sectionTitle = null).label)
    }

    @Test fun everySectionHasSettings() {
        assertEquals(emptySet(), SettingsSection.entries.toSet() - Setting.all.map { it.section }.toSet())
    }

    @Test fun everySettingHasAUniqueId() {
        val ids = Setting.all.map { it.id }
        assertEquals(emptyList(), ids.groupBy { it }.filterValues { it.size > 1 }.keys.toList())
    }

    @Test fun everySettingHasItsStringsInEveryLanguageFile() = runBlocking {
        Setting.all.forEach { s ->
            assertTrue(getString(s.title).isNotBlank(), s.title.key)
            s.hint?.let { assertTrue(getString(it).isNotBlank(), it.key) }
            s.searchHint?.let { assertTrue(getString(it).isNotBlank(), it.key) }
            s.help?.let { assertTrue(getString(it).isNotBlank(), it.key) }
        }
    }

    @Test fun everySettingIsFoundByItsOwnTitle() = runBlocking {
        val all = Setting.all.map { s ->
            SettingText(s, getString(s.title), s.searchHint?.let { getString(it) }, getString(s.section.category.title), null)
        }
        all.forEach { t -> assertTrue(searchSettings(t.title, all).any { it.setting === t.setting }, t.setting.id) }
    }

    @Test fun keptAndOtherLanguageRowsAreFoundBySearch() = runBlocking {
        val titles = Setting.all.filter { it.section == SettingsSection.TITLES }.map { s ->
            SettingText(s, getString(s.title), s.searchHint?.let { getString(it) }, getString(s.section.category.title), getString(s.section.title))
        }
        assertEquals(2, titles.size)
        assertEquals(getString(Res.string.lang_kept), searchSettings(getString(Res.string.lang_kept), titles).first().title)
        assertEquals(getString(Res.string.lang_other), searchSettings(getString(Res.string.lang_other), titles).first().title)
    }
}
