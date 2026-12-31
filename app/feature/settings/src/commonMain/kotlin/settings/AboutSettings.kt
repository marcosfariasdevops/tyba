package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import com.mikepenz.aboutlibraries.ui.compose.produceLibraries
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.about_assets
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.about_gradle
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.about_native
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.about_version
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.first_steps_hints_done
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.first_steps_hints_show
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AppBar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalHints
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.OpensIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Sizes
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.openWeb
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_changelog
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_libraries
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_license
import kotlinx.coroutines.CoroutineDispatcher
import org.jetbrains.compose.resources.stringResource

const val SOURCE_URL = "https://github.com/marcosfariasdevops/tyba"

// why: the Gradle library list sees only :app:sharedUI's dependencies, not what the Flatpak and the AppImage build natively or what only :app:androidApp/:app:desktopApp link
private val NativeProjects = listOf(
    Triple("mpv", "GPL-2.0-or-later", "https://mpv.io"),
    Triple("FFmpeg", "LGPL-2.1-or-later, GPL-2.0-or-later", "https://ffmpeg.org"),
    Triple("libplacebo", "LGPL-2.1-or-later", "https://code.videolan.org/videolan/libplacebo"),
    Triple("libass", "ISC", "https://github.com/libass/libass"),
    Triple("dav1d", "BSD-2-Clause", "https://code.videolan.org/videolan/dav1d"),
    Triple("curl", "curl", "https://curl.se"),
    Triple("nghttp2", "MIT", "https://nghttp2.org"),
    Triple("libxml2", "MIT", "https://gitlab.gnome.org/GNOME/libxml2"),
    Triple("OpenSSL", "Apache-2.0", "https://openssl-library.org"),
    Triple("mpv-kmp", "Apache-2.0, LGPL-2.1-or-later", "https://github.com/guyuuan/mpv-kmp"),
    Triple("AndroidX Media3", "Apache-2.0", "https://github.com/androidx/media"),
    Triple("OpenJDK", "GPL-2.0 with Classpath Exception", "https://openjdk.org"),
)

private enum class AboutPage { CHANGELOG, LICENSE, LIBRARIES, DIAGNOSTICS }

@Composable
private fun aboutFile(name: String, readAbout: suspend (String) -> String): String? = produceState<String?>(null, name, readAbout) { value = runCatchingContained { readAbout(name) }.getOrDefault("") }.value

@Composable
fun AboutSettings(shown: SettingsSection?, readAbout: suspend (String) -> String, onShowIntroduction: () -> Unit, ioDispatcher: CoroutineDispatcher) {
    var page by rememberSaveable { mutableStateOf<AboutPage?>(null) }
    val uri = LocalUriHandler.current
    val version = aboutFile("version.txt", readAbout)?.trim().orEmpty()

    // why: a search hit is a row of the category's page, which What's new covers
    val hit = LocalSettingFocus.current.target
    DisposableEffect(hit) {
        if (hit != null) page = null
        onDispose {}
    }
    // why: docs/ui.md, What's new opens in place like the other pages inside a category; the license and the library list stay full-window text
    if (page == AboutPage.CHANGELOG) {
        SubPage(stringResource(CoreRes.string.about_changelog), { page = null }) { ChangelogView(aboutFile("CHANGELOG.md", readAbout).orEmpty()) }
        return
    }
    Section(SettingsSection.FIRST_STEPS, shown) {
        SettingRow(Setting.firstStepsIntro, onClick = onShowIntroduction) { OpensIcon() }
        ShowHintsRow()
    }
    Section(SettingsSection.ABOUT, shown) {
        Column(Modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.lg)) {
            Text("tyba", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(SettingsRes.string.about_version, version), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingRow(Setting.aboutChangelog, onClick = { page = AboutPage.CHANGELOG }) { OpensIcon() }
        SettingRow(Setting.aboutLicense, onClick = { page = AboutPage.LICENSE }) { OpensIcon() }
        SettingRow(Setting.aboutLibraries, onClick = { page = AboutPage.LIBRARIES }) { OpensIcon() }
        SettingRow(Setting.diagnostics, onClick = { page = AboutPage.DIAGNOSTICS }) { OpensIcon() }
        SettingRow(Setting.aboutSource, SOURCE_URL.removePrefix("https://"), onClick = { uri.openWeb(SOURCE_URL) }) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    when (page) {
        AboutPage.LICENSE -> FullWindowPage(stringResource(CoreRes.string.about_license), { page = null }) {
            ScrollingText { Text(aboutFile("LICENSE", readAbout).orEmpty(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
        }

        AboutPage.LIBRARIES -> FullWindowPage(stringResource(CoreRes.string.about_libraries), { page = null }) {
            val libraries by produceLibraries { readAbout("libraries.json") }
            LibrariesContainer(libraries, Modifier.fillMaxSize(), header = {
                item { SectionHeader(stringResource(SettingsRes.string.about_native)) }
                NativeProjects.forEach { (name, license, url) ->
                    item { SettingRow(name, license, onClick = { uri.openWeb(url) }) }
                }
                item { SectionHeader(stringResource(SettingsRes.string.about_assets)) }
                item { SettingRow("country-flag-icons", "MIT", onClick = { uri.openWeb("https://github.com/catamphetamine/country-flag-icons") }) }
                item { SettingRow("Literata", "SIL OFL 1.1", onClick = { uri.openWeb("https://github.com/googlefonts/literata") }) }
                item { SettingRow("Source Serif 4", "SIL OFL 1.1", onClick = { uri.openWeb("https://github.com/adobe-fonts/source-serif") }) }
                item { SettingRow("Inter", "SIL OFL 1.1", onClick = { uri.openWeb("https://github.com/rsms/inter") }) }
                item { SettingRow("Atkinson Hyperlegible Next", "SIL OFL 1.1", onClick = { uri.openWeb("https://github.com/googlefonts/atkinson-hyperlegible-next") }) }
                item { SettingRow("Lexend", "SIL OFL 1.1", onClick = { uri.openWeb("https://github.com/googlefonts/lexend") }) }
                item { SectionHeader(stringResource(SettingsRes.string.about_gradle)) }
            })
        }

        AboutPage.DIAGNOSTICS -> DiagnosticsPage(ioDispatcher) { page = null }

        AboutPage.CHANGELOG, null -> {}
    }
}

/** Brings the one-time hints back, and says so (docs/ui.md). */
@Composable
private fun ShowHintsRow() {
    val hints = LocalHints.current
    val notices = LocalNotices.current
    val done = stringResource(SettingsRes.string.first_steps_hints_done)
    SettingRow(Setting.firstStepsHints) {
        FilledTonalButton({
            hints?.again()
            notices.show(done)
        }, Modifier.testTag("first-steps-hints")) { Text(stringResource(SettingsRes.string.first_steps_hints_show)) }
    }
}

@Composable
fun FullWindowPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize()) {
            AppBar(title, onClose)
            content()
        }
    }
}

@Composable
fun ScrollingText(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.widthIn(max = Sizes.formMax).fillMaxWidth().padding(horizontal = Spacing.gutter, vertical = Spacing.md), content = content)
}
