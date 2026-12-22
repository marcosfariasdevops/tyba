package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_off
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.net_on
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import org.jetbrains.compose.resources.stringResource

/** The pages a section opens in place of its category's page (docs/ui.md), besides the sections that are pages of their own. */
object InPlace {
    /** History › Per source: the list; `history:<source>` is one source's page. */
    const val HISTORY_SOURCES = "history"

    /** Archive › Removed from archive. */
    const val REMOVED_DOWNLOADS = "removed"
}

/**
 * The page open in place of the category's page: a section's name (a section with a [SettingsSection.page]) or one of [InPlace]; null for the category's page.
 * why: a string, so the open page survives a configuration change, and one holder for the category, so any page replaces the whole of it.
 */
val LocalOpenPage = staticCompositionLocalOf<MutableState<String?>> { mutableStateOf(null) }

/**
 * A category drawn as its sections (docs/ui.md): the inline ones under their headers, then a tile for each that is a page of its own. [section] is the one a link or a
 * search hit opened. The Devices category's inline sections are one page of the devices feature, which draws the tiles after them.
 */
@Composable
fun SectionsPage(model: SettingsModel, category: SettingsCategory, section: SettingsSection?, slots: SettingsSlots) {
    val desktop = LocalDesktop.current
    val open = rememberSaveable(section) { mutableStateOf(section?.takeIf { it.page != null }?.name) }
    val back = { open.value = null }
    // why: picking a search hit in the category that shows keeps [section] unchanged when it was the last one opened, so the saveable above does not reset; the new target opens its page, or closes the one over it
    val target = LocalSettingFocus.current.target
    DisposableEffect(target) {
        target?.section?.takeIf { it.category == category }?.let { s -> open.value = s.name.takeIf { s.page != null } }
        onDispose {}
    }
    KeepCategoryPlace(open.value != null)
    CompositionLocalProvider(LocalOpenPage provides open) {
        val page = open.value
        when {
            page == null -> {
                val tiles: @Composable () -> Unit = { PageTiles(model, category) { open.value = it.name } }
                if (category == SettingsCategory.DEVICES) {
                    // why: a device's own page takes the place of the whole category, so the devices feature decides whether the tiles show
                    slots.devices(tiles)
                } else {
                    category.sections.filter { it.page == null && (desktop || !it.desktopOnly) }.forEach { SectionContent(model, it, null, slots) }
                    tiles()
                }
            }

            page == InPlace.REMOVED_DOWNLOADS -> RemovedPage(model, back)

            page.substringBefore(':') == InPlace.HISTORY_SOURCES -> slots.historySourcesPage(
                model,
                page.substringAfter(':', "").ifEmpty { null },
                { id -> open.value = InPlace.HISTORY_SOURCES + id?.let { ":$it" }.orEmpty() },
                back,
            )

            else -> SettingsSection.of(page)?.let { s ->
                SubPage(stringResource(s.title), back) { SectionContent(model, s, s, slots) }
            }
        }
    }
}

/**
 * Starts a page at its top when [pageOpen] turns true and gives the category's page its place back when it closes.
 * why: both are drawn in the one scrolling column of the category, and the tiles that open a page sit at the category's end
 */
@Composable
private fun KeepCategoryPlace(pageOpen: Boolean) {
    val scroll = LocalPageScroll.current ?: return
    val focus = LocalSettingFocus.current
    var place by rememberSaveable { mutableIntStateOf(0) }
    var wasOpen by rememberSaveable { mutableStateOf(pageOpen) }
    // why: read before the page is measured, as a page shorter than the category pulls the scroll up
    DisposableEffect(pageOpen) {
        if (pageOpen && !wasOpen) place = scroll.value
        onDispose {}
    }
    LaunchedEffect(pageOpen) {
        if (pageOpen == wasOpen) return@LaunchedEffect
        wasOpen = pageOpen
        if (pageOpen) {
            scroll.scrollTo(0)
        } else if (focus.target == null) {
            // why: the category's page is measured in this frame, and the scroll cannot go past what was measured
            withFrameNanos {}
            scroll.scrollTo(place)
        }
    }
}

/** The tiles of [category]'s sections that are pages of their own, under its [SettingsCategory.pagesTitle]. */
@Composable
private fun PageTiles(model: SettingsModel, category: SettingsCategory, onOpen: (SettingsSection) -> Unit) {
    val desktop = LocalDesktop.current
    val pages = category.sections.filter { desktop || !it.desktopOnly }.mapNotNull { s -> s.page?.let { s to it } }
    if (pages.isEmpty()) return
    category.pagesTitle?.let { SectionHeader(stringResource(it), GroupInset + Spacing.gutter) }
    SettingsGroup {
        pages.forEach { (section, page) -> NavRow(stringResource(section.title), page.hint?.let { stringResource(it) } ?: pageState(model, section), page.icon) { onOpen(section) } }
    }
}

/** What the tile of a page with no hint of its own says: WireGuard's, whether the tunnel is on. */
@Composable
private fun pageState(model: SettingsModel, section: SettingsSection): String? = when (section) {
    SettingsSection.WIREGUARD -> stringResource(if (rememberPref(model.prefs, TunnelOnPref).value) SettingsRes.string.net_on else SettingsRes.string.net_off)
    else -> null
}

/**
 * The rows of [section] as its category's page draws them: under its header when [shown] is null, alone when it is [shown]. [slots] draws
 * the sections that are other features'.
 */
@Composable
fun SectionContent(model: SettingsModel, section: SettingsSection, shown: SettingsSection?, slots: SettingsSlots) {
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

        SettingsSection.SUBSCRIPTIONS -> SubscriptionsSection(model, shown, slots)

        SettingsSection.TRANSFER -> TransferSection(model, shown, slots)

        SettingsSection.FEED -> FeedSection(model, shown)

        SettingsSection.LIBRARY -> LibraryDefaultsSection(model, shown)

        SettingsSection.TRACKING -> TrackingDefaultsSection(model, shown)

        SettingsSection.NOTIFICATIONS -> slots.notifications(model, shown)

        SettingsSection.UPDATES_SMART -> slots.smartUpdates(model, shown)

        SettingsSection.AUTOLOAD -> slots.autoload(model, shown)

        SettingsSection.HISTORY -> HistorySection(model, shown, slots)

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

        SettingsSection.BACKUP -> BackupSection(model, shown, slots)

        SettingsSection.THEME -> ThemeSection(model, shown)

        SettingsSection.LAYOUT -> LayoutSection(model, shown)

        SettingsSection.SCREEN_LAYOUTS -> ScreenLayoutsSection(model, shown)

        SettingsSection.LANGUAGE -> AppLanguageSection(model, shown)

        SettingsSection.ACCESSIBILITY -> AccessibilitySettings(model, shown)

        SettingsSection.SHORTCUTS -> ShortcutsSettings(model, shown)

        // why: these categories share state across their sections and draw themselves (CategoryContent)
        SettingsSection.READER_READING, SettingsSection.READER_LAYOUT, SettingsSection.READER_DISPLAY, SettingsSection.READER_BOOKS -> slots.readerDefaults(model, shown ?: section)

        SettingsSection.SEARCH_KEYS, SettingsSection.INSTALLED, SettingsSection.SOURCE_ORDER, SettingsSection.REPOS, SettingsSection.AVAILABLE, SettingsSection.MANUAL_INSTALL -> slots.sources(section)

        // why: these are one page of the devices feature (SectionsPage), so they never come through here one by one
        SettingsSection.THIS_DEVICE, SettingsSection.PAIRED_DEVICES, SettingsSection.SYNC_DATA, SettingsSection.CONNECTION -> error("$section is drawn with its whole category")

        SettingsSection.APP_LOCK -> AppLockSection(model, shown, slots)

        SettingsSection.SEARCH_PRIVACY -> SearchPrivacySection(model, shown)

        SettingsSection.NETWORK -> NetworkSection(model, shown)

        SettingsSection.WIREGUARD -> WireGuardRows(model)

        SettingsSection.ABOUT -> AboutSettings(shown, slots.readAbout)
    }
}
