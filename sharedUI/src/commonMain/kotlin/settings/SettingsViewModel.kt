package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestorePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadManager
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.restoreRemovedDownload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.LoopbackRedirect
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerClient
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerConfig
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLoginResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.SourceOverview
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberRetained
import io.gitlab.marcosfariasdev.tyba.sharedui.player.PlayerPlatform
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okio.Path

/**
 * What the settings pages read and do beyond their own settings (docs/ui.md): each page takes this one narrow interface instead of the whole graph.
 * The settings themselves are read and written on [prefs] with `rememberPref`, as every screen does; the rest are the few lists and actions of the pages.
 */
internal interface SettingsModel {
    val prefs: PrefStore

    // why: the pages get these helpers from the graph (networkModule, lockModule, and settingsModule, which builds the tunnel providers)
    val networkPreferences: NetworkPreferences
    val tunnelProviders: TunnelProviders
    val lockSecrets: LockSecrets

    /** The tracker clients this build signs in with (ADR 0005); a service with none reads as not available. */
    val trackers: TrackerConfig

    /** Whether the device has a system volume and brightness the player's gestures can change instead of the app's own. */
    val offersSystemLevels: Boolean

    /** Whether the app may write the system brightness, for the gestures that change it; when not, asks the user for the permission and returns false. */
    fun requestSystemBrightness(): Boolean

    /** The dispatcher the OS colour correction is read on. */
    val ioDispatcher: CoroutineDispatcher

    val metered: StateFlow<Boolean>
    val tunnelState: StateFlow<TunnelState>
    val updates: StateFlow<UpdatesState>

    /** The wall clock, in epoch milliseconds. */
    fun now(): Long

    /** Runs [block] on the background scope, so it outlives the settings screen (moving the downloads folder). */
    fun launchInBackground(block: suspend () -> Unit)

    fun restoreRemovedDownload(key: String)

    /** Where downloads can go, the app's own folder first. */
    fun downloadLocations(): List<DownloadLocation>

    /** Where downloads go now. */
    suspend fun downloadLocation(): DownloadLocation

    /** Moves the downloads to [to] and keeps new ones there. */
    suspend fun moveDownloads(to: DownloadLocation)

    /** The file of the imported font [ref] names, or null when this device does not hold it. */
    fun fontFile(ref: String): Path?

    /** Imports a font file's [bytes] once [loads] can load them, and hands back its ref. */
    suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String

    fun installedExtensions(): Flow<List<InstalledExtension>>

    fun integrationServer(s: IntegrationServer): Flow<String>

    suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean

    suspend fun clearSearchHistory()

    suspend fun addHiddenWord(word: HiddenWord)

    suspend fun removeHiddenWord(word: HiddenWord)

    suspend fun unhide(key: SubKey)

    suspend fun setLinkDomainTrusted(domain: String, trusted: Boolean)

    fun cancelTrackerLogin(service: TrackerService)

    fun beginTrackerLogin(service: TrackerService, client: TrackerClient): String

    /** The receiver a loopback client's sign-in comes back to; open it before the browser. */
    fun openTrackerRedirect(): LoopbackRedirect

    suspend fun completeTrackerLogin(redirectUrl: String): TrackerLoginResult

    suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome

    suspend fun exportOpml(): String

    suspend fun export(sections: Set<BackupSection>, password: String?): ByteArray

    suspend fun restore(preview: RestorePreview, trusted: Set<String>, sections: Set<BackupSection>, mode: RestoreMode): RestoreResult

    fun categoryMode(): Flow<CategoryMode>

    suspend fun setCategoryMode(mode: CategoryMode)

    suspend fun clearCategories()

    fun failed(): Flow<List<Subscription>>

    suspend fun addRssFeed(input: String): Subscription

    suspend fun importServer(fileName: String, text: String): TunnelImport

    suspend fun removeServer(name: String)

    suspend fun clearHistory(source: String)

    fun hasFrequentChannels(): Flow<Boolean>

    fun refreshLater()

    fun stopRefresh()

    fun updateOverview(): Flow<List<SourceOverview>>

    suspend fun channelUpdates(source: String): List<ChannelUpdate>
}

/**
 * The Settings destination's ViewModel (docs/ui.md) over [PrefStore] and the repositories: it hands the pages [model], one [SettingsModel], as
 * PairingViewModel hands out its events. Devices keeps its own ViewModels (DevicesViewModel, PairingViewModel), Sources its ExtensionsViewModel.
 * The open category and section live in the navigator, which saves them.
 */
internal class SettingsViewModel(
    override val prefs: PrefStore,
    private val feed: FeedRepository,
    private val streams: StreamRepository,
    private val browse: BrowseRepository,
    private val channels: ChannelRepository,
    private val gatekeeper: ContentGatekeeper,
    private val backup: BackupRepository,
    private val groups: GroupRepository,
    private val subscriptions: SubscriptionRepository,
    private val extensions: ExtensionRepository,
    private val history: HistoryRepository,
    private val tunnel: TunnelControl,
    private val trackerLogin: TrackerLogin,
    device: DeviceState,
    override val networkPreferences: NetworkPreferences,
    override val tunnelProviders: TunnelProviders,
    override val lockSecrets: LockSecrets,
    override val trackers: TrackerConfig,
    private val downloads: DownloadManager,
    private val books: LocalBookRepository,
    private val platform: PlayerPlatform,
    // why: work a page starts that must outlive it (the downloads move, a restore from the removed list) runs here, not in viewModelScope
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
    override val offersSystemLevels: Boolean get() = platform.levels.offersSystem

    override fun requestSystemBrightness(): Boolean = platform.levels.requestSystemBrightness()

    override fun now(): Long = clock()

    override fun launchInBackground(block: suspend () -> Unit) {
        background.launch { block() }
    }

    override fun restoreRemovedDownload(key: String) {
        background.launch { prefs.restoreRemovedDownload(key) }
    }

    override fun downloadLocations(): List<DownloadLocation> = downloads.locations()

    override suspend fun downloadLocation(): DownloadLocation = downloads.currentLocation()

    override suspend fun moveDownloads(to: DownloadLocation) = downloads.moveTo(to)

    override fun fontFile(ref: String): Path? = books.fontFile(ref)

    override suspend fun importFont(bytes: ByteArray, loads: (Path) -> Boolean): String = books.importFont(bytes, loads)

    override fun installedExtensions(): Flow<List<InstalledExtension>> = extensions.installed()

    override fun integrationServer(s: IntegrationServer): Flow<String> = streams.integrationServer(s)

    override suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean = streams.setIntegrationServer(s, raw)

    override suspend fun clearSearchHistory() = browse.clearSearchHistory()

    override suspend fun addHiddenWord(word: HiddenWord) = channels.addHiddenWord(word)

    override suspend fun removeHiddenWord(word: HiddenWord) = channels.removeHiddenWord(word)

    override suspend fun unhide(key: SubKey) = channels.unhide(key)

    override suspend fun setLinkDomainTrusted(domain: String, trusted: Boolean) = gatekeeper.setLinkDomainTrusted(domain, trusted)

    override fun cancelTrackerLogin(service: TrackerService) = trackerLogin.cancel(service)

    override fun beginTrackerLogin(service: TrackerService, client: TrackerClient): String = trackerLogin.begin(service, client)

    override fun openTrackerRedirect(): LoopbackRedirect = trackerLogin.openRedirect()

    override suspend fun completeTrackerLogin(redirectUrl: String): TrackerLoginResult = trackerLogin.complete(redirectUrl)

    override suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome = backup.openFile(name, bytes)

    override suspend fun exportOpml(): String = backup.exportOpml()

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

    override fun updateOverview(): Flow<List<SourceOverview>> = feed.updateOverview()

    override suspend fun channelUpdates(source: String): List<ChannelUpdate> = feed.channelUpdates(source)
}

/** The installed extensions, null until first loaded; kept by the tab (#433), so a return draws them in its first frame. */
@Composable
internal fun rememberInstalledExtensions(model: SettingsModel): List<InstalledExtension>? = rememberRetained("installed", model, null) { model.installedExtensions() }.value

/** Icon bytes of every installed extension that has a valid one, by extension id. */
@Composable
internal fun rememberInstalledIcons(model: SettingsModel): Map<String, ByteArray> = rememberRetained("extensionIcons", model, emptyMap()) {
    model.installedExtensions().map { list -> list.mapNotNull { e -> e.iconBytes()?.let { e.id to it } }.toMap() }
}.value
