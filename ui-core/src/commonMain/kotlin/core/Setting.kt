package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.AnimationsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionIntensityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionScopePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CoverColoursPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.GesturesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.LayoutScreen
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.gesturePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.SaveThumbnailVariantsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupIntervalPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupSectionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookAlignmentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookColumnWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookCustomFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFlowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookFontPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookHyphenationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookLineSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookMarginsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookPagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookParagraphSpacingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookStatusBarPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookTextSizePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookThemePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchHistoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SourceSuggestionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredAudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeadersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.meteredImagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideUpNextPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchivePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DeleteReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAheadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitleLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeptLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TrustedLinkDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.AlsoNewPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.AutoCategoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFilterPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFreeOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateMinutesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateVideoPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelSourcePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AutoplayPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeepAwakePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MusicAudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NormalizeVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OpenSubtitleGroupsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.CropBordersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.GrayscalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.InvertColorsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageChipPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageDimPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageFitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderBackgroundPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderFullscreenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReaderOrientationPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SkipReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.SplitWidePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EpisodeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiVpnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentRatioPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSpacePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsRoutedOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSeriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiCommentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDailyLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDescriptionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiLengthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiMeteredPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_animations
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_animations_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_cc_cc
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_cc_cc_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_cc_intensity
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_cc_scope
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_cc_scope_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_high_contrast
import io.gitlab.marcosfariasdev.tyba.uicore.resources.a11y_high_contrast_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_changelog
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_changelog_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_libraries
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_libraries_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_license
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_license_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.about_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_comments
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_comments_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_daily_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_descriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_descriptions_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_entry
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_languages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_languages_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_max_length
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_metered
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_privacy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_provider
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_subtitles_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_titles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_titles_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_usage
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_use
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_use_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ai_what
import io.gitlab.marcosfariasdev.tyba.uicore.resources.aniskip_enable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.aniskip_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_cover_colours
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_cover_colours_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_images_avatars
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_images_banners
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_images_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_images_thumbnails
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_interface
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_interface_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_layout_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_palette
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_palette_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_browse
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_channel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_downloads
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_feed_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_groups
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_library
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_library_videos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_playlist
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_playlists
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_remote_playlist
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.appearance_screen_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_channel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_comments
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_explore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.autoload_search
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_alignment
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_column_width
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_defaults_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_flow
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_font
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_font_custom
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_font_custom_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_hyphenation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_hyphenation_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_line_spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_margins
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_paragraph_spacing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_size
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_status_bar
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_status_bar_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_theme
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cache_reuse_headers
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cache_reuse_headers_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cache_reuse_pages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.cache_reuse_pages_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.close_minimizes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.close_minimizes_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_add_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_add_feed_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto_interval
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto_keep
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto_sections
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_auto_sections_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_backup
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_backup_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_category_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_category_off_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_clear_categories
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_clear_categories_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_comics_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_csv
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_csv_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_group
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_group_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_newpipe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_export_newpipe_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_import
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_import_app
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_import_app_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_import_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_import_tracker
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_import_tracker_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_restore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.data_restore_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.datasaver_audio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.datasaver_images_off
import io.gitlab.marcosfariasdev.tyba.uicore.resources.datasaver_images_off_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.datasaver_video
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_enable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_random_frame
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_random_frame_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_thumbnail_server
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_thumbnails
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dearrow_titles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_addresses
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_addresses_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_battery
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_battery_help
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_battery_help_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_battery_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_check
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_check_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_name
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_network
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_network_add
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_network_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_network_vpn
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_network_vpn_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_network_wifi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_pair
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_pair_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_reachable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_reachable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_relay
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_relay_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_data
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_section_paired
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_sync
import io.gitlab.marcosfariasdev.tyba.uicore.resources.devices_sync_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.diagnostics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.diagnostics_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_comments
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_comments_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_explore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_explore_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_lives
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_lives_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_members_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_members_only_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_shorts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_shorts_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_up_next
import io.gitlab.marcosfariasdev.tyba.uicore.resources.distractions_up_next_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_ahead
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_ahead_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_archive
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_archive_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_cap
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_cap_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_delete_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_delete_read_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_location
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_quality
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_quality_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_removed_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_removed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_rules
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_rules_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_save_variants
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_save_variants_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_subtitle_languages
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_subtitles_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.dlset_wifi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_add_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_add_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_available_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_installed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_manual_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_no_repos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_repos_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ext_search_key
import io.gitlab.marcosfariasdev.tyba.uicore.resources.failed_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_also_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_also_new_setting_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_hide_finished
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_hide_finished_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_recent_window
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_recent_window_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_start_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.firewall_search_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.firewall_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.first_steps_hints
import io.gitlab.marcosfariasdev.tyba.uicore.resources.first_steps_hints_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.first_steps_intro
import io.gitlab.marcosfariasdev.tyba.uicore.resources.first_steps_intro_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_brightness
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_brightness_help
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_brightness_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_brightness_scope
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_brightness_scope_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_double_tap
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_double_tap_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_enabled
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_enabled_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_hold_speed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_hold_speed_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_minimize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_minimize_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_pinch_zoom
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_pinch_zoom_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_swipe_down
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_swipe_up
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_volume
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_volume_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_volume_scope
import io.gitlab.marcosfariasdev.tyba.uicore.resources.gestures_volume_scope_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.health_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.health_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_channels_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_words_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.hidden_words_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_keep
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_keep_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_per_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_per_source_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_source_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_source_keep
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_source_record
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_source_record_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_kept
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_kept_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_open_subtitles
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_open_subtitles_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_other
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_other_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_reading_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lang_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.library_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.library_start_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.links_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.links_trusted
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_change
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_now
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_now_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_switch
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_timeout
import io.gitlab.marcosfariasdev.tyba.uicore.resources.lock_timeout_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_filter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_url
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_doh_url_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_proxy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_proxy_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_add_mullvad
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_add_mullvad_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_add_windscribe
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_add_windscribe_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_city
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_country
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_free_plan
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_free_plan_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_import
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_import_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_provider
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_every
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_every_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_start_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_video
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_rotate_video_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_servers
import io.gitlab.marcosfariasdev.tyba.uicore.resources.net_tunnel_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_background_refresh
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_background_refresh_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_every
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_follows
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_follows_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_for
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_for_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_system
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_system_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_uploads
import io.gitlab.marcosfariasdev.tyba.uicore.resources.notify_uploads_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_audio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_audio_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_audio_quality
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_audio_quality_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_autoplay
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_autoplay_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_captions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_captions_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_keep_awake
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_keep_awake_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_music_audio_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_music_audio_only_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_normalize_volume
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_normalize_volume_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_pause_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_pause_history_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_quality
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_quality_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_skip_silence
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playback_skip_silence_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.privacy_search_clear
import io.gitlab.marcosfariasdev.tyba.uicore.resources.privacy_search_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.privacy_search_history_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.privacy_search_suggestions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.privacy_search_suggestions_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.rating_max
import io.gitlab.marcosfariasdev.tyba.uicore.resources.rating_max_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_background
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_chip_setting
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_chip_setting_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_crop_borders
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_crop_borders_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_defaults_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_dim
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_dim_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_first_alone
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_first_alone_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fullscreen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_fullscreen_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_gap
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_grayscale
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_grayscale_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_invert
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_invert_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_orientation
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_orientation_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_per_screen
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_section_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_skip_read
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_skip_read_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_split_wide
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_split_wide_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tap_zones
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_tap_zones_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_volume_keys
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_volume_keys_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_zoom_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_zoom_start_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.refresh_battery
import io.gitlab.marcosfariasdev.tyba.uicore.resources.refresh_battery_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ryd_enable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.ryd_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_keys_summary
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_keys_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.search_keys_trigger
import io.gitlab.marcosfariasdev.tyba.uicore.resources.secrets_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_per_group
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_per_group_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_per_group
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_per_group_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shows_each_extension
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shows_each_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shows_once_followed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shows_once_hidden
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shows_once_removed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_shows_once_server
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_accessibility
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_autoplay
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_changelog
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_diagnostics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_doh
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_first_steps_hints
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_hidden_words
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_hide_finished
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_keep_awake
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_language
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_library_start
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_mal
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_notify_follows
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_notify_system
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_pair
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_pause_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_proxy
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_refresh_battery
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_secrets
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_sfw
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_words_voice
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_mode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_mode_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_style
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sfw_style_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_reset_all
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_reset_all_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_order_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.source_order_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sponsorblock_enable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sponsorblock_enable_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_help
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_now
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_now_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_pause
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_pause_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_extensions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_extensions_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_feed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_feed_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_handoff
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_handoff_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_history
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_history_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_playlists
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_playlists_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_queue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_queue_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_settings
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_settings_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_subscriptions
import io.gitlab.marcosfariasdev.tyba.uicore.resources.sync_type_subscriptions_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.telegram_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.telegram_channels_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_on
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_on_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_ratio
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_ratio_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_routed_only
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_routed_only_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_space
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_space_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wifi
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_wifi_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_anilist
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_anilist_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_anilist_id
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_anilist_import
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_import_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_mal
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_mal_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_mal_id
import io.gitlab.marcosfariasdev.tyba.uicore.resources.trackers_mal_import
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_auto
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_auto_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_export_anime
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_export_anime_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_export_manga
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_export_manga_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_scale_book
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_scale_comic
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_scale_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_scale_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_scale_podcast
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_scale_video
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_channels
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_channels_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_rate_limit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_rate_limit_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_refresh_now
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_refresh_now_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_smart
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_smart_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_typing
import io.gitlab.marcosfariasdev.tyba.uicore.resources.voice_typing_hint
import org.jetbrains.compose.resources.StringResource

/**
 * A setting on the settings pages: the section it sits in and the string resources of its title and hint.
 * why: a row is written from a [Setting] and the search reads the same list, so a row cannot exist without being searchable; [id] is what a picked search result targets, so renaming a title keeps the link.
 * [pref]: the stored setting of a row that edits exactly one, so the row reads and writes it from the entry. A hint that the page does not show but the search still reads is [searchOnly]. [help]: the longer explanation behind a ? after the title,
 * which the search reads too. An entry titled as its section is that section's header, and its help goes after the header.
 * [words]: other names people search it by, never shown; its section has its own ([SettingsSection.words]).
 * [under]: the setting that decides whether the row shows, so the search says so and lands there while it does not; [note] says it where no one setting decides.
 */
class Setting private constructor(
    val section: SettingsSection,
    val title: StringResource,
    val hint: StringResource?,
    private val searchOnly: StringResource?,
    val help: StringResource?,
    /** The one [Pref] this row edits; null for an action, a navigation row or a row of several prefs. */
    val pref: Pref<*>?,
    /** Shown on Android only, so the search of the desktop and of iOS leaves it out. */
    val androidOnly: Boolean,
    private val desktopRow: Boolean,
    val words: StringResource?,
    val under: Setting?,
    val note: StringResource?,
    private val rowScope: PrefScope?,
    /** Whether the row stores its value elsewhere than the rest of its section and its page says so, so the section's own scope leaves it out. */
    private val apart: Boolean,
) {
    /** Whether the row's value stays on this device or syncs, as its [Pref] says; null for a row that stores nothing. */
    val scope: PrefScope? get() = pref?.scope ?: rowScope

    /** Whether the row stays on this device while its section syncs, the one case where a row says its scope itself. */
    val staysHere: Boolean get() = scope == PrefScope.DEVICE && scopeOf(section) == PrefScope.SYNCED

    /** Shown on the desktop only (the row, or its whole section), so Android's search leaves it out. */
    val desktopOnly: Boolean get() = desktopRow || section.desktopOnly

    /** Whether the platform ([desktop], [ios] or Android) draws this row, and so whether its search lists it. */
    fun shownOn(desktop: Boolean, ios: Boolean = isIos): Boolean = if (desktop) !androidOnly else !desktopOnly && !(ios && androidOnly)

    val id: String = "${section.name}/${title.key}"

    /** The [pref] as the type its row reads: a boolean for a switch, the choice's type for a choice. */
    // why: the settings of every type share one list, so a Setting holds its Pref without the type; the row that reads it names the type it wrote, and no check at run time can tell (erasure)
    @Suppress("UNCHECKED_CAST")
    fun <T> prefOf(): Pref<T> = checkNotNull(pref as Pref<T>?) { "$id carries no Pref" }

    /** The hint the search reads. */
    val searchHint: StringResource? get() = hint ?: searchOnly

    companion object {
        private val registry = mutableListOf<Setting>()

        private fun add(
            section: SettingsSection,
            title: StringResource,
            hint: StringResource? = null,
            searchOnly: StringResource? = null,
            help: StringResource? = null,
            pref: Pref<*>? = null,
            androidOnly: Boolean = false,
            desktopOnly: Boolean = false,
            words: StringResource? = null,
            under: Setting? = null,
            note: StringResource? = null,
            scope: PrefScope? = null,
            apart: Boolean = false,
        ) = Setting(section, title, hint, searchOnly, help, pref, androidOnly, desktopOnly, words, under, note, scope, apart).also { registry += it }

        /** Every setting. */
        val all: List<Setting> get() = registry

        /** The row of [service] in Settings. */
        fun tracker(service: TrackerService): Setting = when (service) {
            TrackerService.ANILIST -> trackersAnilist
            TrackerService.MAL -> trackersMal
        }

        /** The row of the person's own Client ID of [service], shown once there is one. */
        fun trackerId(service: TrackerService): Setting = when (service) {
            TrackerService.ANILIST -> trackersAnilistId
            TrackerService.MAL -> trackersMalId
        }

        /** The row that imports the lists of [service], shown while someone is signed in to it. */
        fun trackerImport(service: TrackerService): Setting = when (service) {
            TrackerService.ANILIST -> trackersAnilistImport
            TrackerService.MAL -> trackersMalImport
        }

        /** The entry for [section]'s own header, when the catalogue has one. */
        fun header(section: SettingsSection): Setting? = registry.firstOrNull { it.section == section && it.title == section.title }

        // why: read once every entry is registered; the rows ask for it on each composition
        private val scopes by lazy {
            registry.groupBy { it.section }.mapValues { (_, rows) -> rows.filterNot { it.apart }.mapNotNull { it.scope }.let { if (PrefScope.SYNCED in it) PrefScope.SYNCED else it.firstOrNull() } }
        }

        /**
         * What [section] says about where its settings apply: that they sync, with [staysHere] marking the rows that do not, or that all of them stay on this device.
         * Null for a section that stores nothing and for This device, whose title says it.
         */
        fun scopeOf(section: SettingsSection): PrefScope? = scopes[section].takeIf { section != SettingsSection.THIS_DEVICE }

        val playbackQuality = add(SettingsSection.QUALITY, CoreRes.string.playback_quality, CoreRes.string.playback_quality_hint, pref = QualityPref)
        val playbackAudioQuality = add(SettingsSection.QUALITY, CoreRes.string.playback_audio_quality, CoreRes.string.playback_audio_quality_hint, pref = AudioQualityPref)
        val playbackMusicAudioOnly = add(SettingsSection.QUALITY, CoreRes.string.playback_music_audio_only, CoreRes.string.playback_music_audio_only_hint, pref = MusicAudioOnlyPref)
        val playbackAutoplay = add(SettingsSection.QUALITY, CoreRes.string.playback_autoplay, CoreRes.string.playback_autoplay_hint, pref = AutoplayPref, words = CoreRes.string.settings_words_autoplay)
        val playbackSkipSilence = add(SettingsSection.QUALITY, CoreRes.string.playback_skip_silence, CoreRes.string.playback_skip_silence_hint, pref = SkipSilencePref)
        val playbackKeepAwake = add(SettingsSection.QUALITY, CoreRes.string.playback_keep_awake, CoreRes.string.playback_keep_awake_hint, pref = KeepAwakePref, words = CoreRes.string.settings_words_keep_awake)
        val playbackNormalizeVolume = add(SettingsSection.QUALITY, CoreRes.string.playback_normalize_volume, CoreRes.string.playback_normalize_volume_hint, pref = NormalizeVolumePref)
        val playbackPauseHistory = add(SettingsSection.HISTORY, CoreRes.string.playback_pause_history, CoreRes.string.playback_pause_history_hint, pref = HistoryPausedPref, words = CoreRes.string.settings_words_pause_history)
        val historyKeep = add(SettingsSection.HISTORY, CoreRes.string.history_keep, CoreRes.string.history_keep_hint, pref = HistoryKeepPref)
        val historyPerSource = add(SettingsSection.HISTORY, CoreRes.string.history_per_source, searchOnly = CoreRes.string.history_per_source_hint)
        val historySourceRecord = add(SettingsSection.HISTORY, CoreRes.string.history_source_record, CoreRes.string.history_source_record_hint, note = CoreRes.string.settings_shows_each_source)
        val historySourceKeep = add(SettingsSection.HISTORY, CoreRes.string.history_source_keep, CoreRes.string.history_keep_hint, note = CoreRes.string.settings_shows_each_source)
        val historySourceClear = add(SettingsSection.HISTORY, CoreRes.string.history_source_clear, note = CoreRes.string.settings_shows_each_source)
        val trackingAuto = add(SettingsSection.TRACKING, CoreRes.string.tracking_auto, CoreRes.string.tracking_auto_hint, pref = TrackSeriesPref)
        val trackingScaleVideo = add(SettingsSection.TRACKING, CoreRes.string.tracking_scale_video, CoreRes.string.tracking_scale_hint, pref = scoreScalePref(ContentType.VIDEO))
        val trackingScalePodcast = add(SettingsSection.TRACKING, CoreRes.string.tracking_scale_podcast, pref = scoreScalePref(ContentType.PODCAST))
        val trackingScaleMusic = add(SettingsSection.TRACKING, CoreRes.string.tracking_scale_music, pref = scoreScalePref(ContentType.MUSIC))
        val trackingScaleComic = add(SettingsSection.TRACKING, CoreRes.string.tracking_scale_comic, pref = scoreScalePref(ContentType.COMIC))
        val trackingScaleBook = add(SettingsSection.TRACKING, CoreRes.string.tracking_scale_book, pref = scoreScalePref(ContentType.BOOK))
        val trackingExportAnime = add(SettingsSection.TRACKING, CoreRes.string.tracking_export_anime, CoreRes.string.tracking_export_anime_hint)
        val trackingExportManga = add(SettingsSection.TRACKING, CoreRes.string.tracking_export_manga, CoreRes.string.tracking_export_manga_hint)
        val gesturesEnabled = add(SettingsSection.GESTURES, CoreRes.string.gestures_enabled, CoreRes.string.gestures_enabled_hint, pref = GesturesPref)
        val gesturesSwipeUp = add(SettingsSection.GESTURES, CoreRes.string.gestures_swipe_up, pref = gesturePref(Gesture.SWIPE_UP_FULLSCREEN))
        val gesturesSwipeDown = add(SettingsSection.GESTURES, CoreRes.string.gestures_swipe_down, pref = gesturePref(Gesture.SWIPE_DOWN_EXIT_FULLSCREEN))
        val gesturesMinimize = add(SettingsSection.GESTURES, CoreRes.string.gestures_minimize, CoreRes.string.gestures_minimize_hint, pref = gesturePref(Gesture.SWIPE_DOWN_MINIMIZE))
        val gesturesBrightness = add(SettingsSection.GESTURES, CoreRes.string.gestures_brightness, CoreRes.string.gestures_brightness_hint, help = CoreRes.string.gestures_brightness_help, pref = gesturePref(Gesture.DRAG_BRIGHTNESS))
        val gesturesVolume = add(SettingsSection.GESTURES, CoreRes.string.gestures_volume, CoreRes.string.gestures_volume_hint, pref = gesturePref(Gesture.DRAG_VOLUME))
        val gesturesVolumeScope = add(SettingsSection.GESTURES, CoreRes.string.gestures_volume_scope, CoreRes.string.gestures_volume_scope_hint, pref = SystemVolumePref, androidOnly = true)
        val gesturesBrightnessScope = add(SettingsSection.GESTURES, CoreRes.string.gestures_brightness_scope, CoreRes.string.gestures_brightness_scope_hint, pref = SystemBrightnessPref, androidOnly = true)
        val gesturesDoubleTap = add(SettingsSection.GESTURES, CoreRes.string.gestures_double_tap, CoreRes.string.gestures_double_tap_hint, pref = gesturePref(Gesture.DOUBLE_TAP_SEEK))
        val gesturesHoldSpeed = add(SettingsSection.GESTURES, CoreRes.string.gestures_hold_speed, CoreRes.string.gestures_hold_speed_hint, pref = gesturePref(Gesture.HOLD_SPEED))
        val gesturesPinchZoom = add(SettingsSection.GESTURES, CoreRes.string.gestures_pinch_zoom, CoreRes.string.gestures_pinch_zoom_hint, pref = gesturePref(Gesture.PINCH_ZOOM))
        val linksTitle = add(SettingsSection.LINKS, CoreRes.string.links_title, CoreRes.string.links_trusted, scope = TrustedLinkDomains.scope)

        val readerReading = add(SettingsSection.READER_READING, CoreRes.string.reader_tab_reading, help = CoreRes.string.reader_defaults_hint)
        val readerMode = add(SettingsSection.READER_READING, CoreRes.string.reader_mode, pref = ReadingModePref)
        val readerTapZones = add(SettingsSection.READER_READING, CoreRes.string.reader_tap_zones, CoreRes.string.reader_tap_zones_hint, pref = TapZonesPref)
        val readerSkipRead = add(SettingsSection.READER_READING, CoreRes.string.reader_skip_read, CoreRes.string.reader_skip_read_hint, pref = SkipReadPref)
        val readerVolumeKeys = add(SettingsSection.READER_READING, CoreRes.string.reader_volume_keys, CoreRes.string.reader_volume_keys_hint, pref = VolumeKeysPref, androidOnly = true)
        val readerOrientation = add(SettingsSection.READER_READING, CoreRes.string.reader_orientation, CoreRes.string.reader_orientation_hint, pref = ReaderOrientationPref, androidOnly = true)
        val readerPerGroup = add(SettingsSection.READER_READING, CoreRes.string.series_volume_per_group, CoreRes.string.series_volume_per_group_hint, pref = VolumeBlockPref)
        val readerGap = add(SettingsSection.READER_LAYOUT, CoreRes.string.reader_gap, pref = PageGapPref)
        val readerPerScreen = add(SettingsSection.READER_LAYOUT, CoreRes.string.reader_per_screen, pref = PagesPerScreenPref)
        val readerFit = add(SettingsSection.READER_LAYOUT, CoreRes.string.reader_fit, pref = PageFitPref)
        val readerZoomStart = add(SettingsSection.READER_LAYOUT, CoreRes.string.reader_zoom_start, CoreRes.string.reader_zoom_start_hint, pref = ZoomStartPref)
        val readerFirstAlone = add(SettingsSection.READER_LAYOUT, CoreRes.string.reader_first_alone, CoreRes.string.reader_first_alone_hint, pref = FirstPageAlonePref)
        val readerSplitWide = add(SettingsSection.READER_LAYOUT, CoreRes.string.reader_split_wide, CoreRes.string.reader_split_wide_hint, pref = SplitWidePagesPref)
        val readerCropBorders = add(SettingsSection.READER_LAYOUT, CoreRes.string.reader_crop_borders, CoreRes.string.reader_crop_borders_hint, pref = CropBordersPref)
        val readerBackground = add(SettingsSection.READER_DISPLAY, CoreRes.string.reader_background, pref = ReaderBackgroundPref)
        val readerPageChip = add(SettingsSection.READER_DISPLAY, CoreRes.string.reader_chip_setting, CoreRes.string.reader_chip_setting_hint, pref = PageChipPref)
        val readerGrayscale = add(SettingsSection.READER_DISPLAY, CoreRes.string.reader_grayscale, CoreRes.string.reader_grayscale_hint, pref = GrayscalePref)
        val readerInvert = add(SettingsSection.READER_DISPLAY, CoreRes.string.reader_invert, CoreRes.string.reader_invert_hint, pref = InvertColorsPref)
        val readerDim = add(SettingsSection.READER_DISPLAY, CoreRes.string.reader_dim, CoreRes.string.reader_dim_hint, pref = PageDimPref)
        val readerFullscreen = add(SettingsSection.READER_DISPLAY, CoreRes.string.reader_fullscreen, CoreRes.string.reader_fullscreen_hint, pref = ReaderFullscreenPref)
        val readerBooks = add(SettingsSection.READER_BOOKS, CoreRes.string.reader_section_books, help = CoreRes.string.book_defaults_hint)
        val bookFlow = add(SettingsSection.READER_BOOKS, CoreRes.string.book_flow, pref = BookFlowPref)
        val bookPagesPerScreen = add(SettingsSection.READER_BOOKS, CoreRes.string.reader_per_screen, pref = BookPagesPerScreenPref)
        val bookFont = add(SettingsSection.READER_BOOKS, CoreRes.string.book_font, pref = BookFontPref)
        val bookCustomFont = add(SettingsSection.READER_BOOKS, CoreRes.string.book_font_custom, CoreRes.string.book_font_custom_hint, pref = BookCustomFontPref)
        val bookSize = add(SettingsSection.READER_BOOKS, CoreRes.string.book_size, pref = BookTextSizePref)
        val bookAlignment = add(SettingsSection.READER_BOOKS, CoreRes.string.book_alignment, pref = BookAlignmentPref)
        val bookHyphenation = add(SettingsSection.READER_BOOKS, CoreRes.string.book_hyphenation, CoreRes.string.book_hyphenation_hint, pref = BookHyphenationPref, androidOnly = true)
        val bookLineSpacing = add(SettingsSection.READER_BOOKS, CoreRes.string.book_line_spacing, pref = BookLineSpacingPref)
        val bookParagraphSpacing = add(SettingsSection.READER_BOOKS, CoreRes.string.book_paragraph_spacing, pref = BookParagraphSpacingPref)
        val bookMargins = add(SettingsSection.READER_BOOKS, CoreRes.string.book_margins, pref = BookMarginsPref)
        val bookColumnWidth = add(SettingsSection.READER_BOOKS, CoreRes.string.book_column_width, pref = BookColumnWidthPref)
        val bookTheme = add(SettingsSection.READER_BOOKS, CoreRes.string.book_theme, pref = BookThemePref)
        val bookStatusBar = add(SettingsSection.READER_BOOKS, CoreRes.string.book_status_bar, CoreRes.string.book_status_bar_hint, pref = BookStatusBarPref)

        val langTitle = add(SettingsSection.ACCESSIBILITY, CoreRes.string.lang_title, CoreRes.string.lang_hint, scope = LanguagePref.scope, words = CoreRes.string.settings_words_language)
        val playbackAudio = add(SettingsSection.AUDIO, CoreRes.string.playback_audio, CoreRes.string.playback_audio_hint, scope = AudioLanguagePref.scope)
        val playbackCaptions = add(SettingsSection.CAPTIONS, CoreRes.string.playback_captions, CoreRes.string.playback_captions_hint, scope = CaptionsLanguagePref.scope)
        val keptLanguages = add(SettingsSection.TITLES, CoreRes.string.lang_kept, CoreRes.string.lang_kept_hint, scope = KeptLanguagesPref.scope)
        val openSubtitleGroups = add(SettingsSection.TITLES, CoreRes.string.lang_open_subtitles, CoreRes.string.lang_open_subtitles_hint, pref = OpenSubtitleGroupsPref)
        val otherLanguages = add(SettingsSection.TITLES, CoreRes.string.lang_other, CoreRes.string.lang_other_hint, scope = OtherLanguagesPref.scope)
        val aiEntry = add(SettingsSection.TITLES, CoreRes.string.ai_entry)
        val readingLanguages = add(SettingsSection.READING, CoreRes.string.lang_reading, CoreRes.string.lang_reading_hint, scope = ReadingLanguagesPref.scope)

        val distractionsShorts = add(SettingsSection.DISTRACTIONS, CoreRes.string.distractions_shorts, CoreRes.string.distractions_shorts_hint, pref = HideShortsPref)
        val distractionsLives = add(SettingsSection.DISTRACTIONS, CoreRes.string.distractions_lives, CoreRes.string.distractions_lives_hint, pref = HideLivesPref)
        val distractionsUpNext = add(SettingsSection.DISTRACTIONS, CoreRes.string.distractions_up_next, CoreRes.string.distractions_up_next_hint, pref = HideUpNextPref)
        val distractionsExplore = add(SettingsSection.DISTRACTIONS, CoreRes.string.distractions_explore, CoreRes.string.distractions_explore_hint, pref = HideExploreFeedsPref)
        val distractionsMembersOnly = add(SettingsSection.DISTRACTIONS, CoreRes.string.distractions_members_only, CoreRes.string.distractions_members_only_hint, pref = HideMembersOnlyPref)
        val ageRating = add(SettingsSection.RATING, CoreRes.string.rating_max, CoreRes.string.rating_max_hint, pref = MaxContentRatingPref)
        val sfwMode = add(SettingsSection.RATING, CoreRes.string.sfw_mode, CoreRes.string.sfw_mode_hint, pref = SfwModePref, under = ageRating, words = CoreRes.string.settings_words_sfw)
        val sfwStyle = add(SettingsSection.RATING, CoreRes.string.sfw_style, CoreRes.string.sfw_style_hint, pref = SfwStylePref, under = ageRating)
        val distractionsComments = add(SettingsSection.QUALITY, CoreRes.string.distractions_comments, CoreRes.string.distractions_comments_hint, pref = CommentsBelowPref)
        val hiddenWordsTitle = add(SettingsSection.DISTRACTIONS, CoreRes.string.hidden_words_title, CoreRes.string.hidden_words_hint, scope = HiddenWordsPref.scope, words = CoreRes.string.settings_words_hidden_words)
        val hiddenChannelsTitle = add(SettingsSection.DISTRACTIONS, CoreRes.string.hidden_channels_title, CoreRes.string.hidden_channels_hint, scope = HiddenChannelsPref.scope, note = CoreRes.string.settings_shows_once_hidden)

        val sponsorblockEnable = add(SettingsSection.SPONSORBLOCK, CoreRes.string.sponsorblock_enable, CoreRes.string.sponsorblock_enable_hint, pref = IntegrationSwitch.SPONSORBLOCK.pref)
        val dearrowEnable = add(SettingsSection.DEARROW, CoreRes.string.dearrow_enable, CoreRes.string.dearrow_enable_hint, pref = IntegrationSwitch.DEARROW.pref)
        val dearrowTitles = add(SettingsSection.DEARROW, CoreRes.string.dearrow_titles, pref = IntegrationSwitch.DEARROW_TITLES.pref)
        val dearrowThumbnails = add(SettingsSection.DEARROW, CoreRes.string.dearrow_thumbnails, pref = IntegrationSwitch.DEARROW_THUMBNAILS.pref)
        val dearrowRandomFrame = add(SettingsSection.DEARROW, CoreRes.string.dearrow_random_frame, CoreRes.string.dearrow_random_frame_hint, pref = IntegrationSwitch.DEARROW_RANDOM_FRAME.pref)
        val dearrowThumbnailServer = add(SettingsSection.DEARROW, CoreRes.string.dearrow_thumbnail_server)
        val rydEnable = add(SettingsSection.RYD, CoreRes.string.ryd_enable, CoreRes.string.ryd_enable_hint, pref = IntegrationSwitch.RYD.pref)
        val aniskipEnable = add(SettingsSection.ANISKIP, CoreRes.string.aniskip_enable, CoreRes.string.aniskip_enable_hint, pref = IntegrationSwitch.ANISKIP.pref)
        val aiUse = add(SettingsSection.AI, CoreRes.string.ai_use, CoreRes.string.ai_use_hint, pref = AiEnabledPref)
        val aiWhat = add(SettingsSection.AI, CoreRes.string.ai_what, under = aiUse)
        val aiLanguages = add(SettingsSection.AI, CoreRes.string.ai_languages, CoreRes.string.ai_languages_hint, under = aiUse)
        val aiProvider = add(SettingsSection.AI, CoreRes.string.ai_provider, under = aiUse)
        val aiHistory = add(SettingsSection.AI, CoreRes.string.ai_history, under = aiUse)
        val aiUsage = add(SettingsSection.AI, CoreRes.string.ai_usage, under = aiUse)
        val aiPrivacy = add(SettingsSection.AI, CoreRes.string.ai_privacy, under = aiUse)
        val aiTitles = add(SettingsSection.AI, CoreRes.string.ai_titles, CoreRes.string.ai_titles_hint, pref = AiTitlesPref, under = aiUse)
        val aiDescriptions = add(SettingsSection.AI, CoreRes.string.ai_descriptions, CoreRes.string.ai_descriptions_hint, pref = AiDescriptionsPref, under = aiUse)
        val aiComments = add(SettingsSection.AI, CoreRes.string.ai_comments, CoreRes.string.ai_comments_hint, pref = AiCommentsPref, under = aiUse)
        val aiSubtitles = add(SettingsSection.AI, CoreRes.string.ai_subtitles, CoreRes.string.ai_subtitles_hint, pref = AiSubtitlesPref, under = aiUse)
        val aiDailyLimit = add(SettingsSection.AI, CoreRes.string.ai_daily_limit, pref = AiDailyLimitPref)
        val aiMaxLength = add(SettingsSection.AI, CoreRes.string.ai_max_length, pref = AiLengthPref)
        val aiMetered = add(SettingsSection.AI, CoreRes.string.ai_metered, pref = AiMeteredPref)
        val voiceTyping = add(SettingsSection.AI, CoreRes.string.voice_typing, CoreRes.string.voice_typing_hint, pref = VoiceTypingPref, words = CoreRes.string.settings_words_voice)
        val trackersAnilist = add(SettingsSection.TRACKERS, CoreRes.string.trackers_anilist, CoreRes.string.trackers_anilist_hint, scope = trackerAccountPref(TrackerService.ANILIST).scope)
        val trackersAnilistId = add(SettingsSection.TRACKERS, CoreRes.string.trackers_anilist_id, under = trackersAnilist, scope = trackerClientIdPref(TrackerService.ANILIST).scope)
        val trackersAnilistImport = add(SettingsSection.TRACKERS, CoreRes.string.trackers_anilist_import, CoreRes.string.trackers_import_hint, under = trackersAnilist)
        val trackersMal = add(SettingsSection.TRACKERS, CoreRes.string.trackers_mal, CoreRes.string.trackers_mal_hint, scope = trackerAccountPref(TrackerService.MAL).scope, words = CoreRes.string.settings_words_mal)
        val trackersMalId = add(SettingsSection.TRACKERS, CoreRes.string.trackers_mal_id, under = trackersMal, scope = trackerClientIdPref(TrackerService.MAL).scope)
        val trackersMalImport = add(SettingsSection.TRACKERS, CoreRes.string.trackers_mal_import, CoreRes.string.trackers_import_hint, under = trackersMal)
        val telegram = add(SettingsSection.TELEGRAM, CoreRes.string.telegram_channels, CoreRes.string.telegram_channels_hint, scope = TelegramSessionPref.scope)

        val failedTitle = add(SettingsSection.SUBSCRIPTIONS, CoreRes.string.failed_title)
        val dataAddFeed = add(SettingsSection.SUBSCRIPTIONS, CoreRes.string.data_add_feed, CoreRes.string.data_add_feed_hint)
        val dataImport = add(SettingsSection.TRANSFER, CoreRes.string.data_import, CoreRes.string.data_import_hint)
        val dataExportGroup = add(SettingsSection.TRANSFER, CoreRes.string.data_export_group, CoreRes.string.data_export_group_hint)
        val dataExport = add(SettingsSection.TRANSFER, CoreRes.string.data_export, CoreRes.string.data_export_hint)
        val dataExportCsv = add(SettingsSection.TRANSFER, CoreRes.string.data_export_csv, CoreRes.string.data_export_csv_hint)
        val dataExportNewPipe = add(SettingsSection.TRANSFER, CoreRes.string.data_export_newpipe, CoreRes.string.data_export_newpipe_hint)
        val dataExportComics = add(SettingsSection.TRANSFER, CoreRes.string.data_export_comics, CoreRes.string.data_export_comics_hint)
        val dataCategoryMode = add(SettingsSection.SUBSCRIPTIONS, CoreRes.string.data_category_mode, searchOnly = CoreRes.string.data_category_off_hint, scope = AutoCategoryPref.scope)
        val dataClearCategories = add(SettingsSection.SUBSCRIPTIONS, CoreRes.string.data_clear_categories, CoreRes.string.data_clear_categories_hint)
        val dataBackup = add(SettingsSection.BACKUP, CoreRes.string.data_backup, CoreRes.string.data_backup_hint)
        val dataRestore = add(SettingsSection.BACKUP, CoreRes.string.data_restore, CoreRes.string.data_restore_hint)
        val dataImportApp = add(SettingsSection.BACKUP, CoreRes.string.data_import_app, CoreRes.string.data_import_app_hint)
        val dataImportTracker = add(SettingsSection.BACKUP, CoreRes.string.data_import_tracker, CoreRes.string.data_import_tracker_hint)
        val dataAuto = add(SettingsSection.BACKUP, CoreRes.string.data_auto, searchOnly = CoreRes.string.data_auto_hint, scope = AutoBackupFolderPref.scope)
        val dataAutoInterval = add(SettingsSection.BACKUP, CoreRes.string.data_auto_interval, pref = AutoBackupIntervalPref, under = dataAuto)
        val dataAutoKeep = add(SettingsSection.BACKUP, CoreRes.string.data_auto_keep, pref = AutoBackupKeepPref, under = dataAuto)
        val dataAutoSections = add(SettingsSection.BACKUP, CoreRes.string.data_auto_sections, CoreRes.string.data_auto_sections_hint, scope = AutoBackupSectionsPref.scope)

        val dlsetArchive = add(SettingsSection.ARCHIVE, CoreRes.string.dlset_archive, CoreRes.string.dlset_archive_hint, pref = ArchivePref)
        val dlsetCap = add(SettingsSection.ARCHIVE, CoreRes.string.dlset_cap, CoreRes.string.dlset_cap_hint, pref = ArchiveCapPref)
        val dlsetWifi = add(SettingsSection.ARCHIVE, CoreRes.string.dlset_wifi, pref = ArchiveWifiOnlyPref)
        val dlsetRules = add(SettingsSection.ARCHIVE, CoreRes.string.dlset_rules, CoreRes.string.dlset_rules_hint, scope = ArchiveRulesPref.scope)
        val dlsetRemoved = add(SettingsSection.ARCHIVE, CoreRes.string.dlset_removed_title, searchOnly = CoreRes.string.dlset_removed_hint, note = CoreRes.string.settings_shows_once_removed, scope = RemovedDownloadsPref.scope)
        val dlsetQuality = add(SettingsSection.MANUAL, CoreRes.string.dlset_quality, CoreRes.string.dlset_quality_hint, pref = DownloadQualityPref)
        val dlsetSaveVariants = add(SettingsSection.MANUAL, CoreRes.string.dlset_save_variants, CoreRes.string.dlset_save_variants_hint, pref = SaveThumbnailVariantsPref)
        val dlsetSubtitles = add(SettingsSection.DOWNLOAD_SUBTITLES, CoreRes.string.dlset_subtitles, CoreRes.string.dlset_subtitles_hint, pref = DownloadSubtitlesPref)
        val dlsetSubtitleLanguages = add(SettingsSection.DOWNLOAD_SUBTITLES, CoreRes.string.dlset_subtitle_languages, pref = DownloadSubtitleLanguagesPref)
        val dlsetAhead = add(SettingsSection.CHAPTERS, CoreRes.string.dlset_ahead, CoreRes.string.dlset_ahead_hint, pref = DownloadAheadPref)
        val dlsetDeleteRead = add(SettingsSection.CHAPTERS, CoreRes.string.dlset_delete_read, CoreRes.string.dlset_delete_read_hint, pref = DeleteReadPref)
        val dlsetLocation = add(SettingsSection.LOCATION, CoreRes.string.dlset_location, scope = DownloadLocationPref.scope)

        val notifyUploads = add(SettingsSection.NOTIFICATIONS, CoreRes.string.notify_uploads, CoreRes.string.notify_uploads_hint, pref = NewUploadsPref)
        val notifySystem = add(SettingsSection.NOTIFICATIONS, CoreRes.string.notify_system, CoreRes.string.notify_system_hint, androidOnly = true, words = CoreRes.string.settings_words_notify_system)
        val notifyFor = add(SettingsSection.NOTIFICATIONS, CoreRes.string.notify_for, CoreRes.string.notify_for_hint, pref = NotifyForPref, under = notifyUploads)
        val notifyFollows = add(SettingsSection.NOTIFICATIONS, CoreRes.string.notify_follows, CoreRes.string.notify_follows_hint, words = CoreRes.string.settings_words_notify_follows)
        val updatesRefreshNow = add(SettingsSection.UPDATES_SMART, CoreRes.string.updates_refresh_now, CoreRes.string.updates_refresh_now_hint)
        val notifyBackgroundRefresh = add(SettingsSection.UPDATES_SMART, CoreRes.string.notify_background_refresh, CoreRes.string.notify_background_refresh_hint, pref = BackgroundRefreshPref)
        val notifyEvery = add(SettingsSection.UPDATES_SMART, CoreRes.string.notify_every, pref = BackgroundCheckPref)
        val refreshBattery = add(SettingsSection.UPDATES_SMART, CoreRes.string.refresh_battery, CoreRes.string.refresh_battery_hint, androidOnly = true, words = CoreRes.string.settings_words_refresh_battery, under = notifyBackgroundRefresh)
        val updatesSmart = add(SettingsSection.UPDATES_SMART, CoreRes.string.updates_smart, CoreRes.string.updates_smart_hint, pref = SmartUpdatesPref)
        val autoloadFeed = add(SettingsSection.AUTOLOAD, CoreRes.string.autoload_feed, searchOnly = CoreRes.string.autoload_hint, pref = autoloadPref(AutoloadList.FEED))
        val autoloadComments = add(SettingsSection.AUTOLOAD, CoreRes.string.autoload_comments, searchOnly = CoreRes.string.autoload_hint, pref = autoloadPref(AutoloadList.COMMENTS))
        val autoloadSearch = add(SettingsSection.AUTOLOAD, CoreRes.string.autoload_search, searchOnly = CoreRes.string.autoload_hint, pref = autoloadPref(AutoloadList.SEARCH))
        val autoloadChannel = add(SettingsSection.AUTOLOAD, CoreRes.string.autoload_channel, searchOnly = CoreRes.string.autoload_hint, pref = autoloadPref(AutoloadList.CHANNEL))
        val autoloadExplore = add(SettingsSection.AUTOLOAD, CoreRes.string.autoload_explore, searchOnly = CoreRes.string.autoload_hint, pref = autoloadPref(AutoloadList.EXPLORE))
        val cacheReusePages = add(SettingsSection.UPDATES_SMART, CoreRes.string.cache_reuse_pages, CoreRes.string.cache_reuse_pages_hint, pref = ReusePagesPref)
        val cacheReuseHeaders = add(SettingsSection.UPDATES_SMART, CoreRes.string.cache_reuse_headers, CoreRes.string.cache_reuse_headers_hint, pref = ReuseHeadersPref)

        val searchKeysTitle = add(SettingsSection.SEARCH_KEYS, CoreRes.string.search_keys_title, CoreRes.string.search_keys_summary)
        val searchKeysTrigger = add(SettingsSection.SEARCH_KEYS, CoreRes.string.search_keys_trigger, pref = SearchTriggerPref)
        val extHealthTitle = add(SettingsSection.HEALTH, CoreRes.string.health_title, CoreRes.string.health_hint)
        val updatesChannels = add(SettingsSection.HEALTH, CoreRes.string.updates_channels, CoreRes.string.updates_channels_hint, note = CoreRes.string.settings_shows_once_followed)

        // why: each extension stores its own limit under its id, and all of them have the one scope
        val updatesRateLimit = add(SettingsSection.HEALTH, CoreRes.string.updates_rate_limit, CoreRes.string.updates_rate_limit_hint, note = CoreRes.string.settings_shows_once_followed, scope = rateLimitPref("").scope)
        val extInstalledTitle = add(SettingsSection.INSTALLED, CoreRes.string.ext_installed_title)

        // why: a search key is edited on its extension's page, so a search for it opens the Installed list
        val extSearchKey = add(SettingsSection.INSTALLED, CoreRes.string.ext_search_key, searchOnly = CoreRes.string.search_keys_summary, note = CoreRes.string.settings_shows_each_extension)
        val sourceOrderTitle = add(SettingsSection.SOURCE_ORDER, CoreRes.string.source_order_title, searchOnly = CoreRes.string.source_order_hint, scope = SourceOrderPref.scope)
        val extReposTitle = add(SettingsSection.REPOS, CoreRes.string.ext_repos_title, CoreRes.string.ext_no_repos)
        val extAddTitle = add(SettingsSection.AVAILABLE, CoreRes.string.ext_add_title, CoreRes.string.ext_add_hint)
        val extAvailableTitle = add(SettingsSection.AVAILABLE, CoreRes.string.ext_available_title)
        val extManualTitle = add(SettingsSection.MANUAL_INSTALL, CoreRes.string.ext_manual_title)

        val appearancePalette = add(SettingsSection.THEME, CoreRes.string.appearance_palette, CoreRes.string.appearance_palette_hint, pref = ThemePalettePref)

        val appearanceCoverColours = add(SettingsSection.THEME, CoreRes.string.appearance_cover_colours, CoreRes.string.appearance_cover_colours_hint, pref = CoverColoursPref)

        // why: one of the theme's previews, so it is listed with them; it alone syncs, and the line under the previews says so
        val a11yHighContrast = add(SettingsSection.THEME, CoreRes.string.a11y_high_contrast, CoreRes.string.a11y_high_contrast_hint, pref = HighContrastPref, words = CoreRes.string.settings_words_accessibility, apart = true)
        val appearanceMode = add(SettingsSection.THEME, CoreRes.string.appearance_mode, pref = ThemeModePref, words = CoreRes.string.settings_words_mode)
        val appearanceInterface = add(SettingsSection.LAYOUT, CoreRes.string.appearance_interface, CoreRes.string.appearance_interface_hint, pref = UiLayoutPref)
        val feedStart = add(SettingsSection.FEED, CoreRes.string.feed_start, CoreRes.string.feed_start_hint, pref = FeedStartPref)
        val feedRecentWindow = add(SettingsSection.FEED, CoreRes.string.feed_recent_window, CoreRes.string.feed_recent_window_hint, pref = RecentWindowPref)
        val feedHideFinished = add(SettingsSection.FEED, CoreRes.string.feed_hide_finished, CoreRes.string.feed_hide_finished_hint, pref = HideWatchedPref, words = CoreRes.string.settings_words_hide_finished)
        val feedAlsoNew = add(SettingsSection.FEED, CoreRes.string.feed_also_new, CoreRes.string.feed_also_new_setting_hint, pref = AlsoNewPref)
        val libraryStart = add(SettingsSection.LIBRARY, CoreRes.string.library_start, CoreRes.string.library_start_hint, pref = StartSectionPref, words = CoreRes.string.settings_words_library_start)
        val closeMinimizes = add(SettingsSection.LAYOUT, CoreRes.string.close_minimizes, searchOnly = CoreRes.string.close_minimizes_hint, pref = CloseMinimizesPref, desktopOnly = true)
        val seriesEpisodesPerGroup = add(SettingsSection.LIBRARY, CoreRes.string.series_season_per_group, CoreRes.string.series_season_per_group_hint, pref = EpisodeBlockPref)
        val appearanceScreenFeed = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_feed, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.FEED.pref.scope)
        val appearanceScreenFeedComics = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_feed_comics, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.FEED_COMICS.pref.scope)
        val appearanceScreenHistory = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_history, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.HISTORY.pref.scope)
        val appearanceScreenDownloads = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_downloads, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.DOWNLOADS.pref.scope)
        val appearanceScreenBrowse = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_browse, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.BROWSE.pref.scope)
        val appearanceScreenChannel = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_channel, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.CHANNEL.pref.scope)
        val appearanceScreenRemotePlaylist = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_remote_playlist, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.REMOTE_PLAYLIST.pref.scope)
        val appearanceScreenPlaylists = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_playlists, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.PLAYLISTS.pref.scope)
        val appearanceScreenPlaylist = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_playlist, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.PLAYLIST.pref.scope)
        val appearanceScreenSubscriptions = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_subscriptions, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.SUBSCRIPTIONS.pref.scope)
        val appearanceScreenGroups = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_groups, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.GROUPS.pref.scope)
        val appearanceScreenSeries = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_series, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.SERIES.pref.scope)
        val appearanceScreenSearch = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_search, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.SEARCH.pref.scope)
        val appearanceScreenLibrary = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_library, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.LIBRARY.pref.scope)
        val appearanceScreenLibraryVideos = add(SettingsSection.SCREEN_LAYOUTS, CoreRes.string.appearance_screen_library_videos, searchOnly = CoreRes.string.appearance_layout_hint, scope = LayoutScreen.LIBRARY_VIDEOS.pref.scope)

        val a11yAnimations = add(SettingsSection.ACCESSIBILITY, CoreRes.string.a11y_animations, CoreRes.string.a11y_animations_hint, pref = AnimationsPref)
        val a11yCcCc = add(SettingsSection.ACCESSIBILITY, CoreRes.string.a11y_cc_cc, searchOnly = CoreRes.string.a11y_cc_cc_hint, scope = ColorCorrectionPref.scope)
        val a11yCcIntensity = add(SettingsSection.ACCESSIBILITY, CoreRes.string.a11y_cc_intensity, pref = ColorCorrectionIntensityPref, under = a11yCcCc)
        val a11yCcScope = add(SettingsSection.ACCESSIBILITY, CoreRes.string.a11y_cc_scope, CoreRes.string.a11y_cc_scope_hint, pref = ColorCorrectionScopePref, under = a11yCcCc)

        val appearanceImagesThumbnails = add(SettingsSection.IMAGES, CoreRes.string.appearance_images_thumbnails, searchOnly = CoreRes.string.appearance_images_hint, pref = imageQualityPref(ImageKind.THUMBNAIL))
        val appearanceImagesAvatars = add(SettingsSection.IMAGES, CoreRes.string.appearance_images_avatars, searchOnly = CoreRes.string.appearance_images_hint, pref = imageQualityPref(ImageKind.AVATAR))
        val appearanceImagesBanners = add(SettingsSection.IMAGES, CoreRes.string.appearance_images_banners, searchOnly = CoreRes.string.appearance_images_hint, pref = imageQualityPref(ImageKind.BANNER))
        val datasaverVideo = add(SettingsSection.METERED, CoreRes.string.datasaver_video, CoreRes.string.playback_quality_hint, pref = MeteredQualityPref)
        val datasaverAudio = add(SettingsSection.METERED, CoreRes.string.datasaver_audio, CoreRes.string.playback_audio_quality_hint, pref = MeteredAudioQualityPref)
        val datasaverImagesOff = add(SettingsSection.METERED, CoreRes.string.datasaver_images_off, CoreRes.string.datasaver_images_off_hint, pref = MeteredImagesOffPref)
        val appearanceImagesThumbnailsMetered = add(SettingsSection.METERED, CoreRes.string.appearance_images_thumbnails, CoreRes.string.appearance_images_hint, pref = meteredImagePref(ImageKind.THUMBNAIL))
        val appearanceImagesAvatarsMetered = add(SettingsSection.METERED, CoreRes.string.appearance_images_avatars, CoreRes.string.appearance_images_hint, pref = meteredImagePref(ImageKind.AVATAR))
        val appearanceImagesBannersMetered = add(SettingsSection.METERED, CoreRes.string.appearance_images_banners, CoreRes.string.appearance_images_hint, pref = meteredImagePref(ImageKind.BANNER))

        val torrentsOn = add(SettingsSection.TORRENTS, CoreRes.string.torrents_on, CoreRes.string.torrents_on_hint, pref = TorrentsOnPref)
        val torrentsRoutedOnly = add(SettingsSection.TORRENTS, CoreRes.string.torrents_routed_only, CoreRes.string.torrents_routed_only_hint, pref = TorrentsRoutedOnlyPref)
        val torrentsWifi = add(SettingsSection.TORRENTS, CoreRes.string.torrents_wifi, CoreRes.string.torrents_wifi_hint, pref = TorrentsWifiOnlyPref)
        val torrentsSpace = add(SettingsSection.TORRENTS, CoreRes.string.torrents_space, CoreRes.string.torrents_space_hint, pref = TorrentSpacePref)
        val torrentsRatio = add(SettingsSection.TORRENTS, CoreRes.string.torrents_ratio, CoreRes.string.torrents_ratio_hint, pref = TorrentRatioPref)

        val lockSwitch = add(SettingsSection.APP_LOCK, CoreRes.string.lock_switch, searchOnly = CoreRes.string.lock_hint, scope = AppLockPref.scope)
        val lockTimeout = add(SettingsSection.APP_LOCK, CoreRes.string.lock_timeout, CoreRes.string.lock_timeout_hint, pref = LockTimeoutPref, under = lockSwitch)
        val lockChange = add(SettingsSection.APP_LOCK, CoreRes.string.lock_change, under = lockSwitch)
        val lockNow = add(SettingsSection.APP_LOCK, CoreRes.string.lock_now, CoreRes.string.lock_now_hint, under = lockSwitch)
        val secrets = add(SettingsSection.APP_LOCK, CoreRes.string.secrets_title, words = CoreRes.string.settings_words_secrets)
        val privacySearchHistory = add(SettingsSection.SEARCH_PRIVACY, CoreRes.string.privacy_search_history, CoreRes.string.privacy_search_history_hint, pref = SearchHistoryPref)
        val privacySearchSuggestions = add(SettingsSection.SEARCH_PRIVACY, CoreRes.string.privacy_search_suggestions, CoreRes.string.privacy_search_suggestions_hint, pref = SourceSuggestionsPref)
        val privacySearchClear = add(SettingsSection.SEARCH_PRIVACY, CoreRes.string.privacy_search_clear)

        val netProxy = add(SettingsSection.NETWORK, CoreRes.string.net_proxy, searchOnly = CoreRes.string.net_proxy_hint, scope = ProxyPref.scope, words = CoreRes.string.settings_words_proxy)
        val netDoh = add(SettingsSection.NETWORK, CoreRes.string.net_doh, CoreRes.string.net_doh_hint, scope = DohPref.scope, words = CoreRes.string.settings_words_doh)
        val netDohFilter = add(SettingsSection.NETWORK, CoreRes.string.net_doh_filter, scope = DohPref.scope, under = netDoh)
        val netDohUrl = add(SettingsSection.NETWORK, CoreRes.string.net_doh_url, searchOnly = CoreRes.string.net_doh_url_hint, scope = DohUrlPref.scope, under = netDoh)
        val netTunnel = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel, CoreRes.string.net_tunnel_hint, pref = TunnelOnPref)
        val netTunnelSource = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_source, pref = TunnelSourcePref, note = CoreRes.string.settings_shows_once_server)
        val netTunnelProvider = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_provider, scope = TunnelProviderPref.scope, note = CoreRes.string.settings_shows_once_server)
        val netTunnelAddMullvad = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_add_mullvad, searchOnly = CoreRes.string.net_tunnel_add_mullvad_hint)
        val netTunnelAddWindscribe = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_add_windscribe, searchOnly = CoreRes.string.net_tunnel_add_windscribe_hint)
        val netTunnelCountry = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_country, scope = TunnelFilterPref.scope, note = CoreRes.string.settings_shows_once_server)
        val netTunnelCity = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_city, scope = TunnelFilterPref.scope, note = CoreRes.string.settings_shows_once_server)
        val netTunnelFreePlan = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_free_plan, CoreRes.string.net_tunnel_free_plan_hint, pref = TunnelFreeOnlyPref, note = CoreRes.string.settings_shows_once_server)
        val netTunnelServers = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_servers, scope = TunnelServersPref.scope, note = CoreRes.string.settings_shows_once_server)
        val netTunnelImport = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_import, searchOnly = CoreRes.string.net_tunnel_import_hint)
        val netTunnelRotateVideo = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_rotate_video, CoreRes.string.net_tunnel_rotate_video_hint, pref = TunnelRotateVideoPref)
        val netTunnelRotateEvery = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_rotate_every, CoreRes.string.net_tunnel_rotate_every_hint, pref = TunnelRotateMinutesPref)
        val netTunnelRotateStart = add(SettingsSection.WIREGUARD, CoreRes.string.net_tunnel_rotate_start, CoreRes.string.net_tunnel_rotate_start_hint, pref = TunnelRotateStartPref)

        val devicesSync = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_sync, CoreRes.string.devices_sync_hint)
        val devicesReachable = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_reachable, CoreRes.string.devices_reachable_hint, androidOnly = true)
        val devicesBattery = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_battery, searchOnly = CoreRes.string.devices_battery_hint, androidOnly = true, under = devicesReachable)
        val devicesBatteryHelp = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_battery_help, CoreRes.string.devices_battery_help_hint, androidOnly = true, under = devicesReachable)
        val devicesNetwork = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_network, CoreRes.string.devices_network_hint, pref = SyncNetworkPolicyPref, androidOnly = true)
        val devicesNetworkWifi = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_network_wifi, androidOnly = true, under = devicesNetwork)
        val devicesNetworkAdd = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_network_add, androidOnly = true, under = devicesNetwork)
        val devicesNetworkVpn = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_network_vpn, CoreRes.string.devices_network_vpn_hint, pref = SyncWifiVpnPref, androidOnly = true, under = devicesNetwork)
        val devicesName = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_name)
        val devicesPair = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_pair, CoreRes.string.devices_pair_hint, under = devicesSync, words = CoreRes.string.settings_words_pair)
        val syncNow = add(SettingsSection.THIS_DEVICE, CoreRes.string.sync_now, CoreRes.string.sync_now_hint, under = devicesSync)
        val syncPause = add(SettingsSection.THIS_DEVICE, CoreRes.string.sync_pause, CoreRes.string.sync_pause_hint, under = devicesSync)
        val devicesRelay = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_relay, CoreRes.string.devices_relay_hint, pref = RelayOnPref)
        val devicesAddresses = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_addresses, searchOnly = CoreRes.string.devices_addresses_hint, under = devicesSync)
        val devicesCheck = add(SettingsSection.THIS_DEVICE, CoreRes.string.devices_check, searchOnly = CoreRes.string.devices_check_hint, under = devicesSync)
        val devicesSectionPaired = add(SettingsSection.PAIRED_DEVICES, CoreRes.string.devices_section_paired)
        val devicesSectionData = add(SettingsSection.SYNC_DATA, CoreRes.string.devices_section_data, help = CoreRes.string.sync_help)
        val syncTypeSettings = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_settings, CoreRes.string.sync_type_settings_hint, scope = PrefScope.DEVICE)
        val syncTypeSubscriptions = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_subscriptions, CoreRes.string.sync_type_subscriptions_hint, scope = PrefScope.DEVICE)
        val syncTypePlaylists = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_playlists, CoreRes.string.sync_type_playlists_hint, scope = PrefScope.DEVICE)
        val syncTypeHistory = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_history, CoreRes.string.sync_type_history_hint, scope = PrefScope.DEVICE)
        val syncTypeQueue = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_queue, CoreRes.string.sync_type_queue_hint, scope = PrefScope.DEVICE)
        val syncTypeExtensions = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_extensions, CoreRes.string.sync_type_extensions_hint, scope = PrefScope.DEVICE)
        val syncTypeFeed = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_feed, CoreRes.string.sync_type_feed_hint, scope = PrefScope.DEVICE)
        val syncTypeHandoff = add(SettingsSection.SYNC_DATA, CoreRes.string.sync_type_handoff, CoreRes.string.sync_type_handoff_hint, scope = PrefScope.DEVICE)
        val firewallTitle = add(SettingsSection.CONNECTION, CoreRes.string.firewall_title, searchOnly = CoreRes.string.firewall_search_hint)

        val shortcuts: Map<Shortcut, Setting> = Shortcut.entries.associateWith { add(SettingsSection.SHORTCUTS, it.label) }

        val shortcutsResetAll = add(SettingsSection.SHORTCUTS, CoreRes.string.shortcuts_reset_all, CoreRes.string.shortcuts_reset_all_hint, scope = ShortcutsPref.scope)

        val firstStepsIntro = add(SettingsSection.FIRST_STEPS, CoreRes.string.first_steps_intro, CoreRes.string.first_steps_intro_hint, scope = PrefScope.DEVICE)
        val firstStepsHints = add(SettingsSection.FIRST_STEPS, CoreRes.string.first_steps_hints, CoreRes.string.first_steps_hints_hint, scope = PrefScope.DEVICE, words = CoreRes.string.settings_words_first_steps_hints)
        val aboutChangelog = add(SettingsSection.ABOUT, CoreRes.string.about_changelog, CoreRes.string.about_changelog_hint, words = CoreRes.string.settings_words_changelog)
        val aboutLicense = add(SettingsSection.ABOUT, CoreRes.string.about_license, CoreRes.string.about_license_hint)
        val aboutLibraries = add(SettingsSection.ABOUT, CoreRes.string.about_libraries, CoreRes.string.about_libraries_hint)
        val aboutSource = add(SettingsSection.ABOUT, CoreRes.string.about_source)
        val diagnostics = add(SettingsSection.ABOUT, CoreRes.string.diagnostics, CoreRes.string.diagnostics_hint, words = CoreRes.string.settings_words_diagnostics)
    }
}
