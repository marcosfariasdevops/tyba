package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.bookmarks.BookmarkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.browse.BrowseRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.ChannelRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BooksDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DefaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.DeviceState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ChatConnector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ContentGatekeeper
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.HttpFetcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.Pacers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.SourceCalls
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.StoreWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedReads
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.BrandingCache
import io.gitlab.marcosfariasdev.tyba.sharedlogic.lock.LockSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.Copies
import io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.MediaLinkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.NetworkPreferences
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.TunnelControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.queue.QueueRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.WorkReaderSettings
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesFeed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.series.SeriesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.startup.AppStartup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.stream.StreamRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SourceRelay
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.ThisDevice
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerLogin
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UpdatesRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import okio.Path
import org.koin.core.Koin

/**
 * The screens' way into the graph while they move to ViewModels (#716): each member is the instance Koin builds, looked up in [graph] when
 * first read. Nothing below the UI takes it; it goes once the screens no longer do (#951).
 */
public class Library(private val graph: Koin) {
    internal val db: TybaDatabase by lazy { graph.get() }
    public val http: HttpClient by lazy { graph.get() }
    public val extensionHttp: HttpFetcher by lazy { graph.get() }

    /** [BackgroundScope]. */
    public val scope: CoroutineScope by lazy { graph.get(BackgroundScope) }

    /** [Clock]. */
    public val clock: () -> Long by lazy { graph.get(Clock) }
    public val chatConnector: ChatConnector by lazy { graph.get() }
    public val pacers: Pacers by lazy { graph.get() }
    internal val storeWrites: StoreWrites by lazy { graph.get() }

    /** [CacheDir]. */
    public val cacheDir: Path by lazy { graph.get(CacheDir) }

    /** [BooksDir]. */
    public val booksDir: Path by lazy { graph.get(BooksDir) }

    /** [IoDispatcher]. */
    public val ioDispatcher: CoroutineDispatcher by lazy { graph.get(IoDispatcher) }

    /** [DefaultDispatcher]. */
    internal val defaultDispatcher: CoroutineDispatcher by lazy { graph.get(DefaultDispatcher) }
    public val prefs: PrefStore by lazy { graph.get() }
    public val device: DeviceState by lazy { graph.get() }
    public val syncHost: SyncHost by lazy { graph.get() }
    public val networkPolicy: NetworkPolicy by lazy { graph.get() }
    public val networkPreferences: NetworkPreferences by lazy { graph.get() }
    public val tunnelControl: TunnelControl by lazy { graph.get() }
    public val sourceRelay: SourceRelay by lazy { graph.get() }
    public val sourceCalls: SourceCalls by lazy { graph.get() }
    public val gatekeeper: ContentGatekeeper by lazy { graph.get() }
    public val browse: BrowseRepository by lazy { graph.get() }
    public val extensions: ExtensionRepository by lazy { graph.get() }
    public val channels: ChannelRepository by lazy { graph.get() }
    public val seriesRepository: SeriesRepository by lazy { graph.get() }
    internal val seriesFeed: SeriesFeed by lazy { graph.get() }
    public val bookmarkRepository: BookmarkRepository by lazy { graph.get() }
    public val localBooks: LocalBookRepository by lazy { graph.get() }
    public val playlistRepository: PlaylistRepository by lazy { graph.get() }
    public val queueRepository: QueueRepository by lazy { graph.get() }
    public val mediaLinkRepository: MediaLinkRepository by lazy { graph.get() }
    public val tracking: TrackingRepository by lazy { graph.get() }
    internal val trackerPush: TrackerPush by lazy { graph.get() }
    public val updates: UpdatesRepository by lazy { graph.get() }
    public val backup: BackupRepository by lazy { graph.get() }
    public val streams: StreamRepository by lazy { graph.get() }
    public val feed: FeedRepository by lazy { graph.get() }
    internal val feedWrites: FeedWrites by lazy { graph.get() }
    internal val feedReads: FeedReads by lazy { graph.get() }
    internal val copies: Copies by lazy { graph.get() }
    public val subscriptions: SubscriptionRepository by lazy { graph.get() }
    public val titles: TitlesReload by lazy { graph.get() }
    public val history: HistoryRepository by lazy { graph.get() }
    public val groups: GroupRepository by lazy { graph.get() }
    public val artwork: ArtworkRepository by lazy { graph.get() }
    public val branding: BrandingCache by lazy { graph.get() }
    public val trackerLogin: TrackerLogin by lazy { graph.get() }
    public val deviceSync: SyncService by lazy { graph.get() }
    public val thisDevice: ThisDevice by lazy { graph.get() }
    public val watchTogether: WatchTogether by lazy { graph.get() }
    public val startup: AppStartup by lazy { graph.get() }
    public val workReader: WorkReaderSettings by lazy { graph.get() }
    public val lockSecrets: LockSecrets by lazy { graph.get() }
    public val linkResolver: LinkResolver by lazy { graph.get() }
}
