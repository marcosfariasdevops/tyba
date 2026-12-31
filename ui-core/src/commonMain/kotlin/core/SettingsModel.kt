package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupSection
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ImportOutcome
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MalExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.OpenedImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestorePreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.RestoreResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SubscriptionsExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.distractions.HiddenWord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.DownloadLocation
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.iconBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.UpdatesState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.CategoryMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelImport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelProviders
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentAccess
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerSignIns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.ChannelUpdate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import okio.Path

/**
 * What the settings pages read and do beyond their own settings (docs/ui.md): each page takes this one narrow interface instead of the whole graph.
 * The settings themselves are read and written on [prefs] with `rememberPref`, as every screen does; the rest are the few lists and actions of the pages.
 */
interface SettingsModel {
    val prefs: PrefStore

    // why: the pages get these helpers from the graph (networkModule, lockModule, and settingsModule, which builds the tunnel providers)
    val networkPreferences: NetworkPreferences
    val tunnelProviders: TunnelProviders
    val lockSecrets: LockSecrets

    /** The sign-in to a tracker, which goes on while the browser is in front. */
    val trackerSignIns: TrackerSignIns

    /** Whether the device has a system volume and brightness the player's gestures can change instead of the app's own. */
    val offersSystemLevels: Boolean

    /** Whether the player can skip silence and even out the loudness. */
    val offersAudioFilters: Boolean

    /** Whether the app may write the system brightness, for the gestures that change it; when not, asks the user for the permission and returns false. */
    fun requestSystemBrightness(): Boolean

    /** The dispatcher the OS colour correction is read on. */
    val ioDispatcher: CoroutineDispatcher

    val metered: StateFlow<Boolean>
    val tunnelState: StateFlow<TunnelState>
    val updates: StateFlow<UpdatesState>

    /** What the network lets torrents do now (ADR 0028); null in a build without an engine for them. */
    val torrentAccess: Flow<TorrentAccess>?

    /** Whether this build has Telegram (ADR 0029). */
    val hasTelegram: Boolean

    /** The wall clock, in epoch milliseconds. */
    fun now(): Long

    /** Runs [block] on the background scope, so it outlives the settings screen (moving the downloads folder). */
    fun launchInBackground(block: suspend () -> Unit)

    /**
     * [block]'s result, run on the background scope: a caller that is cancelled (its page was left) stops waiting, and [block] goes on.
     * What [block] throws reaches only a caller still waiting, so work that must tell its failure tells it inside [block].
     */
    suspend fun <T> outliving(block: suspend () -> T): T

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

    suspend fun setIntegrationServer(s: IntegrationServer, raw: String): Boolean

    suspend fun clearSearchHistory()

    suspend fun addHiddenWord(word: HiddenWord)

    suspend fun removeHiddenWord(word: HiddenWord)

    suspend fun unhide(key: SubKey)

    suspend fun setLinkDomainTrusted(domain: String, trusted: Boolean)

    /** What the picked file [name] is, and what another app's file holds; writes nothing. */
    suspend fun openImport(name: String, bytes: ByteArray): OpenedImport

    /** Opens a backup of this app, which [openImport] told apart. */
    suspend fun openFile(name: String, bytes: ByteArray): ImportOutcome

    /** The user's groups, one of which an export of subscriptions can hold alone. */
    fun userGroups(): Flow<List<Group>>

    /** The subscriptions of [group], or all of them for null, as OPML. */
    suspend fun exportOpml(group: Long?): String

    /** The YouTube channels of [group], or of all subscriptions for null, as the CSV of YouTube Takeout. */
    suspend fun exportYouTubeCsv(group: Long?): SubscriptionsExport

    /** The YouTube channels of [group], or of all subscriptions for null, as NewPipe's JSON. */
    suspend fun exportNewPipeJson(group: Long?): SubscriptionsExport

    /** The saved comics as a Mihon backup, those of each status in the category that [listNames] names. */
    suspend fun exportMihon(listNames: Map<TrackStatus, String>): MihonExport

    /** The saved manga when [comics], else the anime, as a MyAnimeList XML list. */
    suspend fun exportMal(comics: Boolean): MalExport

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

    suspend fun channelUpdates(source: String): List<ChannelUpdate>
}

/** The installed extensions, null until first loaded; kept by the tab (#433), so a return draws them in its first frame. */
@Composable
fun rememberInstalledExtensions(model: SettingsModel): List<InstalledExtension>? = rememberRetained("installed", model, null) { model.installedExtensions() }.value

/** Icon bytes of every installed extension that has a valid one, by extension id. */
@Composable
fun rememberInstalledIcons(model: SettingsModel): Map<String, ByteArray> = rememberRetained("extensionIcons", model, emptyMap()) {
    model.installedExtensions().map { list -> list.mapNotNull { e -> e.iconBytes()?.let { e.id to it } }.toMap() }
}.value
