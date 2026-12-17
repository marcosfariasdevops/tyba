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
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_layout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_theme
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_backup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_section_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_metered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_connection
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_data
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_paired
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_this
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_chapters
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_location
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_section_archive
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_section_manual
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_available_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_installed_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repos_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_reading_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_titles_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.nav_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_wireguard_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_audio_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.player_subtitles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_section
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_section_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_display
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_layout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ryd_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ryd_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_about_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_appearance
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_appearance_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_content
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_content_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_data
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_data_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_devices
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_library_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_privacy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_privacy_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_reading_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_sources
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_sources_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_watching
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_cat_watching_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_devices_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_pages_integrations
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_section_app_language
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_section_hide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_section_rating
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.settings_shortcuts_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_order_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sponsorblock_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sponsorblock_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_section_smart
import org.jetbrains.compose.resources.StringResource

/** The rounded groups the categories sit in, on the phone overview and in the wide side list; docs/ui.md: they have no titles, each category names its intent. */
internal enum class CategoryGroup { CONTENT, DATA, APP, ABOUT }

// why: docs/ui.md, one category per thing the user wants to do; entries keep list order, so the overview and the side list match. [pagesTitle] heads the tiles of the sections that are pages of their own
internal enum class SettingsCategory(val icon: ImageVector, val title: StringResource, val hint: StringResource, val group: CategoryGroup, val pagesTitle: StringResource? = null) {
    WATCHING(Icons.Default.PlayCircle, Res.string.settings_cat_watching, Res.string.settings_cat_watching_hint, CategoryGroup.CONTENT, Res.string.settings_pages_integrations),
    READING(Icons.AutoMirrored.Filled.MenuBook, Res.string.settings_cat_reading, Res.string.settings_cat_reading_hint, CategoryGroup.CONTENT),
    LIBRARY(Icons.Default.VideoLibrary, Res.string.settings_cat_library, Res.string.settings_cat_library_hint, CategoryGroup.CONTENT),
    CONTENT(Icons.Default.FilterAlt, Res.string.settings_cat_content, Res.string.settings_cat_content_hint, CategoryGroup.CONTENT),
    DATA(Icons.Default.Download, Res.string.settings_cat_data, Res.string.settings_cat_data_hint, CategoryGroup.DATA),
    SOURCES(Icons.Default.Extension, Res.string.settings_cat_sources, Res.string.settings_cat_sources_hint, CategoryGroup.DATA),
    DEVICES(Icons.Default.Devices, Res.string.settings_cat_devices, Res.string.settings_devices_hint, CategoryGroup.DATA),
    PRIVACY(Icons.Default.Lock, Res.string.settings_cat_privacy, Res.string.settings_cat_privacy_hint, CategoryGroup.APP),
    APPEARANCE(Icons.Default.Palette, Res.string.settings_cat_appearance, Res.string.settings_cat_appearance_hint, CategoryGroup.APP),
    ABOUT(Icons.Default.Info, Res.string.about_title, Res.string.settings_about_hint, CategoryGroup.ABOUT),
    ;

    val sections: List<SettingsSection> get() = SettingsSection.entries.filter { it.category == this }
}

/** What makes a section a page of its own: the [icon] and [hint] of the tile on its category's page that opens it (docs/ui.md). */
internal class SectionPage(val icon: ImageVector, val hint: StringResource)

/**
 * A run of rows under a header on its category's page, or with a [page] a tile there that opens it in place. A [desktopOnly] section is neither drawn nor searched on Android.
 * why: the open section is saved by its name (App), so a section keeps its name when it moves to another category.
 */
internal enum class SettingsSection(val category: SettingsCategory, val title: StringResource, val page: SectionPage? = null, val desktopOnly: Boolean = false) {
    QUALITY(SettingsCategory.WATCHING, Res.string.playback_title),
    AUDIO(SettingsCategory.WATCHING, Res.string.player_audio_language),
    CAPTIONS(SettingsCategory.WATCHING, Res.string.player_subtitles),
    GESTURES(SettingsCategory.WATCHING, Res.string.gestures_title),
    LINKS(SettingsCategory.WATCHING, Res.string.links_title),
    SPONSORBLOCK(SettingsCategory.WATCHING, Res.string.sponsorblock_title, SectionPage(Icons.Default.FastForward, Res.string.sponsorblock_enable_hint)),
    DEARROW(SettingsCategory.WATCHING, Res.string.dearrow_title, SectionPage(Icons.Default.AutoFixHigh, Res.string.dearrow_enable_hint)),
    RYD(SettingsCategory.WATCHING, Res.string.ryd_title, SectionPage(Icons.Default.ThumbDown, Res.string.ryd_enable_hint)),
    ANISKIP(SettingsCategory.WATCHING, Res.string.aniskip_title, SectionPage(Icons.Default.SkipNext, Res.string.aniskip_enable_hint)),
    READER_READING(SettingsCategory.READING, Res.string.reader_tab_reading),
    READER_LAYOUT(SettingsCategory.READING, Res.string.reader_tab_layout),
    READER_DISPLAY(SettingsCategory.READING, Res.string.reader_tab_display),
    READER_BOOKS(SettingsCategory.READING, Res.string.reader_section_books),
    SUBSCRIPTIONS(SettingsCategory.LIBRARY, Res.string.data_section_subscriptions),
    FEED(SettingsCategory.LIBRARY, Res.string.nav_feed),
    NOTIFICATIONS(SettingsCategory.LIBRARY, Res.string.notify_section),
    UPDATES_SMART(SettingsCategory.LIBRARY, Res.string.updates_section_smart),
    AUTOLOAD(SettingsCategory.LIBRARY, Res.string.autoload_title),
    HISTORY(SettingsCategory.LIBRARY, Res.string.history_title),
    TRACKERS(SettingsCategory.LIBRARY, Res.string.tracking_title),
    RATING(SettingsCategory.CONTENT, Res.string.settings_section_rating),
    READING(SettingsCategory.CONTENT, Res.string.lang_reading_section),
    TITLES(SettingsCategory.CONTENT, Res.string.lang_titles_section),
    DISTRACTIONS(SettingsCategory.CONTENT, Res.string.settings_section_hide),
    ARCHIVE(SettingsCategory.DATA, Res.string.downloads_section_archive),
    MANUAL(SettingsCategory.DATA, Res.string.downloads_section_manual),
    CHAPTERS(SettingsCategory.DATA, Res.string.dlset_chapters),
    LOCATION(SettingsCategory.DATA, Res.string.dlset_location),
    IMAGES(SettingsCategory.DATA, Res.string.appearance_images),
    METERED(SettingsCategory.DATA, Res.string.datasaver_metered),
    BACKUP(SettingsCategory.DATA, Res.string.data_section_backup),

    // why: the first section of a category is the page that opens with it, so the entry page (the search trigger) comes first and each sub-page after it
    SEARCH_KEYS(SettingsCategory.SOURCES, Res.string.search_keys_title),
    INSTALLED(SettingsCategory.SOURCES, Res.string.ext_installed_title),
    SOURCE_ORDER(SettingsCategory.SOURCES, Res.string.source_order_title),
    REPOS(SettingsCategory.SOURCES, Res.string.ext_repos_title),
    AVAILABLE(SettingsCategory.SOURCES, Res.string.ext_available_title),
    MANUAL_INSTALL(SettingsCategory.SOURCES, Res.string.ext_manual_section),
    THIS_DEVICE(SettingsCategory.DEVICES, Res.string.devices_section_this),
    PAIRED_DEVICES(SettingsCategory.DEVICES, Res.string.devices_section_paired),
    SYNC_DATA(SettingsCategory.DEVICES, Res.string.devices_section_data),
    CONNECTION(SettingsCategory.DEVICES, Res.string.devices_section_connection),
    APP_LOCK(SettingsCategory.PRIVACY, Res.string.lock_section),
    SEARCH_PRIVACY(SettingsCategory.PRIVACY, Res.string.privacy_search_section),
    NETWORK(SettingsCategory.PRIVACY, Res.string.net_section),
    WIREGUARD(SettingsCategory.PRIVACY, Res.string.net_wireguard_title),
    THEME(SettingsCategory.APPEARANCE, Res.string.appearance_theme),
    LAYOUT(SettingsCategory.APPEARANCE, Res.string.appearance_layout),
    LANGUAGE(SettingsCategory.APPEARANCE, Res.string.settings_section_app_language),
    ACCESSIBILITY(SettingsCategory.APPEARANCE, Res.string.a11y_title),
    SHORTCUTS(SettingsCategory.APPEARANCE, Res.string.shortcuts_title, SectionPage(Icons.Default.Keyboard, Res.string.settings_shortcuts_hint), desktopOnly = true),
    ABOUT(SettingsCategory.ABOUT, Res.string.about_title),
}
