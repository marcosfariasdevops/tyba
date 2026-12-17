package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.AnimationsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionIntensityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ColorCorrectionScopePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.Gesture
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.GesturesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.HighContrastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemBrightnessPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.SystemVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemeModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.ThemePalettePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.UiLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.gesturePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.SaveThumbnailVariantsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupIntervalPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupKeepPref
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideUpNextPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchivePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DeleteReadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadAheadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiVpnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSeriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.library.StartSectionPref
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_animations
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_animations_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_cc
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_cc_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_intensity
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_scope
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_cc_scope_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_high_contrast
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.a11y_high_contrast_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_changelog
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_changelog_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_libraries
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_libraries_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_license
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_license_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.about_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_enable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.aniskip_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images_avatars
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images_banners
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_images_thumbnails
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_interface
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_interface_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_layout_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_palette
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_palette_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_browse
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_downloads
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_feed_comics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_groups
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_history
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_playlist
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_playlists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_remote_playlist
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_series
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.appearance_screen_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_channel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_comments
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_explore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.autoload_search
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_alignment
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_column_width
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_defaults_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_flow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_font_custom_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_hyphenation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_hyphenation_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_line_spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_margins
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_paragraph_spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_size
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_status_bar
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_status_bar_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_theme
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_headers
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_headers_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_pages
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.cache_reuse_pages_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.close_minimizes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.close_minimizes_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_add_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_add_feed_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto_interval
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto_keep
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto_sections
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_auto_sections_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_backup_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_category_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_category_off_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_clear_categories
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_clear_categories_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_export
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_export_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_import
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_import_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.data_restore_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_audio
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_images_off
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_images_off_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.datasaver_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_enable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_random_frame
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_random_frame_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_thumbnail_server
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_thumbnails
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dearrow_titles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_addresses
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_addresses_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery_help_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_battery_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_check
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_check_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_name
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_add
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_vpn
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_vpn_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_network_wifi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_pair
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_pair_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_reachable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_reachable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relay
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_relay_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_data
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_section_paired
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_sync
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.devices_sync_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.diagnostics
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.diagnostics_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_comments
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_comments_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_explore
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_explore_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_lives
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_lives_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_members_only
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_members_only_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_shorts
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_shorts_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_up_next
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.distractions_up_next_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_ahead
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_ahead_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_archive
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_archive_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_cap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_cap_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_delete_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_delete_read_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_location
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_quality
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_quality_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_removed_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_removed_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_rules
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_rules_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_save_variants
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_save_variants_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.dlset_wifi
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_add_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_available_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_installed_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_no_repos
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_repos_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_search_key
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.failed_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_start
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.feed_start_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_search_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.firewall_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_brightness
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_brightness_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_brightness_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_brightness_scope
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_brightness_scope_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_double_tap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_double_tap_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_enabled
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_enabled_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_hold_speed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_hold_speed_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_minimize
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_minimize_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_pinch_zoom
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_pinch_zoom_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_swipe_down
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_swipe_up
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_volume_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_volume_scope
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.gestures_volume_scope_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_channels_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_channels_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.hidden_words_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_keep_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_per_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_per_source_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_source_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_source_keep
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_source_record
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_source_record_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_kept
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_kept_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_other
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_other_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_reading_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lang_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_start
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_start_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.links_trusted
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_change
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_now_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_switch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.lock_timeout_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_doh
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_doh_filter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_doh_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_doh_url
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_doh_url_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_proxy
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_proxy_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_add_mullvad
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_add_mullvad_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_add_windscribe
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_add_windscribe_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_city
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_country
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_free_plan
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_free_plan_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_import
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_import_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_provider
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_rotate_every
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_rotate_every_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_rotate_start
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_rotate_start_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_rotate_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_rotate_video_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_servers
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.net_tunnel_source
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_every
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_for_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_uploads
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_uploads_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_quality
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_audio_quality_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_captions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_captions_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_keep_awake
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_keep_awake_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_music_audio_only
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_music_audio_only_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_normalize_volume
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_normalize_volume_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_pause_history
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_pause_history_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_quality
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_quality_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_skip_silence
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playback_skip_silence_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_clear
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_history
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_history_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_suggestions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.privacy_search_suggestions_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_max
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.rating_max_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_background
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_chip_setting
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_chip_setting_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_crop_borders
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_crop_borders_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_defaults_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_dim_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_first_alone
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_first_alone_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_fullscreen_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_gap
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_grayscale
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_grayscale_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_invert
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_invert_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_orientation_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_per_screen
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_section_books
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_skip_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_skip_read_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_split_wide
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_split_wide_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tab_reading
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_tap_zones_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_volume_keys_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_start
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_zoom_start_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ryd_enable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ryd_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_summary
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.search_keys_trigger
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.secrets_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_per_group
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_season_per_group_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_per_group
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_volume_per_group_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_mode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_mode_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_style
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sfw_style_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_reset_all
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.shortcuts_reset_all_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_order_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.source_order_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sponsorblock_enable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sponsorblock_enable_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_help
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_now_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_pause
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_pause_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_extensions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_extensions_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_feed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_feed_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_handoff
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_handoff_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_history
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_history_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_playlists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_playlists_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_queue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_queue_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_settings_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_subscriptions
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.sync_type_subscriptions_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_anilist
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_anilist_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_mal
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.trackers_mal_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_auto_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale_book
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale_comic
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale_music
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale_podcast
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_scale_video
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_channels_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_rate_limit
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_rate_limit_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_refresh_now
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_refresh_now_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_smart
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_smart_hint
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
    private val desktopRow: Boolean,
) {
    /** Shown on the desktop only (the row, or its whole section), so Android's search leaves it out. */
    val desktopOnly: Boolean get() = desktopRow || section.desktopOnly

    /** Whether the platform ([desktop] or Android) draws this row, and so whether its search lists it. */
    fun shownOn(desktop: Boolean): Boolean = if (desktop) !androidOnly else !desktopOnly

    val id: String = "${section.name}/${title.key}"

    /** The [pref] as the type its row reads: a boolean for a switch, the choice's type for a choice. */
    // why: the settings of every type share one list, so a Setting holds its Pref without the type; the row that reads it names the type it wrote, and no check at run time can tell (erasure)
    @Suppress("UNCHECKED_CAST")
    fun <T> prefOf(): Pref<T> = checkNotNull(pref as Pref<T>?) { "$id carries no Pref" }

    /** The hint the search reads. */
    val searchHint: StringResource? get() = hint ?: searchOnly

    companion object {
        private val registry = mutableListOf<Setting>()

        private fun add(section: SettingsSection, title: StringResource, hint: StringResource? = null, searchOnly: StringResource? = null, help: StringResource? = null, pref: Pref<*>? = null, androidOnly: Boolean = false, desktopOnly: Boolean = false) = Setting(section, title, hint, searchOnly, help, pref, androidOnly, desktopOnly).also { registry += it }

        /** Every setting. */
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
        val trackingAuto = add(SettingsSection.TRACKERS, Res.string.tracking_auto, Res.string.tracking_auto_hint, pref = TrackSeriesPref)
        val trackingScaleVideo = add(SettingsSection.TRACKERS, Res.string.tracking_scale_video, Res.string.tracking_scale_hint, pref = scoreScalePref(ContentType.VIDEO))
        val trackingScalePodcast = add(SettingsSection.TRACKERS, Res.string.tracking_scale_podcast, pref = scoreScalePref(ContentType.PODCAST))
        val trackingScaleMusic = add(SettingsSection.TRACKERS, Res.string.tracking_scale_music, pref = scoreScalePref(ContentType.MUSIC))
        val trackingScaleComic = add(SettingsSection.TRACKERS, Res.string.tracking_scale_comic, pref = scoreScalePref(ContentType.COMIC))
        val trackingScaleBook = add(SettingsSection.TRACKERS, Res.string.tracking_scale_book, pref = scoreScalePref(ContentType.BOOK))
        val gesturesEnabled = add(SettingsSection.GESTURES, Res.string.gestures_enabled, Res.string.gestures_enabled_hint, pref = GesturesPref)
        val gesturesSwipeUp = add(SettingsSection.GESTURES, Res.string.gestures_swipe_up, pref = gesturePref(Gesture.SWIPE_UP_FULLSCREEN))
        val gesturesSwipeDown = add(SettingsSection.GESTURES, Res.string.gestures_swipe_down, pref = gesturePref(Gesture.SWIPE_DOWN_EXIT_FULLSCREEN))
        val gesturesMinimize = add(SettingsSection.GESTURES, Res.string.gestures_minimize, Res.string.gestures_minimize_hint, pref = gesturePref(Gesture.SWIPE_DOWN_MINIMIZE))
        val gesturesBrightness = add(SettingsSection.GESTURES, Res.string.gestures_brightness, Res.string.gestures_brightness_hint, help = Res.string.gestures_brightness_help, pref = gesturePref(Gesture.DRAG_BRIGHTNESS))
        val gesturesVolume = add(SettingsSection.GESTURES, Res.string.gestures_volume, Res.string.gestures_volume_hint, pref = gesturePref(Gesture.DRAG_VOLUME))
        val gesturesVolumeScope = add(SettingsSection.GESTURES, Res.string.gestures_volume_scope, Res.string.gestures_volume_scope_hint, pref = SystemVolumePref, androidOnly = true)
        val gesturesBrightnessScope = add(SettingsSection.GESTURES, Res.string.gestures_brightness_scope, Res.string.gestures_brightness_scope_hint, pref = SystemBrightnessPref, androidOnly = true)
        val gesturesDoubleTap = add(SettingsSection.GESTURES, Res.string.gestures_double_tap, Res.string.gestures_double_tap_hint, pref = gesturePref(Gesture.DOUBLE_TAP_SEEK))
        val gesturesHoldSpeed = add(SettingsSection.GESTURES, Res.string.gestures_hold_speed, Res.string.gestures_hold_speed_hint, pref = gesturePref(Gesture.HOLD_SPEED))
        val gesturesPinchZoom = add(SettingsSection.GESTURES, Res.string.gestures_pinch_zoom, Res.string.gestures_pinch_zoom_hint, pref = gesturePref(Gesture.PINCH_ZOOM))
        val linksTitle = add(SettingsSection.LINKS, Res.string.links_title, Res.string.links_trusted)

        val readerReading = add(SettingsSection.READER_READING, Res.string.reader_tab_reading, help = Res.string.reader_defaults_hint)
        val readerMode = add(SettingsSection.READER_READING, Res.string.reader_mode, pref = ReadingModePref)
        val readerTapZones = add(SettingsSection.READER_READING, Res.string.reader_tap_zones, Res.string.reader_tap_zones_hint, pref = TapZonesPref)
        val readerSkipRead = add(SettingsSection.READER_READING, Res.string.reader_skip_read, Res.string.reader_skip_read_hint, pref = SkipReadPref)
        val readerVolumeKeys = add(SettingsSection.READER_READING, Res.string.reader_volume_keys, Res.string.reader_volume_keys_hint, pref = VolumeKeysPref, androidOnly = true)
        val readerOrientation = add(SettingsSection.READER_READING, Res.string.reader_orientation, Res.string.reader_orientation_hint, pref = ReaderOrientationPref, androidOnly = true)
        val readerPerGroup = add(SettingsSection.READER_READING, Res.string.series_volume_per_group, Res.string.series_volume_per_group_hint, pref = VolumeBlockPref)
        val readerGap = add(SettingsSection.READER_LAYOUT, Res.string.reader_gap, pref = PageGapPref)
        val readerPerScreen = add(SettingsSection.READER_LAYOUT, Res.string.reader_per_screen, pref = PagesPerScreenPref)
        val readerFit = add(SettingsSection.READER_LAYOUT, Res.string.reader_fit, pref = PageFitPref)
        val readerZoomStart = add(SettingsSection.READER_LAYOUT, Res.string.reader_zoom_start, Res.string.reader_zoom_start_hint, pref = ZoomStartPref)
        val readerFirstAlone = add(SettingsSection.READER_LAYOUT, Res.string.reader_first_alone, Res.string.reader_first_alone_hint, pref = FirstPageAlonePref)
        val readerSplitWide = add(SettingsSection.READER_LAYOUT, Res.string.reader_split_wide, Res.string.reader_split_wide_hint, pref = SplitWidePagesPref)
        val readerCropBorders = add(SettingsSection.READER_LAYOUT, Res.string.reader_crop_borders, Res.string.reader_crop_borders_hint, pref = CropBordersPref)
        val readerBackground = add(SettingsSection.READER_DISPLAY, Res.string.reader_background, pref = ReaderBackgroundPref)
        val readerPageChip = add(SettingsSection.READER_DISPLAY, Res.string.reader_chip_setting, Res.string.reader_chip_setting_hint, pref = PageChipPref)
        val readerGrayscale = add(SettingsSection.READER_DISPLAY, Res.string.reader_grayscale, Res.string.reader_grayscale_hint, pref = GrayscalePref)
        val readerInvert = add(SettingsSection.READER_DISPLAY, Res.string.reader_invert, Res.string.reader_invert_hint, pref = InvertColorsPref)
        val readerDim = add(SettingsSection.READER_DISPLAY, Res.string.reader_dim, Res.string.reader_dim_hint, pref = PageDimPref)
        val readerFullscreen = add(SettingsSection.READER_DISPLAY, Res.string.reader_fullscreen, Res.string.reader_fullscreen_hint, pref = ReaderFullscreenPref)
        val readerBooks = add(SettingsSection.READER_BOOKS, Res.string.reader_section_books, help = Res.string.book_defaults_hint)
        val bookFlow = add(SettingsSection.READER_BOOKS, Res.string.book_flow, pref = BookFlowPref)
        val bookPagesPerScreen = add(SettingsSection.READER_BOOKS, Res.string.reader_per_screen, pref = BookPagesPerScreenPref)
        val bookFont = add(SettingsSection.READER_BOOKS, Res.string.book_font, pref = BookFontPref)
        val bookCustomFont = add(SettingsSection.READER_BOOKS, Res.string.book_font_custom, Res.string.book_font_custom_hint, pref = BookCustomFontPref)
        val bookSize = add(SettingsSection.READER_BOOKS, Res.string.book_size, pref = BookTextSizePref)
        val bookAlignment = add(SettingsSection.READER_BOOKS, Res.string.book_alignment, pref = BookAlignmentPref)
        val bookHyphenation = add(SettingsSection.READER_BOOKS, Res.string.book_hyphenation, Res.string.book_hyphenation_hint, pref = BookHyphenationPref, androidOnly = true)
        val bookLineSpacing = add(SettingsSection.READER_BOOKS, Res.string.book_line_spacing, pref = BookLineSpacingPref)
        val bookParagraphSpacing = add(SettingsSection.READER_BOOKS, Res.string.book_paragraph_spacing, pref = BookParagraphSpacingPref)
        val bookMargins = add(SettingsSection.READER_BOOKS, Res.string.book_margins, pref = BookMarginsPref)
        val bookColumnWidth = add(SettingsSection.READER_BOOKS, Res.string.book_column_width, pref = BookColumnWidthPref)
        val bookTheme = add(SettingsSection.READER_BOOKS, Res.string.book_theme, pref = BookThemePref)
        val bookStatusBar = add(SettingsSection.READER_BOOKS, Res.string.book_status_bar, Res.string.book_status_bar_hint, pref = BookStatusBarPref)

        val langTitle = add(SettingsSection.LANGUAGE, Res.string.lang_title, Res.string.lang_hint)
        val playbackAudio = add(SettingsSection.AUDIO, Res.string.playback_audio, Res.string.playback_audio_hint)
        val playbackCaptions = add(SettingsSection.CAPTIONS, Res.string.playback_captions, Res.string.playback_captions_hint)
        val keptLanguages = add(SettingsSection.TITLES, Res.string.lang_kept, Res.string.lang_kept_hint)
        val otherLanguages = add(SettingsSection.TITLES, Res.string.lang_other, Res.string.lang_other_hint)
        val readingLanguages = add(SettingsSection.READING, Res.string.lang_reading, Res.string.lang_reading_hint)

        val distractionsShorts = add(SettingsSection.DISTRACTIONS, Res.string.distractions_shorts, Res.string.distractions_shorts_hint, pref = HideShortsPref)
        val distractionsLives = add(SettingsSection.DISTRACTIONS, Res.string.distractions_lives, Res.string.distractions_lives_hint, pref = HideLivesPref)
        val distractionsUpNext = add(SettingsSection.DISTRACTIONS, Res.string.distractions_up_next, Res.string.distractions_up_next_hint, pref = HideUpNextPref)
        val distractionsExplore = add(SettingsSection.DISTRACTIONS, Res.string.distractions_explore, Res.string.distractions_explore_hint, pref = HideExploreFeedsPref)
        val distractionsMembersOnly = add(SettingsSection.DISTRACTIONS, Res.string.distractions_members_only, Res.string.distractions_members_only_hint, pref = HideMembersOnlyPref)
        val ageRating = add(SettingsSection.RATING, Res.string.rating_max, Res.string.rating_max_hint, pref = MaxContentRatingPref)
        val sfwMode = add(SettingsSection.RATING, Res.string.sfw_mode, Res.string.sfw_mode_hint, pref = SfwModePref)
        val sfwStyle = add(SettingsSection.RATING, Res.string.sfw_style, Res.string.sfw_style_hint, pref = SfwStylePref)
        val distractionsComments = add(SettingsSection.QUALITY, Res.string.distractions_comments, Res.string.distractions_comments_hint, pref = CommentsBelowPref)
        val hiddenWordsTitle = add(SettingsSection.DISTRACTIONS, Res.string.hidden_words_title, Res.string.hidden_words_hint)
        val hiddenChannelsTitle = add(SettingsSection.DISTRACTIONS, Res.string.hidden_channels_title, Res.string.hidden_channels_hint)

        val sponsorblockEnable = add(SettingsSection.SPONSORBLOCK, Res.string.sponsorblock_enable, Res.string.sponsorblock_enable_hint, pref = IntegrationSwitch.SPONSORBLOCK.pref)
        val dearrowEnable = add(SettingsSection.DEARROW, Res.string.dearrow_enable, Res.string.dearrow_enable_hint, pref = IntegrationSwitch.DEARROW.pref)
        val dearrowTitles = add(SettingsSection.DEARROW, Res.string.dearrow_titles, pref = IntegrationSwitch.DEARROW_TITLES.pref)
        val dearrowThumbnails = add(SettingsSection.DEARROW, Res.string.dearrow_thumbnails, pref = IntegrationSwitch.DEARROW_THUMBNAILS.pref)
        val dearrowRandomFrame = add(SettingsSection.DEARROW, Res.string.dearrow_random_frame, Res.string.dearrow_random_frame_hint, pref = IntegrationSwitch.DEARROW_RANDOM_FRAME.pref)
        val dearrowThumbnailServer = add(SettingsSection.DEARROW, Res.string.dearrow_thumbnail_server)
        val rydEnable = add(SettingsSection.RYD, Res.string.ryd_enable, Res.string.ryd_enable_hint, pref = IntegrationSwitch.RYD.pref)
        val aniskipEnable = add(SettingsSection.ANISKIP, Res.string.aniskip_enable, Res.string.aniskip_enable_hint, pref = IntegrationSwitch.ANISKIP.pref)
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
        val dlsetSaveVariants = add(SettingsSection.MANUAL, Res.string.dlset_save_variants, Res.string.dlset_save_variants_hint, pref = SaveThumbnailVariantsPref)
        val dlsetAhead = add(SettingsSection.CHAPTERS, Res.string.dlset_ahead, Res.string.dlset_ahead_hint, pref = DownloadAheadPref)
        val dlsetDeleteRead = add(SettingsSection.CHAPTERS, Res.string.dlset_delete_read, Res.string.dlset_delete_read_hint, pref = DeleteReadPref)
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
        val feedStart = add(SettingsSection.FEED, Res.string.feed_start, Res.string.feed_start_hint, pref = FeedStartPref)
        val libraryStart = add(SettingsSection.LAYOUT, Res.string.library_start, Res.string.library_start_hint, pref = StartSectionPref)
        val closeMinimizes = add(SettingsSection.LAYOUT, Res.string.close_minimizes, searchOnly = Res.string.close_minimizes_hint, pref = CloseMinimizesPref, desktopOnly = true)
        val seriesEpisodesPerGroup = add(SettingsSection.LAYOUT, Res.string.series_season_per_group, Res.string.series_season_per_group_hint, pref = EpisodeBlockPref)
        val appearanceScreenFeed = add(SettingsSection.LAYOUT, Res.string.appearance_screen_feed, searchOnly = Res.string.appearance_layout_hint)
        val appearanceScreenFeedComics = add(SettingsSection.LAYOUT, Res.string.appearance_screen_feed_comics, searchOnly = Res.string.appearance_layout_hint)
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
        val secrets = add(SettingsSection.APP_LOCK, Res.string.secrets_title)
        val privacySearchHistory = add(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_history, Res.string.privacy_search_history_hint, pref = SearchHistoryPref)
        val privacySearchSuggestions = add(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_suggestions, Res.string.privacy_search_suggestions_hint, pref = SourceSuggestionsPref)
        val privacySearchClear = add(SettingsSection.SEARCH_PRIVACY, Res.string.privacy_search_clear)

        val netProxy = add(SettingsSection.NETWORK, Res.string.net_proxy, searchOnly = Res.string.net_proxy_hint)
        val netDoh = add(SettingsSection.NETWORK, Res.string.net_doh, Res.string.net_doh_hint)
        val netDohFilter = add(SettingsSection.NETWORK, Res.string.net_doh_filter)
        val netDohUrl = add(SettingsSection.NETWORK, Res.string.net_doh_url, searchOnly = Res.string.net_doh_url_hint)
        val netTunnel = add(SettingsSection.WIREGUARD, Res.string.net_tunnel, Res.string.net_tunnel_hint, pref = TunnelOnPref)
        val netTunnelSource = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_source, pref = TunnelSourcePref)
        val netTunnelProvider = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_provider)
        val netTunnelAddMullvad = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_add_mullvad, searchOnly = Res.string.net_tunnel_add_mullvad_hint)
        val netTunnelAddWindscribe = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_add_windscribe, searchOnly = Res.string.net_tunnel_add_windscribe_hint)
        val netTunnelCountry = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_country)
        val netTunnelCity = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_city)
        val netTunnelFreePlan = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_free_plan, Res.string.net_tunnel_free_plan_hint, pref = TunnelFreeOnlyPref)
        val netTunnelServers = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_servers)
        val netTunnelImport = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_import, searchOnly = Res.string.net_tunnel_import_hint)
        val netTunnelRotateVideo = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_rotate_video, Res.string.net_tunnel_rotate_video_hint, pref = TunnelRotateVideoPref)
        val netTunnelRotateEvery = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_rotate_every, Res.string.net_tunnel_rotate_every_hint, pref = TunnelRotateMinutesPref)
        val netTunnelRotateStart = add(SettingsSection.WIREGUARD, Res.string.net_tunnel_rotate_start, Res.string.net_tunnel_rotate_start_hint, pref = TunnelRotateStartPref)

        val devicesSync = add(SettingsSection.THIS_DEVICE, Res.string.devices_sync, Res.string.devices_sync_hint)
        val devicesReachable = add(SettingsSection.THIS_DEVICE, Res.string.devices_reachable, Res.string.devices_reachable_hint, androidOnly = true)
        val devicesBattery = add(SettingsSection.THIS_DEVICE, Res.string.devices_battery, searchOnly = Res.string.devices_battery_hint, androidOnly = true)
        val devicesBatteryHelp = add(SettingsSection.THIS_DEVICE, Res.string.devices_battery_help, Res.string.devices_battery_help_hint, androidOnly = true)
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
