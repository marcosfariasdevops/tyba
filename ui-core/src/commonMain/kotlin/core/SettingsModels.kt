package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FilterAlt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_title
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_title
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_appearance
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_appearance_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_content_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_data
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_data_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_devices
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_library
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_library_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_privacy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_privacy_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_reading_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_sources
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_sources_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_watching
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_cat_watching_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_devices_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_pages_integrations
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_app_language
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_hide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_rating
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shortcuts_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_order_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sponsorblock_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sponsorblock_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_section_smart
import org.jetbrains.compose.resources.StringResource

/** The rounded groups the categories sit in, on the phone overview and in the wide side list; docs/ui.md: they have no titles, each category names its intent. */
enum class CategoryGroup { CONTENT, DATA, APP, ABOUT }

// why: docs/ui.md, one category per thing the user wants to do; entries keep list order, so the overview and the side list match. [pagesTitle] heads the tiles of the sections that are pages of their own
enum class SettingsCategory(val icon: ImageVector, val title: StringResource, val hint: StringResource, val group: CategoryGroup, val pagesTitle: StringResource? = null) {
    WATCHING(Icons.Default.PlayCircle, CoreRes.string.settings_cat_watching, CoreRes.string.settings_cat_watching_hint, CategoryGroup.CONTENT, CoreRes.string.settings_pages_integrations),
    READING(Icons.AutoMirrored.Filled.MenuBook, CoreRes.string.settings_cat_reading, CoreRes.string.settings_cat_reading_hint, CategoryGroup.CONTENT),
    LIBRARY(Icons.Default.VideoLibrary, CoreRes.string.settings_cat_library, CoreRes.string.settings_cat_library_hint, CategoryGroup.CONTENT),
    CONTENT(Icons.Default.FilterAlt, CoreRes.string.settings_cat_content, CoreRes.string.settings_cat_content_hint, CategoryGroup.CONTENT),
    DATA(Icons.Default.Download, CoreRes.string.settings_cat_data, CoreRes.string.settings_cat_data_hint, CategoryGroup.DATA),
    SOURCES(Icons.Default.Extension, CoreRes.string.settings_cat_sources, CoreRes.string.settings_cat_sources_hint, CategoryGroup.DATA),
    DEVICES(Icons.Default.Devices, CoreRes.string.settings_cat_devices, CoreRes.string.settings_devices_hint, CategoryGroup.DATA),
    PRIVACY(Icons.Default.Lock, CoreRes.string.settings_cat_privacy, CoreRes.string.settings_cat_privacy_hint, CategoryGroup.APP),
    APPEARANCE(Icons.Default.Palette, CoreRes.string.settings_cat_appearance, CoreRes.string.settings_cat_appearance_hint, CategoryGroup.APP),
    ABOUT(Icons.Default.Info, CoreRes.string.about_title, CoreRes.string.settings_about_hint, CategoryGroup.ABOUT),
    ;

    val sections: List<SettingsSection> get() = SettingsSection.entries.filter { it.category == this }
}

/** What makes a section a page of its own: the [icon] and [hint] of the tile on its category's page that opens it (docs/ui.md). */
class SectionPage(val icon: ImageVector, val hint: StringResource)

/**
 * A run of rows under a header on its category's page, or with a [page] a tile there that opens it in place. A [desktopOnly] section is neither drawn nor searched on Android.
 * why: the open section is saved by its name (App), so a section keeps its name when it moves to another category.
 */
enum class SettingsSection(val category: SettingsCategory, val title: StringResource, val page: SectionPage? = null, val desktopOnly: Boolean = false) {
    QUALITY(SettingsCategory.WATCHING, CoreRes.string.playback_title),
    AUDIO(SettingsCategory.WATCHING, CoreRes.string.player_audio_language),
    CAPTIONS(SettingsCategory.WATCHING, CoreRes.string.player_subtitles),
    GESTURES(SettingsCategory.WATCHING, CoreRes.string.gestures_title),
    LINKS(SettingsCategory.WATCHING, CoreRes.string.links_title),
    SPONSORBLOCK(SettingsCategory.WATCHING, CoreRes.string.sponsorblock_title, SectionPage(Icons.Default.FastForward, CoreRes.string.sponsorblock_enable_hint)),
    DEARROW(SettingsCategory.WATCHING, CoreRes.string.dearrow_title, SectionPage(Icons.Default.AutoFixHigh, CoreRes.string.dearrow_enable_hint)),
    RYD(SettingsCategory.WATCHING, CoreRes.string.ryd_title, SectionPage(Icons.Default.ThumbDown, CoreRes.string.ryd_enable_hint)),
    ANISKIP(SettingsCategory.WATCHING, CoreRes.string.aniskip_title, SectionPage(Icons.Default.SkipNext, CoreRes.string.aniskip_enable_hint)),
    READER_READING(SettingsCategory.READING, CoreRes.string.reader_tab_reading),
    READER_LAYOUT(SettingsCategory.READING, CoreRes.string.reader_tab_layout),
    READER_DISPLAY(SettingsCategory.READING, CoreRes.string.reader_tab_display),
    READER_BOOKS(SettingsCategory.READING, CoreRes.string.reader_section_books),
    SUBSCRIPTIONS(SettingsCategory.LIBRARY, CoreRes.string.data_section_subscriptions),
    FEED(SettingsCategory.LIBRARY, CoreRes.string.nav_feed),
    NOTIFICATIONS(SettingsCategory.LIBRARY, CoreRes.string.notify_section),
    UPDATES_SMART(SettingsCategory.LIBRARY, CoreRes.string.updates_section_smart),
    AUTOLOAD(SettingsCategory.LIBRARY, CoreRes.string.autoload_title),
    HISTORY(SettingsCategory.LIBRARY, CoreRes.string.history_title),
    TRACKERS(SettingsCategory.LIBRARY, CoreRes.string.tracking_title),
    RATING(SettingsCategory.CONTENT, CoreRes.string.settings_section_rating),
    READING(SettingsCategory.CONTENT, CoreRes.string.lang_reading_section),
    TITLES(SettingsCategory.CONTENT, CoreRes.string.lang_titles_section),
    DISTRACTIONS(SettingsCategory.CONTENT, CoreRes.string.settings_section_hide),
    ARCHIVE(SettingsCategory.DATA, CoreRes.string.downloads_section_archive),
    MANUAL(SettingsCategory.DATA, CoreRes.string.downloads_section_manual),
    CHAPTERS(SettingsCategory.DATA, CoreRes.string.dlset_chapters),
    LOCATION(SettingsCategory.DATA, CoreRes.string.dlset_location),
    IMAGES(SettingsCategory.DATA, CoreRes.string.appearance_images),
    METERED(SettingsCategory.DATA, CoreRes.string.datasaver_metered),
    BACKUP(SettingsCategory.DATA, CoreRes.string.data_section_backup),

    // why: the first section of a category is the page that opens with it, so the entry page (the search trigger) comes first and each sub-page after it
    SEARCH_KEYS(SettingsCategory.SOURCES, CoreRes.string.search_keys_title),
    INSTALLED(SettingsCategory.SOURCES, CoreRes.string.ext_installed_title),
    SOURCE_ORDER(SettingsCategory.SOURCES, CoreRes.string.source_order_title),
    REPOS(SettingsCategory.SOURCES, CoreRes.string.ext_repos_title),
    AVAILABLE(SettingsCategory.SOURCES, CoreRes.string.ext_available_title),
    MANUAL_INSTALL(SettingsCategory.SOURCES, CoreRes.string.ext_manual_section),
    THIS_DEVICE(SettingsCategory.DEVICES, CoreRes.string.devices_section_this),
    PAIRED_DEVICES(SettingsCategory.DEVICES, CoreRes.string.devices_section_paired),
    SYNC_DATA(SettingsCategory.DEVICES, CoreRes.string.devices_section_data),
    CONNECTION(SettingsCategory.DEVICES, CoreRes.string.devices_section_connection),
    APP_LOCK(SettingsCategory.PRIVACY, CoreRes.string.lock_section),
    SEARCH_PRIVACY(SettingsCategory.PRIVACY, CoreRes.string.privacy_search_section),
    NETWORK(SettingsCategory.PRIVACY, CoreRes.string.net_section),
    WIREGUARD(SettingsCategory.PRIVACY, CoreRes.string.net_wireguard_title),
    THEME(SettingsCategory.APPEARANCE, CoreRes.string.appearance_theme),
    LAYOUT(SettingsCategory.APPEARANCE, CoreRes.string.appearance_layout),
    LANGUAGE(SettingsCategory.APPEARANCE, CoreRes.string.settings_section_app_language),
    ACCESSIBILITY(SettingsCategory.APPEARANCE, CoreRes.string.a11y_title),
    SHORTCUTS(SettingsCategory.APPEARANCE, CoreRes.string.shortcuts_title, SectionPage(Icons.Default.Keyboard, CoreRes.string.settings_shortcuts_hint), desktopOnly = true),
    ABOUT(SettingsCategory.ABOUT, CoreRes.string.about_title),
}
