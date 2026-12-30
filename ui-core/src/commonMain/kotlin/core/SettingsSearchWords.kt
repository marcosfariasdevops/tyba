package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_accessibility
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_ai
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_aniskip
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_app_lock
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_archive
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_audio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_autoload
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_available
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_backup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_captions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_chapters
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_connection
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_dearrow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_distractions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_first_steps
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_gestures
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_health
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_images
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_installed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_layout
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_library
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_links
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_location
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_download_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_manual
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_manual_install
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_metered
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_network
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_notifications
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_paired_devices
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_quality
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_rating
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_reader_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_reader_display
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_reader_layout
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_reader_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_repos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_ryd
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_screen_layouts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_search_keys
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_search_privacy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_shortcuts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_source_order
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_sponsorblock
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_sync_data
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_telegram
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_theme
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_this_device
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_titles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_torrents
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_trackers
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_tracking
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_transfer
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_updates_smart
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_wireguard
import org.jetbrains.compose.resources.StringResource

/** What else people search the section's settings by, never shown: synonyms and the names earlier versions gave its category. */
val SettingsSection.words: StringResource
    get() = when (this) {
        SettingsSection.THEME -> CoreRes.string.settings_words_theme
        SettingsSection.LAYOUT -> CoreRes.string.settings_words_layout
        SettingsSection.ACCESSIBILITY -> CoreRes.string.settings_words_accessibility
        SettingsSection.SCREEN_LAYOUTS -> CoreRes.string.settings_words_screen_layouts
        SettingsSection.SHORTCUTS -> CoreRes.string.settings_words_shortcuts
        SettingsSection.QUALITY -> CoreRes.string.settings_words_quality
        SettingsSection.AUDIO -> CoreRes.string.settings_words_audio
        SettingsSection.CAPTIONS -> CoreRes.string.settings_words_captions
        SettingsSection.GESTURES -> CoreRes.string.settings_words_gestures
        SettingsSection.LINKS -> CoreRes.string.settings_words_links
        SettingsSection.READER_READING -> CoreRes.string.settings_words_reader_reading
        SettingsSection.READER_LAYOUT -> CoreRes.string.settings_words_reader_layout
        SettingsSection.READER_DISPLAY -> CoreRes.string.settings_words_reader_display
        SettingsSection.READER_BOOKS -> CoreRes.string.settings_words_reader_books
        SettingsSection.FEED -> CoreRes.string.settings_words_feed
        SettingsSection.LIBRARY -> CoreRes.string.settings_words_library
        SettingsSection.SUBSCRIPTIONS -> CoreRes.string.settings_words_subscriptions
        SettingsSection.TRACKING -> CoreRes.string.settings_words_tracking
        SettingsSection.HISTORY -> CoreRes.string.settings_words_history
        SettingsSection.RATING -> CoreRes.string.settings_words_rating
        SettingsSection.READING -> CoreRes.string.settings_words_reading
        SettingsSection.TITLES -> CoreRes.string.settings_words_titles
        SettingsSection.AI -> CoreRes.string.settings_words_ai
        SettingsSection.DISTRACTIONS -> CoreRes.string.settings_words_distractions
        SettingsSection.NOTIFICATIONS -> CoreRes.string.settings_words_notifications
        SettingsSection.UPDATES_SMART -> CoreRes.string.settings_words_updates_smart
        SettingsSection.AUTOLOAD -> CoreRes.string.settings_words_autoload
        SettingsSection.SEARCH_KEYS -> CoreRes.string.settings_words_search_keys
        SettingsSection.HEALTH -> CoreRes.string.settings_words_health
        SettingsSection.INSTALLED -> CoreRes.string.settings_words_installed
        SettingsSection.SOURCE_ORDER -> CoreRes.string.settings_words_source_order
        SettingsSection.REPOS -> CoreRes.string.settings_words_repos
        SettingsSection.AVAILABLE -> CoreRes.string.settings_words_available
        SettingsSection.MANUAL_INSTALL -> CoreRes.string.settings_words_manual_install
        SettingsSection.TRACKERS -> CoreRes.string.settings_words_trackers
        SettingsSection.TELEGRAM -> CoreRes.string.settings_words_telegram
        SettingsSection.SPONSORBLOCK -> CoreRes.string.settings_words_sponsorblock
        SettingsSection.DEARROW -> CoreRes.string.settings_words_dearrow
        SettingsSection.RYD -> CoreRes.string.settings_words_ryd
        SettingsSection.ANISKIP -> CoreRes.string.settings_words_aniskip
        SettingsSection.ARCHIVE -> CoreRes.string.settings_words_archive
        SettingsSection.MANUAL -> CoreRes.string.settings_words_manual
        SettingsSection.DOWNLOAD_SUBTITLES -> CoreRes.string.settings_words_download_subtitles
        SettingsSection.CHAPTERS -> CoreRes.string.settings_words_chapters
        SettingsSection.LOCATION -> CoreRes.string.settings_words_location
        SettingsSection.IMAGES -> CoreRes.string.settings_words_images
        SettingsSection.METERED -> CoreRes.string.settings_words_metered
        SettingsSection.TORRENTS -> CoreRes.string.settings_words_torrents
        SettingsSection.THIS_DEVICE -> CoreRes.string.settings_words_this_device
        SettingsSection.PAIRED_DEVICES -> CoreRes.string.settings_words_paired_devices
        SettingsSection.SYNC_DATA -> CoreRes.string.settings_words_sync_data
        SettingsSection.CONNECTION -> CoreRes.string.settings_words_connection
        SettingsSection.BACKUP -> CoreRes.string.settings_words_backup
        SettingsSection.TRANSFER -> CoreRes.string.settings_words_transfer
        SettingsSection.NETWORK -> CoreRes.string.settings_words_network
        SettingsSection.WIREGUARD -> CoreRes.string.settings_words_wireguard
        SettingsSection.APP_LOCK -> CoreRes.string.settings_words_app_lock
        SettingsSection.SEARCH_PRIVACY -> CoreRes.string.settings_words_search_privacy
        SettingsSection.FIRST_STEPS -> CoreRes.string.settings_words_first_steps
        SettingsSection.ABOUT -> CoreRes.string.settings_words_about
    }
