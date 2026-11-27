package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchivePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AnimationsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupIntervalPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionIntensityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ColorCorrectionScopePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GesturesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HideUpNextPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredAudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageChipPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReuseHeadersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchHistoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SourceSuggestionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.SystemVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackSeriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.gesturePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.meteredImagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFreeOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateMinutesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateVideoPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelSourcePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeepAwakePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MusicAudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NormalizeVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiVpnPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.*
import org.jetbrains.compose.resources.StringResource

/**
 * A setting on the settings pages: the section it sits in and the string resources of its title and hint.
 * why: a row is written from a [Setting] and the search reads the same list, so a row cannot exist without being searchable; [id] is what a picked search result targets, so renaming a title keeps the link.
 * [pref]: the stored setting of a row that edits exactly one, so the row reads and writes it from the entry. A hint that the page does not show but the search still reads is [searchOnly]. [help]: the longer explanation behind a ? after the title,
 * which the search reads too. An entry titled as its section is that section's header, and its help goes after the header.
 */
internal class Setting private constructor(
    val section: SettingsSection,
    val title: StringResource,
    val hint: StringResource?,
    private val searchOnly: StringResource?,
    val help: StringResource?,
    /** The one [Pref] this row edits; null for an action, a navigation row or a row of several prefs. */
    val pref: Pref<*>?,
    /** Shown on Android only, so the desktop's search leaves it out. */
    val androidOnly: Boolean,
) {
    val id: String = "${section.name}/${title.key}"

    /** The [pref] as the type its row reads: a boolean for a switch, the choice's type for a choice. */
    @Suppress("UNCHECKED_CAST")
    fun <T> prefOf(): Pref<T> = checkNotNull(pref as Pref<T>?) { "$id carries no Pref" }

    /** The hint the search reads. */
    val searchHint: StringResource? get() = hint ?: searchOnly

    companion object {
        private val registry = mutableListOf<Setting>()

        private fun add(section: SettingsSection, title: StringResource, hint: StringResource? = null, searchOnly: StringResource? = null, help: StringResource? = null, pref: Pref<*>? = null, androidOnly: Boolean = false) =
            Setting(section, title, hint, searchOnly, help, pref, androidOnly).also { registry += it }

        /** Every setting, in the order of the categories. */
        val all: List<Setting> get() = registry

        /** The entry for [section]'s own header, when the catalogue has one. */
        fun header(section: SettingsSection): Setting? = registry.firstOrNull { it.section == section && it.title == section.title }

        val playbackQuality = add(SettingsSection.QUALITY, Res.string.playback_quality, Res.string.playback_quality_hint, pref = QualityPref)
        val playbackAudioQuality = add(SettingsSection.QUALITY, Res.string.playback_audio_quality, Res.string.playback_audio_quality_hint, pref = AudioQualityPref)
        val playbackMusicAudioOnly = add(SettingsSection.QUALITY, Res.string.playback_music_audio_only, Res.string.playback_music_audio_only_hint, pref = MusicAudioOnlyPref)
        val playbackSkipSilence = add(SettingsSection.QUALITY, Res.string.playback_skip_silence, Res.string.playback_skip_silence_hint, pref = SkipSilencePref)
        val playbackKeepAwake = add(SettingsSection.QUALITY, Res.string.playback_keep_awake, Res.string.playback_keep_awake_hint, pref = KeepAwakePref)
        val playbackNormalizeVolume = add(SettingsSection.QUALITY, Res.string.playback_normalize_volume, Res.string.playback_normalize_volume_hint, pref = NormalizeVolumePref)
        val playbackPauseHistory = add(SettingsSection.HISTORY, Res.string.playback_pause_history, Res.string.playback_pause_history_hint, pref = HistoryPausedPref)
        val historyKeep = add(SettingsSection.HISTORY, Res.string.history_keep, Res.string.history_keep_hint, pref = HistoryKeepPref)
        val historyPerSource = add(SettingsSection.HISTORY, Res.string.history_per_source, searchOnly = Res.string.history_per_source_hint)
        val historySourceRecord = add(SettingsSection.HISTORY, Res.string.history_source_record, Res.string.history_source_record_hint)
        val historySourceKeep = add(SettingsSection.HISTORY, Res.string.history_source_keep, Res.string.history_keep_hint)
        val historySourceClear = add(SettingsSection.HISTORY, Res.string.history_source_clear)
        val trackingAuto = add(SettingsSection.HISTORY, Res.string.tracking_auto, Res.string.tracking_auto_hint, pref = TrackSeriesPref)
        val trackingScaleVideo = add(SettingsSection.HISTORY, Res.string.tracking_scale_video, Res.string.tracking_scale_hint, pref = scoreScalePref(ContentType.VIDEO))
        val trackingScalePodcast = add(SettingsSection.HISTORY, Res.string.tracking_scale_podcast, pref = scoreScalePref(ContentType.PODCAST))
        val trackingScaleMusic = add(SettingsSection.HISTORY, Res.string.tracking_scale_music, pref = scoreScalePref(ContentType.MUSIC))
        val trackingScaleComic = add(SettingsSection.HISTORY, Res.string.tracking_scale_comic, pref = scoreScalePref(ContentType.COMIC))
        val gesturesEnabled = add(SettingsSection.GESTURES, Res.string.gestures_enabled, Res.string.gestures_enabled_hint, pref = GesturesPref)
        val gesturesSwipeUp = add(SettingsSection.GESTURES, Res.string.gestures_swipe_up, pref = gesturePref(Gesture.SWIPE_UP_FULLSCREEN))
        val gesturesSwipeDown = add(SettingsSection.GESTURES, Res.string.gestures_swipe_down, pref = gesturePref(Gesture.SWIPE_DOWN_EXIT_FULLSCREEN))
        val gesturesMinimize = add(SettingsSection.GESTURES, Res.string.gestures_minimize, Res.string.gestures_minimize_hint, pref = gesturePref(Gesture.SWIPE_DOWN_MINIMIZE))
        val gesturesBrightness = add(SettingsSection.GESTURES, Res.string.gestures_brightness, Res.string.gestures_brightness_hint, help = Res.string.gestures_brightness_help, pref = gesturePref(Gesture.DRAG_BRIGHTNESS))
        val gesturesVolume = add(SettingsSection.GESTURES, Res.string.gestures_volume, Res.string.gestures_volume_hint, pref = gesturePref(Gesture.DRAG_VOLUME))
        val gesturesVolumeScope = add(SettingsSection.GESTURES, Res.string.gestures_volume_scope, Res.string.gestures_volume_scope_hint, pref = SystemVolumePref, androidOnly = true)
        val gesturesBrightnessScope = add(SettingsSection.GESTURES, Res.string.gestures_brightness_scope, Res.string.gestures_brightness_scope_hint, pref = SystemBrightnessPref, androidOnly = true)
        val gesturesDoubleTap = add(SettingsSection.GESTURES, Res.string.gestures_double_tap, Res.string.gestures_double_tap_hint, pref = gesturePref(Gesture.DOUBLE_TAP_SEEK))
        val linksTitle = add(SettingsSection.LINKS, Res.string.links_title, Res.string.links_trusted)

        val readerReading = add(SettingsSection.READER_READING, Res.string.reader_tab_reading, help = Res.string.reader_defaults_hint)
        val readerMode = add(SettingsSection.READER_READING, Res.string.reader_mode, pref = ReadingModePref)
        val readerTapZones = add(SettingsSection.READER_READING, Res.string.reader_tap_zones, Res.string.reader_tap_zones_hint, pref = TapZonesPref)
        val readerSkipRead = add(SettingsSection.READER_READING, Res.string.reader_skip_read, Res.string.reader_skip_read_hint, pref = SkipReadPref)
        val readerPerGroup = add(SettingsSection.READER_READING, Res.string.series_volume_per_group, pref = VolumeBlockPref)
        val readerGap = add(SettingsSection.READER_LAYOUT, Res.string.reader_gap, pref = PageGapPref)
        val readerPerScreen = add(SettingsSection.READER_LAYOUT, Res.string.reader_per_screen, pref = PagesPerScreenPref)
        val readerFit = add(SettingsSection.READER_LAYOUT, Res.string.reader_fit, pref = PageFitPref)
        val readerZoomStart = add(SettingsSection.READER_LAYOUT, Res.string.reader_zoom_start, Res.string.reader_zoom_start_hint, pref = ZoomStartPref)
        val readerFirstAlone = add(SettingsSection.READER_LAYOUT, Res.string.reader_first_alone, Res.string.reader_first_alone_hint, pref = FirstPageAlonePref)
        val readerBackground = add(SettingsSection.READER_DISPLAY, Res.string.reader_background, pref = ReaderBackgroundPref)
        val readerPageChip = add(SettingsSection.READER_DISPLAY, Res.string.reader_chip_setting, Res.string.reader_chip_setting_hint, pref = PageChipPref)

        val langTitle = add(SettingsSection.LANGUAGE, Res.string.lang_title, Res.string.lang_hint)
        val playbackAudio = add(SettingsSection.AUDIO, Res.string.playback_audio, Res.string.playback_audio_hint)
        val playbackCaptions = add(SettingsSection.CAPTIONS, Res.string.playback_captions, Res.string.playback_captions_hint)
        val titlesLanguage = add(SettingsSection.TITLES, Res.string.lang_titles, Res.string.lang_titles_hint)
        val readingLanguages = add(SettingsSection.READING, Res.string.lang_reading, Res.string.lang_reading_hint)

        val distractionsShorts = add(SettingsSection.DISTRACTIONS, Res.string.distractions_shorts, Res.string.distractions_shorts_hint, pref = HideShortsPref)
        val distractionsLives = add(SettingsSection.DISTRACTIONS, Res.string.distractions_lives, Res.string.distractions_lives_hint, pref = HideLivesPref)
        val distractionsUpNext = add(SettingsSection.DISTRACTIONS, Res.string.distractions_up_next, Res.string.distractions_up_next_hint, pref = HideUpNextPref)
        val distractionsExplore = add(SettingsSection.DISTRACTIONS, Res.string.distractions_explore, Res.string.distractions_explore_hint, pref = HideExploreFeedsPref)
        val distractionsMembersOnly = add(SettingsSection.DISTRACTIONS, Res.string.distractions_members_only, Res.string.distractions_members_only_hint, pref = HideMembersOnlyPref)
        val ageRating = add(SettingsSection.DISTRACTIONS, Res.string.rating_max, Res.string.rating_max_hint, pref = MaxContentRatingPref)
        val distractionsComments = add(SettingsSection.DISTRACTIONS, Res.string.distractions_comments, Res.string.distractions_comments_hint, pref = CommentsBelowPref)
        val hiddenWordsTitle = add(SettingsSection.DISTRACTIONS, Res.string.hidden_words_title, Res.string.hidden_words_hint)
        val hiddenChannelsTitle = add(SettingsSection.DISTRACTIONS, Res.string.hidden_channels_title, Res.string.hidden_channels_hint)

        val sponsorblockEnable = add(SettingsSection.SPONSORBLOCK, Res.string.sponsorblock_enable, Res.string.sponsorblock_enable_hint, pref = IntegrationSwitch.SPONSORBLOCK.pref)
        val dearrowEnable = add(SettingsSection.DEARROW, Res.string.dearrow_enable, Res.string.dearrow_enable_hint, pref = IntegrationSwitch.DEARROW.pref)
        val dearrowTitles = add(SettingsSection.DEARROW, Res.string.dearrow_titles, pref = IntegrationSwitch.DEARROW_TITLES.pref)
        val dearrowThumbnails = add(SettingsSection.DEARROW, Res.string.dearrow_thumbnails, pref = IntegrationSwitch.DEARROW_THUMBNAILS.pref)
        val dearrowRandomFrame = add(SettingsSection.DEARROW, Res.string.dearrow_random_frame, Res.string.dearrow_random_frame_hint, pref = IntegrationSwitch.DEARROW_RANDOM_FRAME.pref)
        val dearrowThumbnailServer = add(SettingsSection.DEARROW, Res.string.dearrow_thumbnail_server)
        val rydEnable = add(SettingsSection.RYD, Res.string.ryd_enable, Res.string.ryd_enable_hint, pref = IntegrationSwitch.RYD.pref)
        val trackersAnilist = add(SettingsSection.TRACKERS, Res.string.trackers_anilist, Res.string.trackers_anilist_hint)
        val trackersMal = add(SettingsSection.TRACKERS, Res.string.trackers_mal, Res.string.trackers_mal_hint)

        val failedTitle = add(SettingsSection.SUBSCRIPTIONS, Res.string.failed_title)
        val dataAddFeed = add(SettingsSection.SUBSCRIPTIONS, Res.string.data_add_feed, Res.string.data_add_feed_hint)
        val dataImport = add(SettingsSection.SUBSCRIPTIONS, Res.string.data_import, Res.string.data_import_hint)
        val dataExport = add(SettingsSection.SUBSCRIPTIONS, Res.string.data_export, Res.string.data_export_hint)
        val dataCategoryMode = add(SettingsSection.SUBSCRIPTIONS, Res.string.data_category_mode, searchOnly = Res.string.data_category_off_hint)
        val dataClearCategories = add(SettingsSection.SUBSCRIPTIONS, Res.string.data_clear_categories, Res.string.data_clear_categories_hint)
        val dataBackup = add(SettingsSection.BACKUP, Res.string.data_backup, Res.string.data_backup_hint)
        val dataRestore = add(SettingsSection.BACKUP, Res.string.data_restore, Res.string.data_restore_hint)
        val dataAuto = add(SettingsSection.BACKUP, Res.string.data_auto, searchOnly = Res.string.data_auto_hint)
        val dataAutoInterval = add(SettingsSection.BACKUP, Res.string.data_auto_interval, pref = AutoBackupIntervalPref)
        val dataAutoKeep = add(SettingsSection.BACKUP, Res.string.data_auto_keep, pref = AutoBackupKeepPref)
        val dataAutoSections = add(SettingsSection.BACKUP, Res.string.data_auto_sections, Res.string.data_auto_sections_hint)

        val dlsetArchive = add(SettingsSection.ARCHIVE, Res.string.dlset_archive, Res.string.dlset_archive_hint, pref = ArchivePref)
        val dlsetCap = add(SettingsSection.ARCHIVE, Res.string.dlset_cap, Res.string.dlset_cap_hint, pref = ArchiveCapPref)
        val dlsetWifi = add(SettingsSection.ARCHIVE, Res.string.dlset_wifi, pref = ArchiveWifiOnlyPref)
        val dlsetRules = add(SettingsSection.ARCHIVE, Res.string.dlset_rules, Res.string.dlset_rules_hint)
        val dlsetRemoved = add(SettingsSection.ARCHIVE, Res.string.dlset_removed_title, searchOnly = Res.string.dlset_removed_hint)
        val dlsetQuality = add(SettingsSection.MANUAL, Res.string.dlset_quality, Res.string.dlset_quality_hint, pref = DownloadQualityPref)
        val dlsetLocation = add(SettingsSection.LOCATION, Res.string.dlset_location)

        val notifyUploads = add(SettingsSection.NOTIFICATIONS, Res.string.notify_uploads, Res.string.notify_uploads_hint, pref = NewUploadsPref)
        val notifyFor = add(SettingsSection.NOTIFICATIONS, Res.string.notify_for, Res.string.notify_for_hint, pref = NotifyForPref)
        val notifyEvery = add(SettingsSection.NOTIFICATIONS, Res.string.notify_every, pref = BackgroundCheckPref)
        val updatesRefreshNow = add(SettingsSection.UPDATES_SMART, Res.string.updates_refresh_now, Res.string.updates_refresh_now_hint)
        val updatesSmart = add(SettingsSection.UPDATES_SMART, Res.string.updates_smart, Res.string.updates_smart_hint, pref = SmartUpdatesPref)
        val autoloadFeed = add(SettingsSection.AUTOLOAD, Res.string.autoload_feed, searchOnly = Res.string.autoload_hint, pref = autoloadPref(AutoloadList.FEED))
        val autoloadComments = add(SettingsSection.AUTOLOAD, Res.string.autoload_comments, searchOnly = Res.string.autoload_hint, pref = autoloadPref(AutoloadList.COMMENTS))
        val autoloadSearch = add(SettingsSection.AUTOLOAD, Res.string.autoload_search, searchOnly = Res.string.autoload_hint, pref = autoloadPref(AutoloadList.SEARCH))
        val autoloadChannel = add(SettingsSection.AUTOLOAD, Res.string.autoload_channel, searchOnly = Res.string.autoload_hint, pref = autoloadPref(AutoloadList.CHANNEL))
        val autoloadExplore = add(SettingsSection.AUTOLOAD, Res.string.autoload_explore, searchOnly = Res.string.autoload_hint, pref = autoloadPref(AutoloadList.EXPLORE))
        val updatesChannels = add(SettingsSection.UPDATES_SMART, Res.string.updates_channels, Res.string.updates_channels_hint)
        val cacheReusePages = add(SettingsSection.UPDATES_SMART, Res.string.cache_reuse_pages, Res.string.cache_reuse_pages_hint, pref = ReusePagesPref)
        val cacheReuseHeaders = add(SettingsSection.UPDATES_SMART, Res.string.cache_reuse_headers, Res.string.cache_reuse_headers_hint, pref = ReuseHeadersPref)
        val updatesRateLimit = add(SettingsSection.UPDATES_SMART, Res.string.updates_rate_limit, Res.string.updates_rate_limit_hint)

        val searchKeysTitle = add(SettingsSection.SEARCH_KEYS, Res.string.search_keys_title, Res.string.search_keys_summary)
        val searchKeysTrigger = add(SettingsSection.SEARCH_KEYS, Res.string.search_keys_trigger, pref = SearchTriggerPref)
        val extInstalledTitle = add(SettingsSection.INSTALLED, Res.string.ext_installed_title)

        // why: a search key is edited on its extension's page, so a search for it opens the Installed list
        val extSearchKey = add(SettingsSection.INSTALLED, Res.string.ext_search_key, searchOnly = Res.string.search_keys_summary)
        val sourceOrderTitle = add(SettingsSection.SOURCE_ORDER, Res.string.source_order_title, searchOnly = Res.string.source_order_hint)
        val extReposTitle = add(SettingsSection.REPOS, Res.string.ext_repos_title, Res.string.ext_no_repos)
        val extAddTitle = add(SettingsSection.AVAILABLE, Res.string.ext_add_title, Res.string.ext_add_hint)
        val extAvailableTitle = add(SettingsSection.AVAILABLE, Res.string.ext_available_title)
        val extManualTitle = add(SettingsSection.MANUAL_INSTALL, Res.string.ext_manual_title)

        val appearancePalette = add(SettingsSection.THEME, Res.string.appearance_palette, Res.string.appearance_palette_hint, pref = ThemePalettePref)
        val appearanceMode = add(SettingsSection.THEME, Res.string.appearance_mode, pref = ThemeModePref)
        val appearanceInterface = add(SettingsSection.LAYOUT, Res.string.appearance_interface, Res.string.appearance_interface_hint, pref = UiLayoutPref)
        val libraryStart = add(SettingsSection.LAYOUT, Res.string.library_start, Res.string.library_start_hint, pref = StartSectionPref)
        val closeMinimizes = add(SettingsSection.LAYOUT, Res.string.close_minimizes, searchOnly = Res.string.close_minimizes_hint, pref = CloseMinimizesPref)
        val appearanceScreenFeed = add(SettingsSection.LAYOUT, Res.string.appearance_screen_feed, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenHistory = add(SettingsSection.LAYOUT, Res.string.appearance_screen_history, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenDownloads = add(SettingsSection.LAYOUT, Res.string.appearance_screen_downloads, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenBrowse = add(SettingsSection.LAYOUT, Res.string.appearance_screen_browse, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenChannel = add(SettingsSection.LAYOUT, Res.string.appearance_screen_channel, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenRemotePlaylist = add(SettingsSection.LAYOUT, Res.string.appearance_screen_remote_playlist, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenPlaylists = add(SettingsSection.LAYOUT, Res.string.appearance_screen_playlists, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenPlaylist = add(SettingsSection.LAYOUT, Res.string.appearance_screen_playlist, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenSubscriptions = add(SettingsSection.LAYOUT, Res.string.appearance_screen_subscriptions, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenGroups = add(SettingsSection.LAYOUT, Res.string.appearance_screen_groups, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenSeries = add(SettingsSection.LAYOUT, Res.string.appearance_screen_series, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenSearch = add(SettingsSection.LAYOUT, Res.string.appearance_screen_search, searchOnly = Res.string.appearance_layout_hint)

        val a11yHighContrast = add(SettingsSection.ACCESSIBILITY, Res.string.a11y_high_contrast, Res.string.a11y_high_contrast_hint, pref = HighContrastPref)
        val a11yAnimations = add(SettingsSection.ACCESSIBILITY, Res.string.a11y_animations, Res.string.a11y_animations_hint, pref = AnimationsPref)
        val a11yCcCc = add(SettingsSection.ACCESSIBILITY, Res.string.a11y_cc_cc, searchOnly = Res.string.a11y_cc_cc_hint)
        val a11yCcIntensity = add(SettingsSection.ACCESSIBILITY, Res.string.a11y_cc_intensity, pref = ColorCorrectionIntensityPref)
        val a11yCcScope = add(SettingsSection.ACCESSIBILITY, Res.string.a11y_cc_scope, Res.string.a11y_cc_scope_hint, pref = ColorCorrectionScopePref)

        val appearanceImagesThumbnails = add(SettingsSection.IMAGES, Res.string.appearance_images_thumbnails, searchOnly = Res.string.appearance_images_hint, pref = imageQualityPref(ImageKind.THUMBNAIL))
        val appearanceImagesAvatars = add(SettingsSection.IMAGES, Res.string.appearance_images_avatars, searchOnly = Res.string.appearance_images_hint, pref = imageQualityPref(ImageKind.AVATAR))
        val appearanceImagesBanners = add(SettingsSection.IMAGES, Res.string.appearance_images_banners, searchOnly = Res.string.appearance_images_hint, pref = imageQualityPref(ImageKind.BANNER))
        val datasaverVideo = add(SettingsSection.METERED, Res.string.datasaver_video, Res.string.playback_quality_hint, pref = MeteredQualityPref)
        val datasaverAudio = add(SettingsSection.METERED, Res.string.datasaver_audio, Res.string.playback_audio_quality_hint, pref = MeteredAudioQualityPref)
        val datasaverImagesOff = add(SettingsSection.METERED, Res.string.datasaver_images_off, Res.string.datasaver_images_off_hint, pref = MeteredImagesOffPref)
        val appearanceImagesThumbnailsMetered = add(SettingsSection.METERED, Res.string.appearance_images_thumbnails, Res.string.appearance_images_hint, pref = meteredImagePref(ImageKind.THUMBNAIL))
        val appearanceImagesAvatarsMetered = add(SettingsSection.METERED, Res.string.appearance_images_avatars, Res.string.appearance_images_hint, pref = meteredImagePref(ImageKind.AVATAR))
        val appearanceImagesBannersMetered = add(SettingsSection.METERED, Res.string.appearance_images_banners, Res.string.appearance_images_hint, pref = meteredImagePref(ImageKind.BANNER))

        val lockSwitch = add(SettingsSection.APP_LOCK, Res.string.lock_switch, searchOnly = Res.string.lock_hint)
        val lockTimeout = add(SettingsSection.APP_LOCK, Res.string.lock_timeout, Res.string.lock_timeout_hint, pref = LockTimeoutPref)
        val lockChange = add(SettingsSection.APP_LOCK, Res.string.lock_change)
        val lockNow = add(SettingsSection.APP_LOCK, Res.string.lock_now, Res.string.lock_now_hint)
        val privacySearchHistory = add(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_history, Res.string.privacy_search_history_hint, pref = SearchHistoryPref)
        val privacySearchSuggestions = add(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_suggestions, Res.string.privacy_search_suggestions_hint, pref = SourceSuggestionsPref)
        val privacySearchClear = add(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_clear)

        val netProxy = add(SettingsSection.NETWORK, Res.string.net_proxy, searchOnly = Res.string.net_proxy_hint)
        val netDoh = add(SettingsSection.NETWORK, Res.string.net_doh, Res.string.net_doh_hint)
        val netDohFilter = add(SettingsSection.NETWORK, Res.string.net_doh_filter)
        val netDohUrl = add(SettingsSection.NETWORK, Res.string.net_doh_url, searchOnly = Res.string.net_doh_url_hint)
        val netTunnel = add(SettingsSection.NETWORK, Res.string.net_tunnel, Res.string.net_tunnel_hint, pref = TunnelOnPref)
        val netTunnelSource = add(SettingsSection.NETWORK, Res.string.net_tunnel_source, pref = TunnelSourcePref)
        val netTunnelProvider = add(SettingsSection.NETWORK, Res.string.net_tunnel_provider)
        val netTunnelAddMullvad = add(SettingsSection.NETWORK, Res.string.net_tunnel_add_mullvad, searchOnly = Res.string.net_tunnel_add_mullvad_hint)
        val netTunnelAddWindscribe = add(SettingsSection.NETWORK, Res.string.net_tunnel_add_windscribe, searchOnly = Res.string.net_tunnel_add_windscribe_hint)
        val netTunnelCountry = add(SettingsSection.NETWORK, Res.string.net_tunnel_country)
        val netTunnelCity = add(SettingsSection.NETWORK, Res.string.net_tunnel_city)
        val netTunnelFreePlan = add(SettingsSection.NETWORK, Res.string.net_tunnel_free_plan, Res.string.net_tunnel_free_plan_hint, pref = TunnelFreeOnlyPref)
        val netTunnelServers = add(SettingsSection.NETWORK, Res.string.net_tunnel_servers)
        val netTunnelImport = add(SettingsSection.NETWORK, Res.string.net_tunnel_import, searchOnly = Res.string.net_tunnel_import_hint)
        val netTunnelRotateVideo = add(SettingsSection.NETWORK, Res.string.net_tunnel_rotate_video, Res.string.net_tunnel_rotate_video_hint, pref = TunnelRotateVideoPref)
        val netTunnelRotateEvery = add(SettingsSection.NETWORK, Res.string.net_tunnel_rotate_every, Res.string.net_tunnel_rotate_every_hint, pref = TunnelRotateMinutesPref)
        val netTunnelRotateStart = add(SettingsSection.NETWORK, Res.string.net_tunnel_rotate_start, Res.string.net_tunnel_rotate_start_hint, pref = TunnelRotateStartPref)

        val devicesSync = add(SettingsSection.THIS_DEVICE, Res.string.devices_sync, Res.string.devices_sync_hint)
        val devicesReachable = add(SettingsSection.THIS_DEVICE, Res.string.devices_reachable, Res.string.devices_reachable_hint)
        val devicesBattery = add(SettingsSection.THIS_DEVICE, Res.string.devices_battery, searchOnly = Res.string.devices_battery_hint)
        val devicesBatteryHelp = add(SettingsSection.THIS_DEVICE, Res.string.devices_battery_help, Res.string.devices_battery_help_hint)
        val devicesNetwork = add(SettingsSection.THIS_DEVICE, Res.string.devices_network, Res.string.devices_network_hint, pref = SyncNetworkPolicyPref, androidOnly = true)
        val devicesNetworkWifi = add(SettingsSection.THIS_DEVICE, Res.string.devices_network_wifi, androidOnly = true)
        val devicesNetworkAdd = add(SettingsSection.THIS_DEVICE, Res.string.devices_network_add, androidOnly = true)
        val devicesNetworkVpn = add(SettingsSection.THIS_DEVICE, Res.string.devices_network_vpn, Res.string.devices_network_vpn_hint, pref = SyncWifiVpnPref, androidOnly = true)
        val devicesName = add(SettingsSection.THIS_DEVICE, Res.string.devices_name)
        val devicesPair = add(SettingsSection.THIS_DEVICE, Res.string.devices_pair, Res.string.devices_pair_hint)
        val syncNow = add(SettingsSection.THIS_DEVICE, Res.string.sync_now, Res.string.sync_now_hint)
        val syncPause = add(SettingsSection.THIS_DEVICE, Res.string.sync_pause, Res.string.sync_pause_hint)
        val devicesRelay = add(SettingsSection.THIS_DEVICE, Res.string.devices_relay, Res.string.devices_relay_hint, pref = RelayOnPref)
        val devicesAddresses = add(SettingsSection.THIS_DEVICE, Res.string.devices_addresses, searchOnly = Res.string.devices_addresses_hint)
        val devicesCheck = add(SettingsSection.THIS_DEVICE, Res.string.devices_check, searchOnly = Res.string.devices_check_hint)
        val devicesSectionPaired = add(SettingsSection.PAIRED_DEVICES, Res.string.devices_section_paired)
        val devicesSectionData = add(SettingsSection.SYNC_DATA, Res.string.devices_section_data, help = Res.string.sync_help)
        val syncTypeSettings = add(SettingsSection.SYNC_DATA, Res.string.sync_type_settings, Res.string.sync_type_settings_hint)
        val syncTypeSubscriptions = add(SettingsSection.SYNC_DATA, Res.string.sync_type_subscriptions, Res.string.sync_type_subscriptions_hint)
        val syncTypePlaylists = add(SettingsSection.SYNC_DATA, Res.string.sync_type_playlists, Res.string.sync_type_playlists_hint)
        val syncTypeHistory = add(SettingsSection.SYNC_DATA, Res.string.sync_type_history, Res.string.sync_type_history_hint)
        val syncTypeQueue = add(SettingsSection.SYNC_DATA, Res.string.sync_type_queue, Res.string.sync_type_queue_hint)
        val syncTypeExtensions = add(SettingsSection.SYNC_DATA, Res.string.sync_type_extensions, Res.string.sync_type_extensions_hint)
        val syncTypeFeed = add(SettingsSection.SYNC_DATA, Res.string.sync_type_feed, Res.string.sync_type_feed_hint)
        val syncTypeHandoff = add(SettingsSection.SYNC_DATA, Res.string.sync_type_handoff, Res.string.sync_type_handoff_hint)
        val firewallTitle = add(SettingsSection.CONNECTION, Res.string.firewall_title, searchOnly = Res.string.firewall_search_hint)

        val shortcuts: Map<Shortcut, Setting> = Shortcut.entries.associateWith { add(SettingsSection.SHORTCUTS, it.label) }

        val shortcutsResetAll = add(SettingsSection.SHORTCUTS, Res.string.shortcuts_reset_all, Res.string.shortcuts_reset_all_hint)

        val aboutChangelog = add(SettingsSection.ABOUT, Res.string.about_changelog, Res.string.about_changelog_hint)
        val aboutLicense = add(SettingsSection.ABOUT, Res.string.about_license, Res.string.about_license_hint)
        val aboutLibraries = add(SettingsSection.ABOUT, Res.string.about_libraries, Res.string.about_libraries_hint)
        val aboutSource = add(SettingsSection.ABOUT, Res.string.about_source)
        val diagnostics = add(SettingsSection.ABOUT, Res.string.diagnostics, Res.string.diagnostics_hint)
    }
}
