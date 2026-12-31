package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedui.TestHost
import io.gitlab.marcosfariasdev.tyba.sharedui.UiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.runComposeUiTest
import io.gitlab.marcosfariasdev.tyba.sharedui.shell.rememberSettingsSlots
import io.gitlab.marcosfariasdev.tyba.sharedui.testGraph
import io.gitlab.marcosfariasdev.tyba.sharedui.testShell
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// why: rows that show only in a state the test's library is not in; the tests of each feature show them in it
internal val conditionalSettings = setOf(
    // a colour correction is on
    Setting.a11yCcIntensity,
    // the platform lets the drags move its own volume and brightness
    Setting.gesturesVolumeScope, Setting.gesturesBrightnessScope,
    // a source's own page
    Setting.historySourceRecord, Setting.historySourceKeep, Setting.historySourceClear, Setting.extSearchKey,
    // the rating is above Suggestive
    Setting.sfwMode, Setting.sfwStyle,
    // a download keeps chosen languages
    Setting.dlsetSubtitleLanguages,
    // a channel is hidden
    Setting.hiddenChannelsTitle,
    // new uploads notify
    Setting.notifyFor,
    // the platform can block notifications or hold back work in the background
    Setting.notifySystem, Setting.refreshBattery,
    // a source is followed
    Setting.updatesChannels, Setting.updatesRateLimit,
    // an item was removed from the archive
    Setting.dlsetRemoved,
    // sync is on; the name is asked in a dialog
    Setting.devicesPair, Setting.syncNow, Setting.syncPause, Setting.devicesAddresses, Setting.devicesCheck, Setting.devicesName,
    // the platform can keep sync running in the background
    Setting.devicesReachable, Setting.devicesBattery, Setting.devicesBatteryHelp, Setting.devicesNetwork, Setting.devicesNetworkWifi, Setting.devicesNetworkAdd, Setting.devicesNetworkVpn,
    // a folder for the automatic backups is chosen
    Setting.dataAutoInterval, Setting.dataAutoKeep,
    // the resolver has variants, or is a custom one
    Setting.netDohFilter, Setting.netDohUrl,
    // the tunnel has an account or servers
    Setting.netTunnelSource, Setting.netTunnelProvider, Setting.netTunnelCountry, Setting.netTunnelCity, Setting.netTunnelFreePlan, Setting.netTunnelServers,
    // the service has a Client ID
    Setting.trackersAnilistId, Setting.trackersMalId,
    // someone is signed in to the service
    Setting.trackersAnilistImport, Setting.trackersMalImport,
    // AI is on, and some of them once it has a provider
    Setting.aiWhat, Setting.aiLanguages, Setting.aiProvider, Setting.aiHistory, Setting.aiUsage, Setting.aiPrivacy,
    // on the AI page's own pages
    Setting.aiTitles, Setting.aiDescriptions, Setting.aiComments, Setting.aiSubtitles, Setting.aiDailyLimit, Setting.aiMaxLength, Setting.aiMetered,
    // this device can write down speech
    Setting.voiceTyping,
    // the lock is on
    Setting.lockTimeout, Setting.lockChange, Setting.lockNow,
)

/** docs/ui.md: the inventory of Settings. Every setting is in one section, shows on that section's page and on no other, and a section saved by an earlier version still opens. */
@OptIn(ExperimentalTestApi::class)
class SettingsInventoryTest : UiTest() {
    // why: written out, so a setting that goes missing, moves or shows up twice is a change someone made on purpose
    private val inventory = mapOf(
        SettingsSection.THEME to listOf("appearance_palette", "appearance_cover_colours", "a11y_high_contrast", "appearance_mode"),
        SettingsSection.LAYOUT to listOf("appearance_interface", "close_minimizes"),
        SettingsSection.ACCESSIBILITY to listOf("lang_title", "a11y_animations", "a11y_cc_cc", "a11y_cc_intensity", "a11y_cc_scope"),
        SettingsSection.SCREEN_LAYOUTS to listOf("appearance_screen_feed", "appearance_screen_feed_comics", "appearance_screen_history", "appearance_screen_downloads", "appearance_screen_browse", "appearance_screen_channel", "appearance_screen_remote_playlist", "appearance_screen_playlists", "appearance_screen_playlist", "appearance_screen_subscriptions", "appearance_screen_groups", "appearance_screen_series", "appearance_screen_search", "appearance_screen_library", "appearance_screen_library_videos"),
        SettingsSection.SHORTCUTS to listOf("shortcuts_reset_all"),
        SettingsSection.QUALITY to listOf("playback_quality", "playback_audio_quality", "playback_music_audio_only", "playback_autoplay", "playback_skip_silence", "playback_keep_awake", "playback_normalize_volume", "distractions_comments"),
        SettingsSection.AUDIO to listOf("playback_audio"),
        SettingsSection.CAPTIONS to listOf("playback_captions"),
        SettingsSection.GESTURES to listOf("gestures_enabled", "gestures_swipe_up", "gestures_swipe_down", "gestures_minimize", "gestures_brightness", "gestures_volume", "gestures_volume_scope", "gestures_brightness_scope", "gestures_double_tap", "gestures_hold_speed", "gestures_pinch_zoom"),
        SettingsSection.LINKS to listOf("links_title"),
        SettingsSection.READER_READING to listOf("reader_tab_reading", "reader_mode", "reader_tap_zones", "reader_skip_read", "reader_volume_keys", "reader_orientation", "series_volume_per_group"),
        SettingsSection.READER_LAYOUT to listOf("reader_gap", "reader_per_screen", "reader_fit", "reader_zoom_start", "reader_first_alone", "reader_split_wide", "reader_crop_borders"),
        SettingsSection.READER_DISPLAY to listOf("reader_background", "reader_chip_setting", "reader_grayscale", "reader_invert", "reader_dim", "reader_fullscreen"),
        SettingsSection.READER_BOOKS to listOf("reader_section_books", "book_flow", "reader_per_screen", "book_font", "book_font_custom", "book_size", "book_alignment", "book_hyphenation", "book_line_spacing", "book_paragraph_spacing", "book_margins", "book_column_width", "book_theme", "book_status_bar"),
        SettingsSection.FEED to listOf("feed_start", "feed_recent_window", "feed_hide_finished", "feed_also_new"),
        SettingsSection.LIBRARY to listOf("library_start", "series_season_per_group"),
        SettingsSection.SUBSCRIPTIONS to listOf("failed_title", "data_add_feed", "data_category_mode", "data_clear_categories"),
        SettingsSection.TRACKING to listOf("tracking_auto", "tracking_scale_video", "tracking_scale_podcast", "tracking_scale_music", "tracking_scale_comic", "tracking_scale_book", "tracking_export_anime", "tracking_export_manga"),
        SettingsSection.HISTORY to listOf("playback_pause_history", "history_keep", "history_per_source", "history_source_record", "history_source_keep", "history_source_clear"),
        SettingsSection.RATING to listOf("rating_max", "sfw_mode", "sfw_style"),
        SettingsSection.READING to listOf("lang_reading"),
        SettingsSection.TITLES to listOf("lang_kept", "lang_open_subtitles", "lang_other", "ai_entry"),
        SettingsSection.DISTRACTIONS to listOf("distractions_shorts", "distractions_lives", "distractions_up_next", "distractions_explore", "distractions_members_only", "hidden_words_title", "hidden_channels_title"),
        SettingsSection.NOTIFICATIONS to listOf("notify_uploads", "notify_system", "notify_for", "notify_follows"),
        SettingsSection.UPDATES_SMART to listOf("updates_refresh_now", "notify_background_refresh", "notify_every", "refresh_battery", "updates_smart", "cache_reuse_pages", "cache_reuse_headers"),
        SettingsSection.AUTOLOAD to listOf("autoload_feed", "autoload_comments", "autoload_search", "autoload_channel", "autoload_explore"),
        SettingsSection.SEARCH_KEYS to listOf("search_keys_title", "search_keys_trigger"),
        SettingsSection.HEALTH to listOf("health_title", "updates_channels", "updates_rate_limit"),
        SettingsSection.INSTALLED to listOf("ext_installed_title", "ext_search_key"),
        SettingsSection.SOURCE_ORDER to listOf("source_order_title"),
        SettingsSection.REPOS to listOf("ext_repos_title"),
        SettingsSection.AVAILABLE to listOf("ext_add_title", "ext_available_title"),
        SettingsSection.MANUAL_INSTALL to listOf("ext_manual_title"),
        SettingsSection.TRACKERS to listOf("trackers_anilist", "trackers_anilist_id", "trackers_anilist_import", "trackers_mal", "trackers_mal_id", "trackers_mal_import"),
        SettingsSection.TELEGRAM to listOf("telegram_channels"),
        SettingsSection.SPONSORBLOCK to listOf("sponsorblock_enable"),
        SettingsSection.DEARROW to listOf("dearrow_enable", "dearrow_titles", "dearrow_thumbnails", "dearrow_random_frame", "dearrow_thumbnail_server"),
        SettingsSection.RYD to listOf("ryd_enable"),
        SettingsSection.ANISKIP to listOf("aniskip_enable"),
        SettingsSection.AI to listOf("ai_use", "ai_what", "ai_languages", "ai_provider", "ai_history", "ai_usage", "ai_privacy", "ai_titles", "ai_descriptions", "ai_comments", "ai_subtitles", "ai_daily_limit", "ai_max_length", "ai_metered", "voice_typing"),
        SettingsSection.ARCHIVE to listOf("dlset_archive", "dlset_cap", "dlset_wifi", "dlset_rules", "dlset_removed_title"),
        SettingsSection.MANUAL to listOf("dlset_quality", "dlset_save_variants"),
        SettingsSection.DOWNLOAD_SUBTITLES to listOf("dlset_subtitles", "dlset_subtitle_languages"),
        SettingsSection.CHAPTERS to listOf("dlset_ahead", "dlset_delete_read"),
        SettingsSection.LOCATION to listOf("dlset_location"),
        SettingsSection.IMAGES to listOf("appearance_images_thumbnails", "appearance_images_avatars", "appearance_images_banners"),
        SettingsSection.METERED to listOf("datasaver_video", "datasaver_audio", "datasaver_images_off", "appearance_images_thumbnails", "appearance_images_avatars", "appearance_images_banners"),
        SettingsSection.TORRENTS to listOf("torrents_on", "torrents_routed_only", "torrents_wifi", "torrents_space", "torrents_ratio"),
        SettingsSection.THIS_DEVICE to listOf("devices_sync", "devices_reachable", "devices_battery", "devices_battery_help", "devices_network", "devices_network_wifi", "devices_network_add", "devices_network_vpn", "devices_name", "devices_pair", "sync_now", "sync_pause", "devices_relay", "devices_addresses", "devices_check"),
        SettingsSection.PAIRED_DEVICES to listOf("devices_section_paired"),
        SettingsSection.SYNC_DATA to listOf("devices_section_data", "sync_type_settings", "sync_type_subscriptions", "sync_type_playlists", "sync_type_history", "sync_type_queue", "sync_type_extensions", "sync_type_feed", "sync_type_handoff"),
        SettingsSection.CONNECTION to listOf("firewall_title"),
        SettingsSection.BACKUP to listOf("data_backup", "data_restore", "data_import_app", "data_import_tracker", "data_auto", "data_auto_interval", "data_auto_keep", "data_auto_sections"),
        SettingsSection.TRANSFER to listOf("data_import", "data_export_group", "data_export", "data_export_csv", "data_export_newpipe", "data_export_comics"),
        SettingsSection.NETWORK to listOf("net_proxy", "net_doh", "net_doh_filter", "net_doh_url"),
        SettingsSection.WIREGUARD to listOf("net_tunnel", "net_tunnel_source", "net_tunnel_provider", "net_tunnel_add_mullvad", "net_tunnel_add_windscribe", "net_tunnel_country", "net_tunnel_city", "net_tunnel_free_plan", "net_tunnel_servers", "net_tunnel_import", "net_tunnel_rotate_video", "net_tunnel_rotate_every", "net_tunnel_rotate_start"),
        SettingsSection.APP_LOCK to listOf("lock_switch", "lock_timeout", "lock_change", "lock_now", "secrets_title"),
        SettingsSection.SEARCH_PRIVACY to listOf("privacy_search_history", "privacy_search_suggestions", "privacy_search_clear"),
        SettingsSection.FIRST_STEPS to listOf("first_steps_intro", "first_steps_hints"),
        SettingsSection.ABOUT to listOf("about_changelog", "about_license", "about_libraries", "about_source", "diagnostics"),
    )

    @Test fun everySectionHoldsItsSettings() = assertEquals(
        inventory.mapValues { (section, keys) -> keys.map { "${section.name}/$it" } },
        SettingsSection.entries.associateWith { s -> Setting.all.filter { it.section == s && it !in Setting.shortcuts.values }.map { it.id } },
    )

    @Test fun everyShortcutIsInItsPage() = assertEquals(Shortcut.entries.map { "SHORTCUTS/${it.label.key}" }, Setting.shortcuts.values.map { it.id })

    @Test fun noSettingIsListedTwice() = assertEquals(emptyList(), Setting.all.groupBy { it.id }.filterValues { it.size > 1 }.keys.toList())

    @Test fun noPrefHasTwoRows() = assertEquals(emptyList(), Setting.all.mapNotNull { it.pref?.key }.groupBy { it }.filterValues { it.size > 1 }.keys.toList())

    @Test fun aSavedSectionOpensUnderItsPresentNameOrTheOneItHadBefore() {
        SettingsSection.entries.forEach { assertEquals(it, SettingsSection.of(it.name)) }
        assertEquals(SettingsSection.ACCESSIBILITY, SettingsSection.of("LANGUAGE"))
        assertEquals(SettingsSection.QUALITY, SettingsSection.of("COMMENTS"))
        assertEquals(SettingsSection.INSTALLED, SettingsSection.of("INSTANCES"))
        assertEquals(SettingsSection.PAIRED_DEVICES, SettingsSection.of("SYNC_STATUS"))
        assertEquals(SettingsSection.UPDATES_SMART, SettingsSection.of("UPDATES_SOURCES"))
        assertNull(SettingsSection.of("NOT_A_SECTION"))
    }

    private fun string(r: StringResource) = runBlocking { getString(r) }

    // why: most rows show their title alone; a chip adds a count to it ("Queue · 3 rows"), a note goes on after it ("Hidden words: …"), and a switch in a card only has it as its description
    private fun ComposeUiTest.onPage(r: StringResource): Boolean {
        val title = string(r)
        val shown = hasText(title) or hasText("$title · ", substring = true) or hasText("$title: ", substring = true) or hasContentDescription(title)
        return onAllNodes(shown and hasAnyAncestor(hasTestTag("settings-detail-pane")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    /** Opens each section in turn on a two-pane window, as a link or a search hit does, and hands it to [check]. */
    private fun ComposeUiTest.openEach(sections: List<SettingsSection>, desktop: Boolean, check: (SettingsSection) -> Unit) {
        val graph = testGraph()
        val shell = testShell(rail = true, large = true)
        var section by mutableStateOf<SettingsSection?>(null)
        setContent { TestHost(graph, shell = shell, desktop = desktop) { SettingsScreen(section, { section = it }, null, slots = rememberSettingsSlots(lock = null, onJoinWatch = {})) } }
        sections.forEach { s ->
            section = s
            waitForIdle()
            check(s)
        }
    }

    private fun everySettingShowsWhereItIsListed(desktop: Boolean) = runComposeUiTest(1300, 2400) {
        val missing = mutableListOf<Setting>()
        openEach(SettingsSection.entries.filter { desktop || !it.desktopOnly }, desktop) { s ->
            missing += Setting.all.filter { it.section == s && it.shownOn(desktop) && !onPage(it.title) }
        }
        // why: hyphenation shows where the platform hyphenates and the correction's scope where the system has no whole-screen correction to suggest instead; what runs the test decides both, not the interface it draws
        val expected = conditionalSettings.filter { it.shownOn(desktop) }
        assertEquals(expected.map { it.id }.sorted(), (missing - setOf(Setting.bookHyphenation, Setting.a11yCcScope)).map { it.id }.sorted())
    }

    @Test fun everySettingShowsWhereItIsListedOnTheDesktop() = everySettingShowsWhereItIsListed(desktop = true)

    @Test fun everySettingShowsWhereItIsListedOnAndroid() = everySettingShowsWhereItIsListed(desktop = false)

    @Test fun aRowThatMovedLeftThePageItWasOn() = runComposeUiTest(1300, 2400) {
        val former = mapOf(
            SettingsSection.QUALITY to listOf(SettingsSection.SPONSORBLOCK.title, SettingsSection.DEARROW.title, SettingsSection.RYD.title, SettingsSection.ANISKIP.title),
            SettingsSection.SUBSCRIPTIONS to listOf(Setting.dataImport.title, Setting.dataExport.title, Setting.trackersAnilist.title, Setting.notifyUploads.title, Setting.updatesSmart.title, Setting.autoloadExplore.title),
            SettingsSection.ARCHIVE to listOf(SettingsSection.BACKUP.title, Setting.dataBackup.title),
            SettingsSection.APP_LOCK to listOf(Setting.netProxy.title, Setting.netDoh.title, SettingsSection.WIREGUARD.title),
            SettingsSection.LAYOUT to listOf(Setting.libraryStart.title, Setting.seriesEpisodesPerGroup.title, Setting.appearanceScreenRemotePlaylist.title),
        )
        val left = mutableListOf<String>()
        openEach(former.keys.toList(), desktop = true) { s -> left += former.getValue(s).filter { onPage(it) }.map { "${s.name}: ${it.key}" } }
        assertEquals(emptyList(), left)
    }
}
