package io.gitlab.marcosfariasdev.tyba.ui

import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SettingsSearchTest {
    private fun text(title: String, hint: String? = null, section: SettingsSection = SettingsSection.QUALITY, sectionTitle: String? = "Quality") =
        SettingText(SettingEntry(section, Res.string.nav_settings), title, hint, "Playback", sectionTitle)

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

    @Test fun everyWordMustMatchInTheTitleOrTheHint() {
        assertEquals(listOf("Default quality"), titles("quality height"))
        assertEquals(emptyList(), titles("quality silence"))
    }

    @Test fun titleMatchesComeBeforeHintMatches() =
        assertEquals(listOf("Quality", "Other"), searchSettings("quality", listOf(text("Other", "Best quality"), text("Quality"))).map { it.title })

    @Test fun blankQueryAndNoMatchGiveNothing() {
        assertEquals(emptyList(), titles(""))
        assertEquals(emptyList(), titles("   "))
        assertEquals(emptyList(), titles("zzz"))
    }

    @Test fun labelNamesCategoryAndSection() {
        assertEquals("Skip silence — Playback › Quality", text("Skip silence").label)
        assertEquals("Theme — Playback", text("Theme", sectionTitle = null).label)
    }

    @Test fun everySectionHasSearchableEntries() {
        val covered = SettingsIndex.map { it.section }.toSet()
        assertEquals(emptySet(), SettingsSection.entries.toSet() - covered)
    }

    @Test fun everyEntryHasATitleInEveryLanguageFile() = runBlocking {
        SettingsIndex.forEach { e ->
            assertTrue(getString(e.title).isNotBlank(), e.title.key)
            e.hint?.let { assertTrue(getString(it).isNotBlank(), it.key) }
        }
    }

    // why: a row added to a settings file without an entry beside it would be missing from search; this reads the sources to catch that
    @Test fun everyRowTitleWrittenInASettingsFileIsInTheIndex() {
        val rows = Regex("""\b(?:SwitchRow|ChoiceRow|ActionRow|SettingRow|PrefSwitch)\(\s*(?:library, \w+, "[^"]+", )?(?:stringResource\()?Res\.string\.(\w+)""")
        val written = File("src/commonMain/kotlin").listFiles().orEmpty()
            .filter { it.name.endsWith("Settings.kt") || it.name == "Language.kt" }
            .flatMap { f -> rows.findAll(f.readText()).map { f.name to it.groupValues[1] }.toList() }
        assertTrue(written.size > 40, "found only ${written.size} rows: is the source path right?")
        val indexed = SettingsIndex.flatMap { listOfNotNull(it.title.key) }.toSet()
        val missing = written.filter { (_, key) -> key !in indexed && key !in NOT_SEARCHABLE }
        assertEquals(emptyList(), missing)
    }

    private companion object {
        // why: shown while something else is going on (a dialog's action, a status line), not as a setting of its own
        val NOT_SEARCHABLE = emptySet<String>()
    }
}
