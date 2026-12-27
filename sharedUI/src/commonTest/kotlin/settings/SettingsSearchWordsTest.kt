package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.words
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals

/** The words the search matches and never shows, read from the string files, as a test runs in one language only. */
class SettingsSearchWordsTest {
    private val languages = listOf("values", "values-pt", "values-zh")

    private fun read(language: String): Map<String, String> {
        val file = "../ui-core/src/commonMain/composeResources/$language/strings_core_settings_words.xml".toPath()
        return Regex("<string name=\"(\\w+)\">(.*?)</string>").findAll(systemFileSystem().read(file) { readUtf8() }).associate { it.groupValues[1] to it.groupValues[2].replace("&amp;", "&") }
    }

    // why: what the settings pages were called up to 0.13, which people who learned them still type
    private val former = mapOf(
        listOf("Watching & listening", "Assistir e ouvir", "观看与收听") to listOf(
            SettingsSection.QUALITY, SettingsSection.AUDIO, SettingsSection.CAPTIONS, SettingsSection.GESTURES, SettingsSection.LINKS,
            SettingsSection.SPONSORBLOCK, SettingsSection.DEARROW, SettingsSection.RYD, SettingsSection.ANISKIP,
        ),
        listOf("Library & feed", "Biblioteca e feed", "媒体库与动态") to listOf(
            SettingsSection.FEED, SettingsSection.SUBSCRIPTIONS, SettingsSection.TRACKING, SettingsSection.HISTORY, SettingsSection.NOTIFICATIONS,
            SettingsSection.UPDATES_SMART, SettingsSection.AUTOLOAD, SettingsSection.TRACKERS, SettingsSection.TRANSFER,
        ),
        listOf("Content & filters", "Conteúdo e filtros", "内容与过滤") to listOf(SettingsSection.RATING, SettingsSection.READING, SettingsSection.TITLES, SettingsSection.DISTRACTIONS),
        listOf("Downloads & data", "Downloads e dados", "下载与数据") to listOf(
            SettingsSection.ARCHIVE,
            SettingsSection.MANUAL,
            SettingsSection.CHAPTERS,
            SettingsSection.LOCATION,
            SettingsSection.IMAGES,
            SettingsSection.METERED,
            SettingsSection.BACKUP,
        ),
        listOf("Devices & sync", "Dispositivos e sincronização", "设备与同步") to listOf(SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION),
        listOf("Privacy & network", "Privacidade e rede", "隐私与网络") to listOf(SettingsSection.NETWORK, SettingsSection.WIREGUARD, SettingsSection.APP_LOCK, SettingsSection.SEARCH_PRIVACY),
    )

    @Test fun everySectionIsFoundByTheNameItsCategoryHadInEveryLanguage() = languages.forEachIndexed { i, language ->
        val words = read(language)
        val missing = former.flatMap { (names, sections) -> sections.filter { names[i] !in words[it.words.key].orEmpty() } }
        assertEquals(emptyList(), missing, language)
    }

    // why: Library had an Updates section up to 0.13; the Feed's Inbox took its place, and Library opens on All works where it opened on Updates
    @Test fun theFormerUpdatesSectionLeadsToTheFeedAndToWhereLibraryOpens() = listOf("Updates", "Novidades", "更新").forEachIndexed { i, name ->
        val words = read(languages[i])
        val lists = listOf(SettingsSection.FEED.words.key, checkNotNull(Setting.libraryStart.words).key)
        assertEquals(emptyList(), lists.filter { name !in words[it].orEmpty() }, languages[i])
    }

    // why: the two rows of Library sat under Layout, in Appearance & accessibility, before they had a section of their own
    @Test fun librarysRowsAreFoundByThePlaceTheyHadUnderAppearance() = listOf("Appearance & accessibility, Layout", "Aparência e acessibilidade, Layout", "外观与无障碍、布局").forEachIndexed { i, place ->
        assertEquals(true, place in read(languages[i])[SettingsSection.LIBRARY.words.key].orEmpty(), languages[i])
    }

    @Test fun portugueseFindsWhatIsKeptOfflineByBothItsWords() {
        val words = read("values-pt")
        val lists = listOf(SettingsSection.ARCHIVE, SettingsSection.MANUAL, SettingsSection.CHAPTERS).map { words[it.words.key].orEmpty() }
        assertEquals(emptyList(), lists.filter { "salvar" !in it || "guardar" !in it })
    }

    @Test fun everyLanguageHasTheSameWordLists() {
        val used = (SettingsSection.entries.map { it.words.key } + Setting.all.mapNotNull { it.words?.key }).toSet()
        languages.forEach { language ->
            val words = read(language)
            assertEquals(used, words.keys, language)
            assertEquals(emptyList(), words.filterValues { it.isBlank() }.keys.toList(), language)
        }
    }
}
