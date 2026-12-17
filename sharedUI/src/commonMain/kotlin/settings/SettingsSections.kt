package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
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
internal fun SectionsPage(model: SettingsModel, category: SettingsCategory, section: SettingsSection?) {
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
                sections.filter { it.page == null }.forEach { SectionContent(model, it, null) }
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

            page == InPlace.REMOVED_DOWNLOADS -> RemovedPage(model, back)

            page.substringBefore(':') == InPlace.HISTORY_SOURCES -> HistorySourcesPage(
                model,
                page.substringAfter(':', "").ifEmpty { null },
                { id -> open.value = InPlace.HISTORY_SOURCES + id?.let { ":$it" }.orEmpty() },
                back,
            )

            else -> SettingsSection.entries.firstOrNull { it.name == page }?.let { s ->
                SubPage(stringResource(s.title), back) { SectionContent(model, s, s) }
            }
        }
    }
}

/** The rows of [section] as its category's page draws them: under its header when [shown] is null, alone when it is [shown]. */
@Composable
internal fun SectionContent(model: SettingsModel, section: SettingsSection, shown: SettingsSection?) {
    when (section) {
        SettingsSection.QUALITY -> PlaybackSection(model, shown)

        SettingsSection.AUDIO -> AudioLanguageSection(model, shown)

        SettingsSection.CAPTIONS -> CaptionsLanguageSection(model, shown)

        SettingsSection.GESTURES -> GesturesSection(model, shown)

        SettingsSection.LINKS -> LinksSection(model, shown)

        SettingsSection.SPONSORBLOCK -> SponsorBlockSection(model, shown)

        SettingsSection.DEARROW -> DeArrowSection(model, shown)

        SettingsSection.RYD -> RydSection(model, shown)

        SettingsSection.ANISKIP -> AniSkipSettings(model, shown)

        SettingsSection.SUBSCRIPTIONS -> SubscriptionsSection(model, shown)

        SettingsSection.FEED -> FeedSection(model, shown)

        SettingsSection.NOTIFICATIONS -> NotificationsSection(model, shown)

        SettingsSection.UPDATES_SMART -> SmartUpdatesSection(model, shown)

        SettingsSection.AUTOLOAD -> AutoloadSection(model, shown)

        SettingsSection.HISTORY -> HistorySection(model, shown)

        SettingsSection.TRACKERS -> TrackersSection(model, shown)

        SettingsSection.RATING -> RatingSection(model, shown)

        SettingsSection.READING -> ReadingLanguagesSection(model, shown)

        SettingsSection.TITLES -> TitlesLanguageSection(model, shown)

        SettingsSection.DISTRACTIONS -> DistractionsSettings(model, shown)

        SettingsSection.ARCHIVE -> ArchiveSection(model, shown)

        SettingsSection.MANUAL -> ManualDownloadsSection(model, shown)

        SettingsSection.CHAPTERS -> DownloadChaptersSection(model, shown)

        SettingsSection.LOCATION -> DownloadLocationSection(model, shown)

        SettingsSection.IMAGES -> ImagesSection(model, shown)

        SettingsSection.METERED -> MeteredSection(model, shown)

        SettingsSection.BACKUP -> BackupSection(model, shown)

        SettingsSection.THEME -> ThemeSection(model, shown)

        SettingsSection.LAYOUT -> LayoutSection(model, shown)

        SettingsSection.LANGUAGE -> AppLanguageSection(model, shown)

        SettingsSection.ACCESSIBILITY -> AccessibilitySettings(model, shown)

        SettingsSection.SHORTCUTS -> ShortcutsSettings(model, shown)

        // why: these categories share state across their sections and draw themselves (CategoryContent)
        SettingsSection.READER_READING, SettingsSection.READER_LAYOUT, SettingsSection.READER_DISPLAY, SettingsSection.READER_BOOKS -> ReaderDefaultsSettings(model, shown ?: section)

        SettingsSection.SEARCH_KEYS, SettingsSection.INSTALLED, SettingsSection.SOURCE_ORDER, SettingsSection.REPOS, SettingsSection.AVAILABLE, SettingsSection.MANUAL_INSTALL -> ExtensionSettingsScreen(section)

        // why: the Devices category keeps its state in a ViewModel and Privacy takes App's lock, so SettingsScreen's CategoryContent draws both and their sections never come through here
        SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION,
        SettingsSection.APP_LOCK, SettingsSection.SEARCH_PRIVACY, SettingsSection.NETWORK, SettingsSection.WIREGUARD,
        -> error("$section is drawn by SettingsScreen")

        SettingsSection.ABOUT -> AboutSettings(shown)
    }
}
