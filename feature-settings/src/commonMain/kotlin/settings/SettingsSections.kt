package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalDesktop
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalPageScroll
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalSettingFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.NavRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsCategory
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SubPage
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TranslationFocus
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import org.jetbrains.compose.resources.stringResource

/** The pages a section opens in place of its category's page (docs/ui.md), besides the sections that are pages of their own. */
object InPlace {
    /** Artificial intelligence's own pages: this prefix, then the page's name. */
    const val AI = "translation-"

    /** After an [AI] page's name when a search hit on one of its rows opened it, so Back returns to the results. */
    const val AI_HIT = "-hit"

    /** History › Per source: the list; `history:<source>` is one source's page. */
    const val HISTORY_SOURCES = "history"

    /** [HISTORY_SOURCES] opened by a search hit on one of its rows, so Back returns to the results. */
    const val HISTORY_SOURCES_HIT = "history-hit"

    /** Archive › Removed from archive. */
    const val REMOVED_DOWNLOADS = "removed"
}

/**
 * The [InPlace] page open over the category's page; null when none is. A section that is a page of its own (a [SettingsSection.page]) is not held here: it is open while it is the section Settings shows.
 * why: a string, so the open page survives a configuration change, and one holder for the category, so any page replaces the whole of it.
 */
val LocalOpenPage = staticCompositionLocalOf<MutableState<String?>> { mutableStateOf(null) }

/** Whether a link to the section lands on its header: a page of its own starts at its top, and so does the first section of a category. */
internal val SettingsSection.landsOnHeader: Boolean get() = page == null && this != category.sections.first()

/**
 * A category drawn as its sections (docs/ui.md): the inline ones under their headers, then a tile for each that is a page of its own. [section] is the one a link, a
 * search hit or a tile opened, and the only record of the page that is open, so a link always wins over the page left open; Back from it returns to the category's first
 * section through [onSection], or to the results of the search that opened it. The Devices category's inline sections are one page of the devices feature, which draws the tiles after them.
 */
@Composable
fun SectionsPage(model: SettingsModel, category: SettingsCategory, section: SettingsSection?, slots: SettingsSlots, onSection: (SettingsSection) -> Unit) {
    val desktop = LocalDesktop.current
    val shownPage = section?.takeIf { it.page != null }
    // why: keyed by the section, so a page saved under one section does not come back over another that a link opened while Settings was away
    val open = key(section) { rememberSaveable { mutableStateOf<String?>(null) } }
    // why: a search hit in the section that already shows leaves [section] unchanged, so the hit itself closes the page over its row
    val focus = LocalSettingFocus.current
    val target = focus.target
    DisposableEffect(target) {
        if (target != null) open.value = null
        onDispose {}
    }
    val nav = LocalShell.current.nav
    val translation = nav.translationFocus
    // why: a link to one translation or to the provider opens that page over the section's own
    DisposableEffect(translation) {
        if (translation != null && section == SettingsSection.AI) {
            open.value = InPlace.AI + (if (translation is TranslationFocus.History) AiPage.HISTORY else AiPage.PROVIDER).name
            // why: the history takes the entry itself
            if (translation is TranslationFocus.Provider) nav.translationFocus = null
        }
        onDispose {}
    }
    KeepCategoryPlace(section, shownPage?.name ?: open.value)
    // why: a page that opens its own pages in place keeps its own place under them
    KeepCategoryPlace(section, open.value.takeIf { shownPage != null })
    CompositionLocalProvider(LocalOpenPage provides open) {
        val back = { open.value = null }
        val page = open.value
        when {
            page != null && page.startsWith(InPlace.AI) -> TranslationPage(model, page, back)

            shownPage != null -> SubPage(stringResource(shownPage.title), { if (!focus.toResults()) onSection(category.sections.first()) }) { SectionContent(model, shownPage, shownPage, slots, onSection) }

            page == null -> {
                val tiles: @Composable () -> Unit = { PageTiles(model, category, onSection) }
                if (category == SettingsCategory.DEVICES) {
                    // why: a device's own page takes the place of the whole category, so the devices feature decides whether the tiles show
                    slots.devices(tiles)
                } else {
                    category.sections.filter { it.page == null && (desktop || !it.desktopOnly) }.forEach { SectionContent(model, it, null, slots, onSection) }
                    tiles()
                }
            }

            page == InPlace.REMOVED_DOWNLOADS -> RemovedPage(model, back)

            else -> slots.historySourcesPage(
                model,
                page.substringAfter(':', "").ifEmpty { null },
                { id -> open.value = page.substringBefore(':') + id?.let { ":$it" }.orEmpty() },
                {
                    back()
                    if (page.substringBefore(':') == InPlace.HISTORY_SOURCES_HIT) focus.toResults()
                },
            )
        }
    }
}

/**
 * Starts a [page] at its top when it opens, also over another one, and gives the category's page its place back when it closes (null), unless a link to the header of [section] closed it.
 * why: both are drawn in the one scrolling column of the category, and the tiles that open a page sit at the category's end
 */
@Composable
private fun KeepCategoryPlace(section: SettingsSection?, page: String?) {
    val scroll = LocalPageScroll.current ?: return
    val focus = LocalSettingFocus.current
    var place by rememberSaveable { mutableIntStateOf(0) }
    var last by rememberSaveable { mutableStateOf(page) }
    // why: the section when the page last opened or closed: Back from an [InPlace] page keeps it, a link changes it
    var under by rememberSaveable { mutableStateOf(section?.name) }
    // why: read before the page is measured, as a page shorter than the category pulls the scroll up
    DisposableEffect(page) {
        if (page != null && last == null) place = scroll.value
        onDispose {}
    }
    LaunchedEffect(page) {
        if (page == last) return@LaunchedEffect
        val linked = section != null && section.landsOnHeader && section.name != under
        last = page
        under = section?.name
        if (page != null) {
            scroll.scrollTo(0)
        } else if (focus.target == null && !linked) {
            // why: the category's page is measured in this frame, and the scroll cannot go past what was measured
            withFrameNanos {}
            scroll.scrollTo(place)
        }
    }
}

/** The tiles of [category]'s sections that are pages of their own and no other section's rows, under its [SettingsCategory.pagesTitle]. */
@Composable
private fun PageTiles(model: SettingsModel, category: SettingsCategory, onOpen: (SettingsSection) -> Unit) {
    val desktop = LocalDesktop.current
    val pages = category.sections.filter { it.page?.amongRows == false && (desktop || !it.desktopOnly) }
    if (pages.isEmpty()) return
    category.pagesTitle?.let { SectionHeader(stringResource(it), GroupInset) }
    SettingsGroup { pages.forEach { SectionPageRow(model, it, onOpen) } }
}

/** The tile of [section], a page of its own, which opens it through [onOpen]. */
@Composable
internal fun SectionPageRow(model: SettingsModel, section: SettingsSection, onOpen: (SettingsSection) -> Unit) = NavRow(stringResource(section.title), section.page?.hint?.let { stringResource(it) } ?: pageState(model, section)) { onOpen(section) }

/** What the tile of a page with no hint of its own says: whether the tunnel or torrents are on. */
@Composable
private fun pageState(model: SettingsModel, section: SettingsSection): String? = when (section) {
    SettingsSection.WIREGUARD -> stringResource(if (rememberPref(model.prefs, TunnelOnPref).value) SettingsRes.string.net_on else SettingsRes.string.net_off)
    SettingsSection.TORRENTS -> stringResource(if (rememberPref(model.prefs, TorrentsOnPref).value) SettingsRes.string.net_on else SettingsRes.string.net_off)
    else -> null
}

/**
 * The rows of [section] as its category's page draws them: under its header when [shown] is null, alone when it is [shown]. [slots] draws
 * the sections that are other features', and [onSection] opens the page of another section that has its tile among the rows.
 */
@Composable
fun SectionContent(model: SettingsModel, section: SettingsSection, shown: SettingsSection?, slots: SettingsSlots, onSection: (SettingsSection) -> Unit = {}) {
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

        SettingsSection.TELEGRAM -> TelegramSection(model, shown)

        SettingsSection.RATING -> RatingSection(model, shown)

        SettingsSection.READING -> ReadingLanguagesSection(model, shown)

        SettingsSection.TITLES -> TitlesLanguageSection(model, shown, onSection)

        SettingsSection.AI -> AiSection(model)

        SettingsSection.DISTRACTIONS -> DistractionsSettings(model, shown)

        SettingsSection.ARCHIVE -> ArchiveSection(model, shown)

        SettingsSection.MANUAL -> ManualDownloadsSection(model, shown)

        SettingsSection.CHAPTERS -> DownloadChaptersSection(model, shown)

        SettingsSection.LOCATION -> DownloadLocationSection(model, shown)

        SettingsSection.IMAGES -> ImagesSection(model, shown)

        SettingsSection.METERED -> MeteredSection(model, shown)

        SettingsSection.TORRENTS -> TorrentRows(model)

        SettingsSection.BACKUP -> BackupSection(model, shown, slots)

        SettingsSection.THEME -> ThemeSection(model, shown)

        SettingsSection.LAYOUT -> LayoutSection(model, shown, onSection)

        SettingsSection.SCREEN_LAYOUTS -> ScreenLayoutsSection(model, shown)

        SettingsSection.ACCESSIBILITY -> AccessibilitySettings(model, shown, onSection)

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

        SettingsSection.ABOUT -> AboutSettings(shown, slots.readAbout, model.ioDispatcher)
    }
}
