package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lan
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_section_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.aniskip_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.aniskip_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_images
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_layout
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_theme
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_backup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_section_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.datasaver_metered
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_connection
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_data
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_paired
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_this
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_chapters
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_location
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_section_archive
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_section_manual
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_available_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_installed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_manual_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_repos_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.first_steps_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.health_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_reading_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_titles_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.links_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_wireguard_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_audio_language
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.privacy_search_section
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_section_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_display
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_layout
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ryd_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ryd_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_keys_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_about_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_backup_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_appearance
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_appearance_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_devices
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_downloads
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_downloads_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_integrations
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_integrations_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_library
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_library_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_network_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_notifications
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_notifications_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_playback_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_privacy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_privacy_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_reading_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_sources_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_devices_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_group_app
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_group_content
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_group_data
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_group_experience
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_pages_backup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_pages_integrations
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_screen_layouts_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_library
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_rating
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_screen_layouts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_telegram
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_trackers
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_transfer
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_video_audio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shortcuts_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_transfer_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_order_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sponsorblock_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sponsorblock_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_section_refresh
import org.jetbrains.compose.resources.StringResource

/** The groups of the category list, each under its [title] (docs/ui.md): the experience of the app, content, the data and the connections, then safety and the app itself. */
enum class CategoryGroup(val title: StringResource) {
    APP(CoreRes.string.settings_group_experience),
    CONTENT(CoreRes.string.settings_group_content),
    DATA(CoreRes.string.settings_group_data),
    SAFETY(CoreRes.string.settings_group_app),
}

// why: docs/ui.md, one category per thing the user wants to do; entries keep list order, so the overview and the side list match. [pagesTitle] heads the tiles of the sections that are pages of their own
enum class SettingsCategory(val icon: ImageVector, val title: StringResource, val hint: StringResource, val group: CategoryGroup, val pagesTitle: StringResource? = null) {
    APPEARANCE(Icons.Outlined.DarkMode, CoreRes.string.settings_cat_appearance, CoreRes.string.settings_cat_appearance_hint, CategoryGroup.APP),
    PLAYBACK(Icons.Outlined.PlayArrow, CoreRes.string.playback_title, CoreRes.string.settings_cat_playback_hint, CategoryGroup.APP),
    READING(Icons.AutoMirrored.Outlined.MenuBook, CoreRes.string.settings_cat_reading, CoreRes.string.settings_cat_reading_hint, CategoryGroup.APP),
    LIBRARY(Icons.Outlined.Home, CoreRes.string.settings_cat_library, CoreRes.string.settings_cat_library_hint, CategoryGroup.CONTENT),
    CONTENT(Icons.Outlined.VisibilityOff, CoreRes.string.settings_cat_content, CoreRes.string.settings_cat_content_hint, CategoryGroup.CONTENT),
    NOTIFICATIONS(Icons.Outlined.Notifications, CoreRes.string.settings_cat_notifications, CoreRes.string.settings_cat_notifications_hint, CategoryGroup.CONTENT),
    SOURCES(PuzzleIcon, CoreRes.string.settings_cat_sources, CoreRes.string.settings_cat_sources_hint, CategoryGroup.CONTENT),
    INTEGRATIONS(Icons.Outlined.Sync, CoreRes.string.settings_cat_integrations, CoreRes.string.settings_cat_integrations_hint, CategoryGroup.CONTENT, CoreRes.string.settings_pages_integrations),
    AI(Icons.Outlined.Memory, CoreRes.string.ai_section, CoreRes.string.ai_section_hint, CategoryGroup.CONTENT),
    DOWNLOADS(Icons.Outlined.Download, CoreRes.string.settings_cat_downloads, CoreRes.string.settings_cat_downloads_hint, CategoryGroup.DATA),
    DEVICES(Icons.Outlined.Devices, CoreRes.string.settings_cat_devices, CoreRes.string.settings_devices_hint, CategoryGroup.DATA, CoreRes.string.settings_pages_backup),
    NETWORK(Icons.Outlined.Lan, CoreRes.string.net_section, CoreRes.string.settings_cat_network_hint, CategoryGroup.DATA),
    PRIVACY(Icons.Outlined.Lock, CoreRes.string.settings_cat_privacy, CoreRes.string.settings_cat_privacy_hint, CategoryGroup.SAFETY),
    ABOUT(Icons.Outlined.Info, CoreRes.string.settings_cat_about, CoreRes.string.settings_about_hint, CategoryGroup.SAFETY),
    ;

    val sections: List<SettingsSection> get() = SettingsSection.entries.filter { it.category == this }
}

/**
 * What makes a section a page of its own: the [hint] of the tile on its category's page that opens it (docs/ui.md); no [hint] where the tile says the page's state instead.
 * With [amongRows] the tile is one of another section's rows, which draws it; the others share a group at the end of the category's page.
 */
class SectionPage(val hint: StringResource?, val amongRows: Boolean = false)

/**
 * A run of rows under a header on its category's page, or with a [page] a tile there that opens it in place. A [desktopOnly] section is neither drawn nor searched on Android.
 * why: the open section is saved by its name (App), so a section keeps its name when it moves to another category, and one that goes away leaves its name to another in [of].
 */
enum class SettingsSection(val category: SettingsCategory, val title: StringResource, val page: SectionPage? = null, val desktopOnly: Boolean = false) {
    THEME(SettingsCategory.APPEARANCE, CoreRes.string.appearance_theme),
    LAYOUT(SettingsCategory.APPEARANCE, CoreRes.string.appearance_layout),
    ACCESSIBILITY(SettingsCategory.APPEARANCE, CoreRes.string.a11y_title),
    SCREEN_LAYOUTS(SettingsCategory.APPEARANCE, CoreRes.string.settings_section_screen_layouts, SectionPage(CoreRes.string.settings_screen_layouts_hint, amongRows = true)),
    SHORTCUTS(SettingsCategory.APPEARANCE, CoreRes.string.shortcuts_title, SectionPage(CoreRes.string.settings_shortcuts_hint, amongRows = true), desktopOnly = true),
    QUALITY(SettingsCategory.PLAYBACK, CoreRes.string.settings_section_video_audio),
    AUDIO(SettingsCategory.PLAYBACK, CoreRes.string.player_audio_language),
    CAPTIONS(SettingsCategory.PLAYBACK, CoreRes.string.player_subtitles),
    GESTURES(SettingsCategory.PLAYBACK, CoreRes.string.gestures_title),
    LINKS(SettingsCategory.PLAYBACK, CoreRes.string.links_title),
    READER_READING(SettingsCategory.READING, CoreRes.string.reader_tab_reading),
    READER_LAYOUT(SettingsCategory.READING, CoreRes.string.reader_tab_layout),
    READER_DISPLAY(SettingsCategory.READING, CoreRes.string.reader_tab_display),
    READER_BOOKS(SettingsCategory.READING, CoreRes.string.reader_section_books),
    FEED(SettingsCategory.LIBRARY, CoreRes.string.nav_feed),
    LIBRARY(SettingsCategory.LIBRARY, CoreRes.string.settings_section_library),
    SUBSCRIPTIONS(SettingsCategory.LIBRARY, CoreRes.string.data_section_subscriptions),
    TRACKING(SettingsCategory.LIBRARY, CoreRes.string.tracking_title),
    HISTORY(SettingsCategory.LIBRARY, CoreRes.string.history_title),
    RATING(SettingsCategory.CONTENT, CoreRes.string.settings_section_rating),
    READING(SettingsCategory.CONTENT, CoreRes.string.lang_reading_section),
    TITLES(SettingsCategory.CONTENT, CoreRes.string.lang_titles_section),
    DISTRACTIONS(SettingsCategory.CONTENT, CoreRes.string.settings_section_hide),
    NOTIFICATIONS(SettingsCategory.NOTIFICATIONS, CoreRes.string.notify_section),
    UPDATES_SMART(SettingsCategory.NOTIFICATIONS, CoreRes.string.updates_section_refresh),
    AUTOLOAD(SettingsCategory.NOTIFICATIONS, CoreRes.string.autoload_title),

    // why: the first section of a category is the page that opens with it, so the entry page (the search trigger) comes first and each sub-page after it
    SEARCH_KEYS(SettingsCategory.SOURCES, CoreRes.string.search_keys_title),
    HEALTH(SettingsCategory.SOURCES, CoreRes.string.health_title),
    INSTALLED(SettingsCategory.SOURCES, CoreRes.string.ext_installed_title),
    SOURCE_ORDER(SettingsCategory.SOURCES, CoreRes.string.source_order_title),
    REPOS(SettingsCategory.SOURCES, CoreRes.string.ext_repos_title),
    AVAILABLE(SettingsCategory.SOURCES, CoreRes.string.ext_available_title),
    MANUAL_INSTALL(SettingsCategory.SOURCES, CoreRes.string.ext_manual_section),
    TRACKERS(SettingsCategory.INTEGRATIONS, CoreRes.string.settings_section_trackers),
    TELEGRAM(SettingsCategory.INTEGRATIONS, CoreRes.string.settings_section_telegram),
    SPONSORBLOCK(SettingsCategory.INTEGRATIONS, CoreRes.string.sponsorblock_title, SectionPage(CoreRes.string.sponsorblock_enable_hint)),
    DEARROW(SettingsCategory.INTEGRATIONS, CoreRes.string.dearrow_title, SectionPage(CoreRes.string.dearrow_enable_hint)),
    RYD(SettingsCategory.INTEGRATIONS, CoreRes.string.ryd_title, SectionPage(CoreRes.string.ryd_enable_hint)),
    ANISKIP(SettingsCategory.INTEGRATIONS, CoreRes.string.aniskip_title, SectionPage(CoreRes.string.aniskip_enable_hint)),
    AI(SettingsCategory.AI, CoreRes.string.ai_section),
    ARCHIVE(SettingsCategory.DOWNLOADS, CoreRes.string.downloads_section_archive),
    MANUAL(SettingsCategory.DOWNLOADS, CoreRes.string.downloads_section_manual),
    DOWNLOAD_SUBTITLES(SettingsCategory.DOWNLOADS, CoreRes.string.player_subtitles),
    CHAPTERS(SettingsCategory.DOWNLOADS, CoreRes.string.dlset_chapters),
    LOCATION(SettingsCategory.DOWNLOADS, CoreRes.string.dlset_location),
    IMAGES(SettingsCategory.DOWNLOADS, CoreRes.string.appearance_images),
    METERED(SettingsCategory.DOWNLOADS, CoreRes.string.datasaver_metered),
    TORRENTS(SettingsCategory.DOWNLOADS, CoreRes.string.torrents_title, SectionPage(hint = null)),
    THIS_DEVICE(SettingsCategory.DEVICES, CoreRes.string.devices_section_this),
    PAIRED_DEVICES(SettingsCategory.DEVICES, CoreRes.string.devices_section_paired),
    SYNC_DATA(SettingsCategory.DEVICES, CoreRes.string.devices_section_data),
    CONNECTION(SettingsCategory.DEVICES, CoreRes.string.devices_section_connection),
    BACKUP(SettingsCategory.DEVICES, CoreRes.string.data_section_backup, SectionPage(CoreRes.string.settings_backup_hint)),
    TRANSFER(SettingsCategory.DEVICES, CoreRes.string.settings_section_transfer, SectionPage(CoreRes.string.settings_transfer_hint)),
    NETWORK(SettingsCategory.NETWORK, CoreRes.string.net_section),
    WIREGUARD(SettingsCategory.NETWORK, CoreRes.string.net_wireguard_title, SectionPage(hint = null)),
    APP_LOCK(SettingsCategory.PRIVACY, CoreRes.string.lock_section),
    SEARCH_PRIVACY(SettingsCategory.PRIVACY, CoreRes.string.privacy_search_section),
    FIRST_STEPS(SettingsCategory.ABOUT, CoreRes.string.first_steps_title),
    ABOUT(SettingsCategory.ABOUT, CoreRes.string.about_title),
    ;

    /** Whether the section is named beside its category: a page, or a run of rows that shares the category's page with others. The only run of a category would repeat its title. */
    val named: Boolean get() = page != null || category.pagesTitle != null || category.sections.count { it.page == null } > 1

    companion object {
        // why: a place saved by an earlier version can hold a section that has since joined another one
        private val former = mapOf("LANGUAGE" to ACCESSIBILITY, "COMMENTS" to QUALITY, "INSTANCES" to INSTALLED, "SYNC_STATUS" to PAIRED_DEVICES, "UPDATES_SOURCES" to UPDATES_SMART)

        /** The section saved as [name], under its present name or a former one; null when no version had it. */
        fun of(name: String): SettingsSection? = entries.firstOrNull { it.name == name } ?: former[name]
    }
}
