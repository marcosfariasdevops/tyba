package io.gitlab.marcosfariasdev.tyba.sharedlogic.settings

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupLastPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupSectionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupTriedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonSourcesPref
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseLocalShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseLocalSourcePinsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseShelfLabelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseShelvesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseSourcePinsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseTypePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchHistoryListPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchHistoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SearchTriggerPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.SourceSuggestionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.searchKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.MediaLayoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AddressLogPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.AutoloadList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredAudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredImagesOffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.MeteredQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReuseHeadersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.ReusePagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.autoloadPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.meteredImagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.sourceStatsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.CommentsBelowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenChannelsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWordsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideExploreFeedsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideLivesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideMembersOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideShortsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HideUpNextPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveCardPref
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OfficialRepoRemovedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OtherLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SfwStylePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.TrustedLinkDomains
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.UsageSincePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.sourceTitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewCookiesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.webViewUserAgentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.AlsoNewPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedTextsComposedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.HideWatchedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RecentWindowPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.SmartUpdatesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.AutoCategoryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoriesSplitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.HiddenCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.VideoCategoriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyKeepPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.historyRecordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.remoteSyncPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockFailuresPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockRetryAtPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.DismissedLinksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SourceOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohActivePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohTrustedUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelCurrentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFilterPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelFreeOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderCurrentPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRelaysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateMinutesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelRotateVideoPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelSourcePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelWindscribePortPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.FirstRunPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.HintsSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.AutoplayPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeepAwakePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MiniPlayerAnchorPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.MusicAudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NormalizeVolumePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.OpenSubtitleGroupsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.PlayerPanelWidthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ReaderPlayerTuckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SeriesKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SpeedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleBackgroundAlphaPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitleScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SubtitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.VolumeBoostPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentActionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentColorPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesAudioPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesQualityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesSpeedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesSubtitleTrackPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.seriesSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.waitsPref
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.TapZonesSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.VolumeKeysPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ZoomStartPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReaderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.EpisodeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.VolumeBlockPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceIdPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.HandoffPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.LastSeenPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.PeerDetailsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RefetchFromPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RefetchPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOffSincePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncPausedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiNetworksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncWifiVpnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.onPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramPicksPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.TelegramSessionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.titlesSeenLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.titlesStaleBeforePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentRatioPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentSpacePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsRoutedOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentsWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerPushedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.LegacyScoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackSeriesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingSeededPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.filmFactsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.listMarkPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.scoreScalePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.viewMarkPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiCommentsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDailyLimitPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiDescriptionsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiEnabledPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiLengthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiMeteredPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiSubtitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiTitlesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.AiUsagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslatedField
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationInUsePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.TranslationProvidersPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.device.DeviceSpeedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.sourceAiPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.translationHealthPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.translation.translationKeyPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundCheckPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.BackgroundRefreshPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.CloseMinimizesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NewUploadsPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationAskedPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotifyForPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.ViewSurface
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.savedViewOrderPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.savedViewPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.views.startViewPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceLanguagePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.voice.VoiceTypingPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.work.separatePref

/**
 * Every setting core declares, each with its [Pref.scope]. Families over an enum list every entry; families keyed by
 * an extension or source id appear once, with [SAMPLE_ID]. checkModulePrefs checks this list against the compiled classes.
 *
 * The functions and extension properties that make a Pref from arguments; their instances are listed in [AllPrefs].
 */
internal val CoreFamilies: Set<String> = setOf(
    "AiPreferencesKt.sourceAiPref",
    "AiPreferencesKt.translationHealthPref",
    "AiPreferencesKt.translationKeyPref",
    "TranslatedField.getMode",
    "TranslatedField.getProvider",
    "FilmsKt.filmFactsPref", "ListMarkKt.listMarkPref", "ListMarkKt.viewMarkPref", "AudiobooksKt.remoteSyncPref", "AutoloadKt.autoloadPref", "DataSaverKt.meteredImagePref", "FeedDensityKt.getPref", "HeavyLoadKt.sourceStatsPref", "HistoryRetentionKt.historyKeepPref", "HistoryRetentionKt.historyRecordPref",
    "ImagesKt.imageQualityPref", "ReaderKt.workReadingModePref", "ReaderKt.workReaderPref", "IntegrationsKt.getPref", "InterfaceKt.gesturePref", "SearchKeysKt.searchKeyPref",
    "SavedViewRepositoryKt.savedViewPref", "SavedViewRepositoryKt.savedViewOrderPref", "SavedViewRepositoryKt.startViewPref",
    "SegmentsKt.segmentActionPref", "SegmentsKt.segmentColorPref", "SeriesChoicesKt.seriesPref", "SeriesChoicesKt.seriesQualityPref", "SeriesChoicesKt.seriesSubtitlesPref", "SeriesChoicesKt.seriesSubtitleTrackPref", "SeriesChoicesKt.seriesAudioPref", "SeriesChoicesKt.seriesSpeedPref", "SettingsKt.commentsPref", "ContentFilterKt.workLanguagesPref", "ContentLanguageKt.sourceTitlesLanguagePref", "WorkRepository_nonWebKt.separatePref", "TitlesReloadKt.titlesStaleBeforePref", "TitlesReloadKt.titlesSeenLanguagePref",
    "SettingsKt.extensionSecretPref", "SettingsKt.extensionSettingPref", "SettingsKt.rateLimitPref", "SourceRelayKt.relayRoutePref", "StallKt.waitsPref", "SyncTypesKt.getOnPref", "TrackerAccountKt.trackerAccountPref", "TrackerAccountKt.trackerClientIdPref", "TrackerPushKt.trackerPushedPref", "TrackingKt.scoreScalePref", "VolumesKt.blockPrefOf", "WebViewSessionKt.webViewCookiesPref", "WebViewSessionKt.webViewUserAgentPref",
)

internal val AllPrefs: List<Pref<*>> by lazy {
    listOf(
        ThemePalettePref, ThemeModePref, CoverColoursPref,
        HighContrastPref, AnimationsPref, ColorCorrectionPref, ColorCorrectionIntensityPref, ColorCorrectionScopePref,
        UiLayoutPref, GesturesPref, SystemVolumePref, SystemBrightnessPref,
        MeteredQualityPref, MeteredAudioQualityPref, MeteredImagesOffPref,
        SearchTriggerPref, searchKeyPref(SAMPLE_ID),
        SecretScrubPendingPref, AutoBackupFolderPref, AutoBackupLastPref, AutoBackupTriedPref, AutoBackupIntervalPref, AutoBackupKeepPref, AutoBackupSectionsPref, MihonSourcesPref,
        TrackSeriesPref, LegacyScoreScalePref, scoreScalePref(ContentType.COMIC), TrackingSeededPref, OfficialRepoRemovedPref,
        HistoryPausedPref, HistoryKeepPref, historyRecordPref(SAMPLE_ID), historyKeepPref(SAMPLE_ID), AutoCategoryPref, VideoCategoriesPref, HiddenCategoriesPref, CategoriesSplitPref,
        TrustedLinkDomains, SmartUpdatesPref, sourceStatsPref(SAMPLE_ID), AddressLogPref, ReusePagesPref, ReuseHeadersPref,
        HideWatchedPref, RecentWindowPref, ReadingModePref, PageGapPref, PagesPerScreenPref, PageFitPref, ZoomStartPref, ReaderBackgroundPref, TapZonesPref, TapZonesSeenPref, PageChipPref, SkipReadPref, FirstPageAlonePref, SplitWidePagesPref, CropBordersPref, GrayscalePref, InvertColorsPref, PageDimPref, ReaderFullscreenPref, ReaderOrientationPref, VolumeKeysPref, BookFlowPref, BookPagesPerScreenPref, BookFontPref, BookCustomFontPref, BookTextSizePref, BookAlignmentPref, BookHyphenationPref, BookLineSpacingPref, BookParagraphSpacingPref, BookMarginsPref, BookColumnWidthPref, BookThemePref, BookStatusBarPref, VolumeBlockPref, EpisodeBlockPref, workReadingModePref(SAMPLE_ID, SAMPLE_ID), workReaderPref(PageGapPref, SAMPLE_ID, SAMPLE_ID), remoteSyncPref(SAMPLE_ID, SAMPLE_ID), SearchHistoryPref, SourceSuggestionsPref, SearchHistoryListPref,
        NewUploadsPref, NotifyForPref, BackgroundCheckPref, BackgroundRefreshPref, CloseMinimizesPref, SourceOrderPref, DismissedLinksPref, BrowseShelvesPref, BrowseSourcePinsPref, BrowseLocalShelvesPref, BrowseLocalSourcePinsPref, BrowseShelfLabelsPref, BrowseTypePref, BrowseChannelsPref, MediaLayoutPref, FeedKindPref, FeedStartPref, AlsoNewPref, FeedTextsComposedPref,
        CommentsBelowPref, HideShortsPref, HideLivesPref, HideUpNextPref, HideExploreFeedsPref, HideMembersOnlyPref, HiddenWordsPref, HiddenChannelsPref,
        DownloadLocationPref, DownloadQualityPref, ArchivePref, ArchiveCapPref, ArchiveWifiOnlyPref, ArchiveCardPref, RemovedDownloadsPref, ArchiveRulesPref, DownloadAheadPref, DeleteReadPref, SaveThumbnailVariantsPref, DownloadSubtitlesPref, DownloadSubtitleLanguagesPref,
        filmFactsPref(SAMPLE_ID, SAMPLE_ID), listMarkPref(SAMPLE_ID), viewMarkPref(SAMPLE_ID), rateLimitPref(SAMPLE_ID), extensionSettingPref(SAMPLE_ID, "region"), extensionSecretPref(SAMPLE_ID, "password"), commentsPref(SAMPLE_ID), webViewCookiesPref(SAMPLE_ID), webViewUserAgentPref(SAMPLE_ID),
        AppLockPref, LockTimeoutPref, LockSecretPref, LockSecretKindPref, LockRecoveryPref, LockFailuresPref, LockRetryAtPref,
        ProxyPref, ProxyUserPref, ProxyPasswordPref, DohPref, DohUrlPref, DohTrustedUrlPref, DohActivePref, TunnelOnPref, TunnelServersPref, TunnelCurrentPref,
        TunnelSourcePref, TunnelProviderPref, TunnelRelaysPref, TunnelFilterPref, TunnelFreeOnlyPref, TunnelProviderCurrentPref, TunnelRotateVideoPref,
        TunnelRotateMinutesPref, TunnelRotateStartPref, TunnelWindscribePortPref,
        AudioLanguagePref, CaptionsLanguagePref, SpeedPref, seriesQualityPref(SeriesKey(SAMPLE_ID, SAMPLE_ID)), seriesSubtitlesPref(SeriesKey(SAMPLE_ID, SAMPLE_ID)), seriesSubtitleTrackPref(SeriesKey(SAMPLE_ID, SAMPLE_ID)), OpenSubtitleGroupsPref, seriesAudioPref(SeriesKey(SAMPLE_ID, SAMPLE_ID)), seriesSpeedPref(SeriesKey(SAMPLE_ID, SAMPLE_ID)), VolumeBoostPref, AudioOnlyPref, MusicAudioOnlyPref, AutoplayPref, SubtitlesLanguagePref, SubtitleScalePref, SubtitleBackgroundAlphaPref, SkipSilencePref, NormalizeVolumePref, KeepAwakePref, PlayerPanelWidthPref, TitlesLanguagePref, KeptLanguagesPref, OtherLanguagesPref, sourceTitlesLanguagePref(SAMPLE_ID), titlesStaleBeforePref(SAMPLE_ID), titlesSeenLanguagePref(SAMPLE_ID), ReadingLanguagesPref, workLanguagesPref(SAMPLE_ID, SAMPLE_ID), separatePref(SAMPLE_ID), MaxContentRatingPref, SfwModePref, SfwStylePref,
        QualityPref, AudioQualityPref, CommentsModePref, CommentOrderPref, MiniPlayerAnchorPref, ReaderPlayerTuckPref, ShortcutsPref, FirstRunPref, HintsSeenPref, NotificationAskedPref,
        TorrentsOnPref, TorrentsRoutedOnlyPref, TorrentsWifiOnlyPref, TorrentSpacePref, TorrentRatioPref,
        SyncOnPref, SyncReachablePref, SyncNetworkPolicyPref, SyncWifiNetworksPref, SyncWifiVpnPref, DeviceNamePref, IdentityPref, DeviceIdPref, HandoffPref, SyncPausedPref, RefetchPref, RefetchFromPref, SyncOffSincePref, LastSeenPref, PeerDetailsPref, RelayOnPref, relayRoutePref(SAMPLE_ID), waitsPref(SAMPLE_ID),
        AiDailyLimitPref, AiLengthPref, AiMeteredPref, AiUsagePref, sourceAiPref(SAMPLE_ID), UsageSincePref,
        TranslationProvidersPref, TranslationInUsePref, translationKeyPref("sample-1"), translationHealthPref("sample-1"),
        AiEnabledPref, AiTitlesPref, AiDescriptionsPref, AiCommentsPref, AiSubtitlesPref, DeviceSpeedPref, VoiceTypingPref, VoiceLanguagePref, TelegramKeyPref, TelegramSessionPref, TelegramPicksPref,
    ) +
        ViewSurface.entries.flatMap { listOf(savedViewPref(it, SAMPLE_ID), savedViewOrderPref(it), startViewPref(it)) } +
        SyncType.entries.map { it.onPref } +
        Gesture.entries.map(::gesturePref) +
        ImageKind.entries.flatMap { listOf(imageQualityPref(it), meteredImagePref(it)) } +
        LayoutScreen.entries.map { it.pref } +
        AutoloadList.entries.map(::autoloadPref) +
        IntegrationSwitch.entries.map { it.pref } +
        TrackerService.entries.map(::trackerAccountPref) +
        TrackerService.entries.map(::trackerClientIdPref) +
        TrackerService.entries.map(::trackerPushedPref) +
        TranslatedField.entries.map { it.provider } +
        IntegrationServer.entries.map { it.pref } +
        SegmentCategory.entries.flatMap { listOf(segmentActionPref(it), segmentColorPref(it)) }
}
