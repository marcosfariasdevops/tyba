package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignImports
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MalExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.OpenedImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestorePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SubscriptionsExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.restoreRemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.telegram.Telegram
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.Torrents
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerSignIns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PlayerPlatform
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import okio.Path

/**
 * The Settings destination's ViewModel (docs/ui.md) over [PrefStore] and the repositories: it hands the pages [model], one [SettingsModel], as
 * PairingViewModel hands out its events. Devices keeps its own ViewModels (DevicesViewModel, PairingViewModel), Sources its ExtensionsViewModel.
 * The open category and section live in the navigator, which saves them.
 */
class SettingsViewModel(
    override val prefs: PrefStore,
    private val feed: FeedRepository,
    private val streams: StreamRepository,
    private val browse: BrowseRepository,
    private val channels: ChannelRepository,
    private val gatekeeper: ContentGatekeeper,
    private val backup: BackupRepository,
    private val foreignImports: ForeignImports,
    private val groups: GroupRepository,
    private val subscriptions: SubscriptionRepository,
    private val extensions: ExtensionRepository,
    private val history: HistoryRepository,
    private val tunnel: TunnelControl,
    device: DeviceState,
    override val networkPreferences: NetworkPreferences,
    override val tunnelProviders: TunnelProviders,
    override val lockSecrets: LockSecrets,
    override val trackerSignIns: TrackerSignIns,
    private val downloads: DownloadManager,
    private val books: LocalBookRepository,
    private val platform: PlayerPlatform,
    torrents: Torrents,
    telegram: Telegram,
    // why: work a page starts that must outlive it (the downloads move, a restore from the removed list, a backup or an import) runs here, not in viewModelScope
    private val background: CoroutineScope,
    private val clock: () -> Long,
    override val ioDispatcher: CoroutineDispatcher,
) : ViewModel(),
    SettingsModel {
    /** What the pages take: this ViewModel as its narrow interface. */
    val model: SettingsModel get() = this

    override val metered: StateFlow<Boolean> = device.metered
    override val tunnelState: StateFlow<TunnelState> = tunnel.state
    override val updates: StateFlow<UpdatesState> = feed.updates
    override val torrentAccess: Flow<TorrentAccess>? = if (torrents.available) torrents.access else null
    override val hasTelegram: Boolean = telegram.available
    override val offersSystemLevels: Boolean get() = platform.levels.offersSystem
    override val offersAudioFilters: Boolean get() = platform.engine.audioFilters

    override fun requestSystemBrightness(): Boolean = platform.levels.requestSystemBrightness()

    override fun now(): Long = clock()

    override fun launchInBackground(block: suspend () -> Unit) {
        background.launch { block() }
    }

    override suspend fun <T> outliving(block: suspend () -> T): T = background.async { block() }.await()

    override fun restoreRemovedDownload(key: String) {
        background.launch { prefs.restoreRemovedDownload(key) }
    }

    override fun downloadLocations(): List<DownloadLocation> = downloads.locations()

    override suspend fun downloadLocation(): DownloadLocation = downloads.currentLocation()

    override suspend fun moveDownloads(to: DownloadLocation) = downloads.moveTo(to)

    override fun fontFile(ref: String): Path? = books.fontFile(ref)

    override suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String = books.importFont(bytes, loads)

    override fun installedExtensions(): Flow<List<InstalledExtension>> = extensions.installed()

    override suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean = streams.setIntegrationServer(s, raw)

    override suspend fun clearSearchHistory() = browse.clearSearchHistory()

    override suspend fun addHiddenWord(word: HiddenWord) = channels.addHiddenWord(word)

    override suspend fun removeHiddenWord(word: HiddenWord) = channels.removeHiddenWord(word)

    override suspend fun unhide(key: SubKey) = channels.unhide(key)

    override suspend fun setLinkDomainTrusted(domain: String, trusted: Boolean) = gatekeeper.setLinkDomainTrusted(domain, trusted)

    override suspend fun openImport(name: String, bytes: ByteArray): OpenedImport = foreignImports.open(name, bytes)

    override suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome = backup.openFile(name, bytes)

    override fun userGroups(): Flow<List<Group>> = groups.userGroups()

    override suspend fun exportOpml(group: Long?): String = backup.exportOpml(group)

    override suspend fun exportYouTubeCsv(group: Long?): SubscriptionsExport = backup.exportYouTubeCsv(group)

    override suspend fun exportNewPipeJson(group: Long?): SubscriptionsExport = backup.exportNewPipeJson(group)

    override suspend fun exportMihon(listNames: Map<TrackStatus, String>): MihonExport = backup.exportMihon(listNames)

    override suspend fun exportMal(comics: Boolean): MalExport = backup.exportMal(comics)

    override suspend fun export(sections: Set<BackupSection>, password: String?): ByteArray = backup.export(sections, password)

    override suspend fun restore(preview: RestorePreview, trusted: Set<String>, sections: Set<BackupSection>, mode: RestoreMode): RestoreResult = backup.restore(preview, trusted, sections, mode)

    override fun categoryMode(): Flow<CategoryMode> = groups.categoryMode()

    override suspend fun setCategoryMode(mode: CategoryMode) = groups.setCategoryMode(mode)

    override suspend fun clearCategories() = groups.clearCategories()

    override fun failed(): Flow<List<Subscription>> = subscriptions.failed()

    override suspend fun addRssFeed(input: String): Subscription = subscriptions.addRssFeed(input)

    override suspend fun importServer(fileName: String, text: String): TunnelImport = tunnel.importServer(fileName, text)

    override suspend fun removeServer(name: String) = tunnel.removeServer(name)

    override suspend fun clearHistory(source: String) = history.clear(source)

    override fun hasFrequentChannels(): Flow<Boolean> = feed.hasFrequentChannels()

    // why: a page only asks for a round; the Job the feed hands back is its own to track, so it is not returned
    override fun refreshLater() {
        feed.refreshLater()
    }

    override fun stopRefresh() = feed.stopRefresh()

    override suspend fun channelUpdates(source: String): List<ChannelUpdate> = feed.channelUpdates(source)
}
