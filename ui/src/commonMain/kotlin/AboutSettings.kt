package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.produceLibraries
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

internal const val SOURCE_URL = "https://gitlab.com/marcosFariasDev/tyba"

// why: the Gradle library list sees only :ui's dependencies, not what the Flatpak builds natively or what only :android/:desktop link
private val NativeProjects = listOf(
    Triple("mpv", "GPL-2.0-or-later", "https://mpv.io"),
    Triple("FFmpeg", "LGPL-2.1-or-later, GPL-2.0-or-later", "https://ffmpeg.org"),
    Triple("libplacebo", "LGPL-2.1-or-later", "https://code.videolan.org/videolan/libplacebo"),
    Triple("libass", "ISC", "https://github.com/libass/libass"),
    Triple("mpv-kmp", "Apache-2.0, LGPL-2.1-or-later", "https://github.com/guyuuan/mpv-kmp"),
    Triple("AndroidX Media3", "Apache-2.0", "https://github.com/androidx/media"),
    Triple("OpenJDK", "GPL-2.0 with Classpath Exception", "https://openjdk.org"),
)

private enum class AboutPage { CHANGELOG, LICENSE, LIBRARIES, CRASHES }

@Composable
private fun aboutFile(name: String): String? =
    produceState<String?>(null) { value = runCatching { Res.readBytes("files/about/$name").decodeToString() }.getOrDefault("") }.value

@Composable
internal fun AboutSettings(shown: SettingsSection?) {
    var page by remember { mutableStateOf<AboutPage?>(null) }
    val uri = LocalUriHandler.current
    val version = aboutFile("version.txt")?.trim().orEmpty()
    val chevron: @Composable () -> Unit = { Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }

    Section(SettingsSection.ABOUT, shown) {
        Column(Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.lg)) {
            Text("tyba", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(Res.string.about_version, version), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingRow(stringResource(Res.string.about_changelog), stringResource(Res.string.about_changelog_hint), onClick = { page = AboutPage.CHANGELOG }) { chevron() }
        SettingRow(stringResource(Res.string.about_license), stringResource(Res.string.about_license_hint), onClick = { page = AboutPage.LICENSE }) { chevron() }
        SettingRow(stringResource(Res.string.about_libraries), stringResource(Res.string.about_libraries_hint), onClick = { page = AboutPage.LIBRARIES }) { chevron() }
        SettingRow(stringResource(Res.string.crash_reports), stringResource(Res.string.crash_reports_hint), onClick = { page = AboutPage.CRASHES }) { chevron() }
        SettingRow(stringResource(Res.string.about_source), SOURCE_URL.removePrefix("https://"), onClick = { uri.openUri(SOURCE_URL) }) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    when (page) {
        AboutPage.CHANGELOG -> FullWindowPage(stringResource(Res.string.about_changelog), { page = null }) {
            ScrollingText { ChangelogEntries(aboutFile("CHANGELOG.md").orEmpty()) }
        }
        AboutPage.LICENSE -> FullWindowPage(stringResource(Res.string.about_license), { page = null }) {
            ScrollingText { Text(aboutFile("LICENSE").orEmpty(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
        }
        AboutPage.LIBRARIES -> FullWindowPage(stringResource(Res.string.about_libraries), { page = null }) {
            val libraries by produceLibraries { Res.readBytes("files/about/libraries.json").decodeToString() }
            LibrariesContainer(libraries, Modifier.fillMaxSize(), header = {
                item { SectionHeader(stringResource(Res.string.about_native)) }
                NativeProjects.forEach { (name, license, url) ->
                    item { SettingRow(name, license, onClick = { uri.openUri(url) }) }
                }
                item { SectionHeader(stringResource(Res.string.about_gradle)) }
            })
        }
        AboutPage.CRASHES -> CrashReportsPage { page = null }
        null -> {}
    }
}

@Composable
internal fun FullWindowPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxSize()) {
                AppBar(title, onClose)
                content()
            }
        }
    }

@Composable
internal fun ScrollingText(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = Sizes.formMax).fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.md), content = content)
    }

/** One "## version - date" section of CHANGELOG.md: its [title] and the raw lines below it. */
internal data class ChangelogRelease(val title: String, val lines: List<String>)

/** Splits CHANGELOG.md into its release sections, newest first as written; text before the first `## ` heading is dropped. */
internal fun parseChangelog(text: String): List<ChangelogRelease> {
    val releases = mutableListOf<ChangelogRelease>()
    var title: String? = null
    var lines = mutableListOf<String>()
    for (line in text.lineSequence()) {
        if (line.startsWith("## ")) {
            title?.let { releases += ChangelogRelease(it, lines) }
            title = line.removePrefix("## ").trim()
            lines = mutableListOf()
        } else if (title != null) lines += line
    }
    title?.let { releases += ChangelogRelease(it, lines) }
    return releases
}

// why: the changelog is what scripts/changelog.sh builds from CHANGELOG.md and the `mstack release` tag notes, so three line shapes (`## version - date`, `### group`, `- entry`) are all the Markdown it has
@Composable
private fun ColumnScope.ChangelogEntries(text: String) {
    val releases = remember(text) { parseChangelog(text) }
    releases.forEachIndexed { index, release ->
        var open by remember(release.title) { mutableStateOf(index == 0) }
        Row(
            Modifier.fillMaxWidth().padding(top = Spacing.md).clickable(onClickLabel = release.title, role = Role.Button) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(release.title, Modifier.weight(1f).padding(vertical = Spacing.sm), style = MaterialTheme.typography.titleLarge)
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) release.lines.forEach { line ->
            when {
                line.startsWith("### ") -> Text(
                    line.removePrefix("### "), Modifier.padding(top = Spacing.md, bottom = Spacing.xs),
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                )
                line.startsWith("- ") -> Text("•  " + line.removePrefix("- "), Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** About settings, searched from Settings. */
internal val AboutSearch = listOf(
    SettingEntry(SettingsSection.ABOUT, Res.string.about_changelog, Res.string.about_changelog_hint),
    SettingEntry(SettingsSection.ABOUT, Res.string.about_license, Res.string.about_license_hint),
    SettingEntry(SettingsSection.ABOUT, Res.string.about_libraries, Res.string.about_libraries_hint),
    SettingEntry(SettingsSection.ABOUT, Res.string.about_source),
    SettingEntry(SettingsSection.ABOUT, Res.string.crash_reports, Res.string.crash_reports_hint),
)
