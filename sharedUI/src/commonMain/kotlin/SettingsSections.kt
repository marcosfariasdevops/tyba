package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.extension.ExtensionSettingsScreen
import io.gitlab.marcosfariasdev.tyba.sharedui.history.HistorySourcesPage
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.AutoloadSection
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.NotificationsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.updates.SmartUpdatesSection
import org.jetbrains.compose.resources.stringResource

/** The pages a section opens in place of its category's page (docs/ui.md), besides the sections that are pages of their own. */
internal object InPlace {
    /** History › Per source: the list; `history:<source>` is one source's page. */
    const val HISTORY_SOURCES = "history"

    /** Archive › Removed from archive. */
    const val REMOVED_DOWNLOADS = "removed"
}

/**
 * The page open in place of the category's page: a section's name (a section with a [SettingsSection.page]) or one of [InPlace]; null for the category's page.
 * why: a string, so the open page survives a configuration change, and one holder for the category, so any page replaces the whole of it.
 */
internal val LocalOpenPage = staticCompositionLocalOf<MutableState<String?>> { mutableStateOf(null) }

/** A category drawn as its sections (docs/ui.md): the inline ones under their headers, then a tile for each that is a page of its own. [section] is the one a link or a search hit opened. */
@Composable
internal fun SectionsPage(library: Library, category: SettingsCategory, section: SettingsSection?) {
    val desktop = LocalDesktop.current
    val open = rememberSaveable(section) { mutableStateOf(section?.takeIf { it.page != null }?.name) }
    val back = { open.value = null }
    // why: picking a search hit for a page that was open before keeps [section] unchanged, so the saveable above does not reset; the new target reopens it
    val target = LocalSettingFocus.current.target
    DisposableEffect(target) {
        target?.section?.takeIf { it.page != null && it.category == category }?.let { open.value = it.name }
        onDispose {}
    }
    CompositionLocalProvider(LocalOpenPage provides open) {
        val page = open.value
        when {
            page == null -> {
                val sections = category.sections.filter { desktop || !it.desktopOnly }
                sections.filter { it.page == null }.forEach { SectionContent(library, it, null) }
                val pages = sections.filter { it.page != null }
                if (pages.isNotEmpty()) {
                    category.pagesTitle?.let { SectionHeader(stringResource(it), GroupInset + Spacing.gutter) }
                    SettingsGroup {
                        pages.forEach { s ->
                            val tile = checkNotNull(s.page)
                            NavRow(stringResource(s.title), stringResource(tile.hint), tile.icon) { open.value = s.name }
                        }
                    }
                }
            }

            page == InPlace.REMOVED_DOWNLOADS -> RemovedPage(library, back)

            page.substringBefore(':') == InPlace.HISTORY_SOURCES -> HistorySourcesPage(
                library,
                page.substringAfter(':', "").ifEmpty { null },
                { id -> open.value = InPlace.HISTORY_SOURCES + id?.let { ":$it" }.orEmpty() },
                back,
            )

            else -> SettingsSection.entries.firstOrNull { it.name == page }?.let { s ->
                SubPage(stringResource(s.title), back) { SectionContent(library, s, s) }
            }
        }
    }
}

/** The rows of [section] as its category's page draws them: under its header when [shown] is null, alone when it is [shown]. */
@Composable
internal fun SectionContent(library: Library, section: SettingsSection, shown: SettingsSection?) {
    when (section) {
        SettingsSection.QUALITY -> PlaybackSection(library, shown)

        SettingsSection.AUDIO -> AudioLanguageSection(library, shown)

        SettingsSection.CAPTIONS -> CaptionsLanguageSection(library, shown)

        SettingsSection.GESTURES -> GesturesSection(library, shown)

        SettingsSection.LINKS -> LinksSection(library, shown)

        SettingsSection.SPONSORBLOCK -> SponsorBlockSection(library, shown)

        SettingsSection.DEARROW -> DeArrowSection(library, shown)

        SettingsSection.RYD -> RydSection(library, shown)

        SettingsSection.ANISKIP -> AniSkipSettings(library, shown)

        SettingsSection.SUBSCRIPTIONS -> SubscriptionsSection(library, shown)

        SettingsSection.NOTIFICATIONS -> NotificationsSection(library, shown)

        SettingsSection.UPDATES_SMART -> SmartUpdatesSection(library, shown)

        SettingsSection.AUTOLOAD -> AutoloadSection(library, shown)

        SettingsSection.HISTORY -> HistorySection(library, shown)

        SettingsSection.TRACKERS -> TrackingSection(library, shown)

        SettingsSection.RATING -> RatingSection(library, shown)

        SettingsSection.READING -> ReadingLanguagesSection(library, shown)

        SettingsSection.TITLES -> TitlesLanguageSection(library, shown)

        SettingsSection.DISTRACTIONS -> DistractionsSettings(library, shown)

        SettingsSection.ARCHIVE -> ArchiveSection(library, shown)

        SettingsSection.MANUAL -> ManualDownloadsSection(library, shown)

        SettingsSection.CHAPTERS -> DownloadChaptersSection(library, shown)

        SettingsSection.LOCATION -> DownloadLocationSection(library, shown)

        SettingsSection.IMAGES -> ImagesSection(library, shown)

        SettingsSection.METERED -> MeteredSection(library, shown)

        SettingsSection.BACKUP -> BackupSection(library, shown)

        SettingsSection.THEME -> ThemeSection(library, shown)

        SettingsSection.LAYOUT -> LayoutSection(library, shown)

        SettingsSection.LANGUAGE -> AppLanguageSection(library, shown)

        SettingsSection.ACCESSIBILITY -> AccessibilitySettings(library, shown)

        SettingsSection.SHORTCUTS -> ShortcutsSettings(library, shown)

        // why: these categories share state across their sections and draw themselves (CategoryContent)
        SettingsSection.READER_READING, SettingsSection.READER_LAYOUT, SettingsSection.READER_DISPLAY, SettingsSection.READER_BOOKS -> ReaderDefaultsSettings(library, shown ?: section)

        SettingsSection.SEARCH_KEYS, SettingsSection.INSTALLED, SettingsSection.SOURCE_ORDER, SettingsSection.REPOS, SettingsSection.AVAILABLE, SettingsSection.MANUAL_INSTALL -> ExtensionSettingsScreen(section)

        // why: the Devices category keeps its state in a ViewModel, so SettingsScreen's CategoryContent draws it and its sections never come through here
        SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION -> error("$section is drawn by SettingsScreen")

        SettingsSection.APP_LOCK, SettingsSection.SEARCH_PRIVACY, SettingsSection.NETWORK, SettingsSection.WIREGUARD -> PrivacySettings(library, shown ?: section, section)

        SettingsSection.ABOUT -> AboutSettings(shown)
    }
}
