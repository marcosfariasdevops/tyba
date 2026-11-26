package io.gitlab.marcosfariasdev.tyba.core.library

import io.gitlab.marcosfariasdev.tyba.core.sync.HandoffPref
import io.gitlab.marcosfariasdev.tyba.core.sync.IdentityPref
import io.gitlab.marcosfariasdev.tyba.core.sync.DeviceNamePref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.RelayOnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.relayRoutePref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncNetworkPolicyPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncWifiNetworksPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncWifiVpnPref
import io.gitlab.marcosfariasdev.tyba.core.sync.LastSeenPref
import io.gitlab.marcosfariasdev.tyba.core.sync.PeerDetailsPref
import io.gitlab.marcosfariasdev.tyba.core.sync.RefetchPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncPausedPref
import io.gitlab.marcosfariasdev.tyba.core.sync.SyncType
import io.gitlab.marcosfariasdev.tyba.core.sync.onPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveCapPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveCardPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchivePref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveWifiOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadLocationPref
import io.gitlab.marcosfariasdev.tyba.core.download.DownloadQualityPref
import io.gitlab.marcosfariasdev.tyba.core.download.RemovedDownloadsPref
import io.gitlab.marcosfariasdev.tyba.core.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.core.extension.ImageKind
import io.gitlab.marcosfariasdev.tyba.core.extension.commentsPref
import io.gitlab.marcosfariasdev.tyba.core.extension.extensionSettingPref
import io.gitlab.marcosfariasdev.tyba.core.extension.imageQualityPref
import io.gitlab.marcosfariasdev.tyba.core.extension.rateLimitPref
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.integrations.pref
import io.gitlab.marcosfariasdev.tyba.core.lock.AppLockPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockFailuresPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockRecoveryPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockRetryAtPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretKindPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockSecretPref
import io.gitlab.marcosfariasdev.tyba.core.lock.LockTimeoutPref
import io.gitlab.marcosfariasdev.tyba.core.network.DohPref
import io.gitlab.marcosfariasdev.tyba.core.network.DohUrlPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPasswordPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyPref
import io.gitlab.marcosfariasdev.tyba.core.network.ProxyUserPref
import io.gitlab.marcosfariasdev.tyba.core.network.TunnelCurrentPref
import io.gitlab.marcosfariasdev.tyba.core.network.TunnelOnPref
import io.gitlab.marcosfariasdev.tyba.core.network.TunnelServersPref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioLanguagePref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.player.AudioQualityPref
import io.gitlab.marcosfariasdev.tyba.core.player.CaptionsLanguagePref
import io.gitlab.marcosfariasdev.tyba.core.player.CommentsModePref
import io.gitlab.marcosfariasdev.tyba.core.player.CommentOrderPref
import io.gitlab.marcosfariasdev.tyba.core.player.MiniPlayerAnchorPref
import io.gitlab.marcosfariasdev.tyba.core.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.core.player.KeepAwakePref
import io.gitlab.marcosfariasdev.tyba.core.player.PlayerPanelWidthPref
import io.gitlab.marcosfariasdev.tyba.core.extension.TitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.core.extension.MaxContentRatingPref
import io.gitlab.marcosfariasdev.tyba.core.extension.ReadingLanguagesPref
import io.gitlab.marcosfariasdev.tyba.core.extension.workLanguagesPref
import io.gitlab.marcosfariasdev.tyba.core.player.MusicAudioOnlyPref
import io.gitlab.marcosfariasdev.tyba.core.player.QualityPref
import io.gitlab.marcosfariasdev.tyba.core.player.SpeedPref
import io.gitlab.marcosfariasdev.tyba.core.player.SkipSilencePref
import io.gitlab.marcosfariasdev.tyba.core.player.NormalizeVolumePref
import io.gitlab.marcosfariasdev.tyba.core.player.SubtitlesLanguagePref
import io.gitlab.marcosfariasdev.tyba.core.player.segmentActionPref
import io.gitlab.marcosfariasdev.tyba.core.player.segmentColorPref
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory

/**
 * Every setting core declares, each with its [Pref.scope]. Families over an enum list every entry; families keyed by
 * an extension or source id appear once, with [SAMPLE_ID]. checkModulePrefs checks this list against the compiled classes.
 */
/** The functions and extension properties that make a Pref from arguments; their instances are listed in [AllPrefs]. */
internal val CoreFamilies: Set<String> = setOf(
    "AutoloadKt.autoloadPref", "DataSaverKt.meteredImagePref", "FeedDensityKt.getPref", "HeavyLoadKt.sourceStatsPref", "HistoryRetentionKt.historyKeepPref", "HistoryRetentionKt.historyRecordPref",
    "ImagesKt.imageQualityPref", "ReaderKt.workReadingModePref", "IntegrationsKt.getPref", "InterfaceKt.gesturePref", "SearchKeysKt.searchKeyPref",
    "SegmentsKt.segmentActionPref", "SegmentsKt.segmentColorPref", "SettingsKt.commentsPref", "ContentFilterKt.workLanguagesPref",
    "SettingsKt.extensionSettingPref", "SettingsKt.rateLimitPref", "SourceRelayKt.relayRoutePref", "SyncTypesKt.getOnPref",
)

internal val AllPrefs: List<Pref<*>> by lazy {
    listOf(
        ThemePalettePref, ThemeModePref,
        HighContrastPref, AnimationsPref, ColorCorrectionPref, ColorCorrectionIntensityPref, ColorCorrectionScopePref,
        UiLayoutPref, GesturesPref, SystemVolumePref, SystemBrightnessPref,
        MeteredQualityPref, MeteredAudioQualityPref, MeteredImagesOffPref,
        SearchTriggerPref, searchKeyPref(SAMPLE_ID),
        AutoBackupFolderPref, AutoBackupLastPref, AutoBackupTriedPref, AutoBackupIntervalPref, AutoBackupKeepPref, AutoBackupSectionsPref,
        TrackSeriesPref, ScoreScalePref, TrackingSeededPref,
        HistoryPausedPref, HistoryKeepPref, historyRecordPref(SAMPLE_ID), historyKeepPref(SAMPLE_ID), AutoCategoryPref, VideoCategoriesPref, HiddenCategoriesPref, CategoriesSplitPref,
        TrustedLinkDomains, SmartUpdatesPref, sourceStatsPref(SAMPLE_ID), ReusePagesPref, ReuseHeadersPref,
        HideWatchedPref, ReadingModePref, PageGapPref, PagesPerScreenPref, PageFitPref, ZoomStartPref, ReaderBackgroundPref, TapZonesPref, PageChipPref, SkipReadPref, FirstPageAlonePref, VolumeBlockPref, workReadingModePref(SAMPLE_ID, SAMPLE_ID), SearchHistoryPref, SourceSuggestionsPref, SearchHistoryListPref,
        NewUploadsPref, NotifyForPref, BackgroundCheckPref, CloseMinimizesPref, SourceOrderPref, DismissedLinksPref, BrowseShelvesPref, BrowseTypePref,
        CommentsBelowPref, HideShortsPref, HideLivesPref, HideUpNextPref, HideExploreFeedsPref, HideMembersOnlyPref, HiddenWordsPref, HiddenChannelsPref,
        DownloadLocationPref, DownloadQualityPref, ArchivePref, ArchiveCapPref, ArchiveWifiOnlyPref, ArchiveCardPref, RemovedDownloadsPref, ArchiveRulesPref,
        rateLimitPref(SAMPLE_ID), extensionSettingPref(SAMPLE_ID, "region"), commentsPref(SAMPLE_ID),
        AppLockPref, LockTimeoutPref, LockSecretPref, LockSecretKindPref, LockRecoveryPref, LockFailuresPref, LockRetryAtPref,
        ProxyPref, ProxyUserPref, ProxyPasswordPref, DohPref, DohUrlPref, TunnelOnPref, TunnelServersPref, TunnelCurrentPref,
        AudioLanguagePref, CaptionsLanguagePref, SpeedPref, AudioOnlyPref, MusicAudioOnlyPref, SubtitlesLanguagePref, SkipSilencePref, NormalizeVolumePref, KeepAwakePref, PlayerPanelWidthPref, TitlesLanguagePref, ReadingLanguagesPref, workLanguagesPref(SAMPLE_ID, SAMPLE_ID), MaxContentRatingPref,
        QualityPref, AudioQualityPref, CommentsModePref, CommentOrderPref, MiniPlayerAnchorPref, ShortcutsPref,
        SyncOnPref, SyncReachablePref, SyncNetworkPolicyPref, SyncWifiNetworksPref, SyncWifiVpnPref, DeviceNamePref, IdentityPref, HandoffPref, SyncPausedPref, RefetchPref, LastSeenPref, PeerDetailsPref, RelayOnPref, relayRoutePref(SAMPLE_ID),
    ) +
        SyncType.entries.map { it.onPref } +
        Gesture.entries.map(::gesturePref) +
        ImageKind.entries.flatMap { listOf(imageQualityPref(it), meteredImagePref(it)) } +
        LayoutScreen.entries.map { it.pref } +
        AutoloadList.entries.map(::autoloadPref) +
        IntegrationSwitch.entries.map { it.pref } +
        IntegrationServer.entries.map { it.pref } +
        SegmentCategory.entries.flatMap { listOf(segmentActionPref(it), segmentColorPref(it)) }
}
