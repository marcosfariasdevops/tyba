package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_kept
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_help
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsSearchTest : UiTest() {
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
        assertEquals(CoreRes.string.sync_help, Setting.header(SettingsSection.SYNC_DATA)?.help)
        assertEquals(null, Setting.header(SettingsSection.THIS_DEVICE))
    }

    @Test fun everyWordMustMatchWhereverItStands() {
        assertEquals(listOf("Default quality"), titles("quality height"))
        assertEquals(listOf("Skip silence"), titles("playback silence"))
        assertEquals(emptyList(), titles("silence height"))
    }

    @Test fun theBestAnswerComesFirst() {
        fun entry(title: String, hint: String? = null, words: String = "", sectionWords: String = "") = SettingText(Setting.playbackQuality, title, hint, "Playback", null, words = words, sectionWords = sectionWords)
        val hint = entry("Pause history", hint = "Nothing is added to the proxy")
        val section = entry("Resolver", sectionWords = "proxy, DNS")
        val word = entry("Route", words = "Proxy")
        val inside = entry("Use a proxy")
        val start = entry("Proxy for images")
        val exact = entry("Proxy")
        assertEquals(listOf(exact, start, inside, word, hint, section), searchSettings("proxy", listOf(hint, section, word, inside, start, exact)))
    }

    @Test fun punctuationSeparatesWordsAndIsNoWordItself() {
        val entry = SettingText(Setting.dlsetArchive, "Archive", null, "Downloads & storage", null, sectionWords = "Downloads & data, Wi-Fi")
        listOf("downloads & data", "downloads data", "wi-fi", "wi fi").forEach { assertEquals(listOf(entry), searchSettings(it, listOf(entry)), it) }
        assertEquals(emptyList(), searchSettings("&", listOf(entry)))
    }

    @Test fun titleMatchesComeBeforeHintMatches() = assertEquals(listOf("Quality", "Other"), searchSettings("quality", listOf(text("Other", "Best quality"), text("Quality"))).map { it.title })

    @Test fun blankQueryAndNoMatchGiveNothing() {
        assertEquals(emptyList(), titles(""))
        assertEquals(emptyList(), titles("   "))
        assertEquals(emptyList(), titles("zzz"))
    }

    @Test fun thePlaceNamesCategoryAndSection() {
        assertEquals("Playback › Quality", text("Skip silence").place)
        assertEquals("Playback", text("Theme", sectionTitle = null).place)
    }

    private val index by lazy { runBlocking { Setting.all.map { settingText(it) } } }

    private fun found(query: String) = searchSettings(query, index).map { it.setting }

    @Test fun aSettingIsFoundByWhatElsePeopleCallIt() {
        val expected = mapOf(
            "dark mode" to Setting.appearanceMode,
            "incognito" to Setting.playbackPauseHistory,
            "SOCKS5" to Setting.netProxy,
            "dns over https" to Setting.netDoh,
            "NSFW" to Setting.sfwMode,
            "passwords" to Setting.secrets,
            "release notes" to Setting.aboutChangelog,
            "logs" to Setting.diagnostics,
            "vpn" to Setting.netTunnel,
            "magnet" to Setting.torrentsOn,
            "closed captions" to Setting.playbackCaptions,
            "OPML" to Setting.dataImport,
            "NewPipe" to Setting.dataImportApp,
            "fingerprint" to Setting.lockSwitch,
            "inbox" to Setting.feedRecentWindow,
            "all works" to Setting.libraryStart,
            "watched" to Setting.feedHideFinished,
            "already read" to Setting.feedHideFinished,
            "bell" to Setting.notifyFollows,
            "show in inbox" to Setting.notifyFollows,
            "permission" to Setting.notifySystem,
            "doze" to Setting.refreshBattery,
            "background" to Setting.notifyBackgroundRefresh,
            "smart updates" to Setting.updatesSmart,
            "binge" to Setting.playbackAutoplay,
        )
        assertEquals(emptyMap(), expected.filter { (query, setting) -> setting !in found(query) })
    }

    @Test fun aSettingIsFoundByItsCategoryAndItsSection() {
        SettingsSection.entries.filter { it.named }.forEach { section ->
            val place = runBlocking { getString(section.category.title) + " " + getString(section.title) }
            assertEquals(emptyList(), Setting.all.filter { it.section == section } - found(place).toSet(), section.name)
        }
    }

    @Test fun aSettingThatDependsOnAnotherNamesItAndSitsBesideIt() = runBlocking {
        val dependent = index.filter { it.setting.under != null }
        assertTrue(dependent.isNotEmpty())
        dependent.forEach { t ->
            val under = checkNotNull(t.setting.under)
            assertEquals(under.section, t.setting.section, t.setting.id)
            assertTrue(getString(under.title) in t.note.orEmpty(), t.setting.id)
        }
        // why: a row that is always there needs no word on when it shows
        assertEquals(null, settingText(Setting.playbackQuality).note)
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
        assertEquals(4, titles.size)
        assertEquals(getString(CoreRes.string.lang_kept), searchSettings(getString(CoreRes.string.lang_kept), titles).first().title)
        assertEquals(getString(CoreRes.string.lang_other), searchSettings(getString(CoreRes.string.lang_other), titles).first().title)
    }
}
