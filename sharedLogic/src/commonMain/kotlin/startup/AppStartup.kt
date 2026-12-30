package io.gitlab.marcosfariasdev.tyba.sharedlogic.startup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.AutoBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.NetworkPolicy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.pruneCaches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ChannelCacheDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExtensionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubscriptionDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TextVariantDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionUsageRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedWrites
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.groups.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.history.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.onboarding.decideFirstRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.ComicArchives
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.sealPlainSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncShouldRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.titles.TitlesReload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.torrent.TorrentPlayback
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerPush
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.TrackingRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import okio.Path
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** Something start-up wants the user told. */
public sealed interface StartupNotice {
    /** The one-time category split kept some edited groups as the user's. */
    public data object CategoriesSplit : StartupNotice

    /** The first refresh could not update [count] subscriptions. */
    public data class RefreshFailed(val count: Int) : StartupNotice

    /** [count] subscriptions have no installed extension. */
    public data class NoExtension(val count: Int) : StartupNotice
}

/** What a refresh round wants the user told, in the order to tell it. */
public fun RefreshResult.notices(): List<StartupNotice> = listOfNotNull(
    StartupNotice.RefreshFailed(failed.size).takeIf { failed.isNotEmpty() },
    StartupNotice.NoExtension(noExtension).takeIf { noExtension > 0 },
)

/**
 * The app's start-up, which the entry points run through `App` ([start]), and the notices it and later refresh rounds leave for the user
 * ([notices]).
 */
public class AppStartup internal constructor(
    /** [BackgroundScope][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.BackgroundScope]. */
    private val backgroundScope: CoroutineScope,
    /** [Clock][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.Clock]. */
    private val clock: () -> Long,
    /** [IoDispatcher][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.IoDispatcher], for the cache pruning. */
    private val ioDispatcher: CoroutineDispatcher,
    /** [CacheDir][io.gitlab.marcosfariasdev.tyba.sharedlogic.core.CacheDir]. */
    private val cacheDir: Path,
    private val extensionRows: ExtensionDao,
    private val subscriptionRows: SubscriptionDao,
    private val channelCache: ChannelCacheDao,
    private val textVariants: TextVariantDao,
    private val syncHost: SyncHost,
    private val trackerPush: TrackerPush,
    private val prefs: PrefStore,
    private val networkPolicy: NetworkPolicy,
    private val history: HistoryRepository,
    private val extensions: ExtensionRepository,
    private val groups: GroupRepository,
    private val tracking: TrackingRepository,
    private val localBooks: LocalBookRepository,
    private val comics: ComicArchives,
    private val feed: FeedRepository,
    private val feedWrites: FeedWrites,
    private val playlists: PlaylistRepository,
    private val backup: BackupRepository,
    private val deviceSync: SyncService,
    private val titles: TitlesReload,
    private val torrents: TorrentPlayback,
    private val extensionUsage: ExtensionUsageRepository,
) {
    private val started = AtomicBoolean(false)
    private val channel = Channel<StartupNotice>(Channel.UNLIMITED)

    /** The notices [start] and [refreshAndReport] report; they wait in a buffer until collected, each reaching one collector. */
    public val notices: Flow<StartupNotice> = channel.receiveAsFlow()

    /**
     * Runs the app's start-up once, whatever screen shows first: one-time migrations, the first refresh,
     * the avatar prefetch, then the playlist sync and the auto-backup loops until [scope] ends.
     * [backupFolder] is the platform's folder for auto-backups. Later calls start nothing.
     * What the user should be told arrives on [notices].
     */
    public fun start(
        scope: CoroutineScope = backgroundScope,
        backupEvery: Duration = 1.hours,
        backupFolder: AutoBackupFolder,
    ) {
        if (!started.compareAndSet(false, true)) return
        prefs.prefsLoaded
        scope.launch { attempt { torrents.tidy() } }
        scope.launch {
            while (true) {
                attempt { history.prune(clock()) }
                attempt { extensionUsage.startAndPrune() }
                attempt { pruneCaches(channelCache, textVariants, cacheDir, ioDispatcher, clock()) }
                delay(1.days)
            }
        }
        scope.launch {
            // why: before anything below leaves a mark in the library, which is how an earlier start is told (docs/ui.md)
            attempt { prefs.decideFirstRun(extensionRows, subscriptionRows) }
            // why: first of what rewrites the library, so the plain copies are gone before anything else runs (ADR 0023)
            attempt { prefs.sealPlainSecrets() }
            // ADR 0004: pre-added on first run and on upgrade unless the user removed it
            attempt { extensions.seedOfficialRepo() }
            if (attempt { groups.splitCategoriesOnce() } == true) channel.send(StartupNotice.CategoriesSplit)
            attempt { tracking.seedScoreScales() }
            attempt { tracking.seedOnce() }
            attempt { feedWrites.composeStoredOnce() }
            // why: disk work off the start path, so sync and the first refresh do not wait on it
            launch { attempt { localBooks.prune() } }
            launch { attempt { comics.prune() } }
            // why: started before the first refresh, which then waits for what the other devices have
            if (attempt { prefs.prefValue(SyncOnPref) == true && networkPolicy.syncNetworkVerdict().first() != NetworkVerdict.NONE } == true) attempt { deviceSync.start() }
            launch { runDeviceSync() }
            // why: before the first refresh, so a work that round reloads anyway is skipped by the titles reload (docs/library.md)
            launch { attempt { titles.watchLanguage() } }
            attempt { feed.refresh(RefreshMode.SMART, RefreshTrigger.BACKGROUND) }?.notices()?.forEach { channel.send(it) }
            feed.fetchMissingAvatarsLater()
            launch { playlists.runPlaylistSync() }
            launch { trackerPush.run() }
            launch {
                while (true) {
                    attempt { backup.autoBackupIfDue(backupFolder) }
                    delay(backupEvery)
                }
            }
        }
    }

    /** Marks the start-up as run, so [start] starts nothing: a hot run keeps its seeded library as it is and off the network. */
    public fun skip() {
        started.store(true)
        prefs.prefsLoaded
    }

    /** Keeps device sync running while it is on and the platform allows it. */
    internal suspend fun runDeviceSync() = coroutineScope {
        launch { syncHost.network.drop(1).collect { if (deviceSync.isRunning) deviceSync.networkChanged() } }
        val shouldRun = combine(prefs.pref(SyncOnPref), syncHost.deviceSyncAllowed, prefs.pref(SyncReachablePref), ::syncShouldRun)
        val verdict = combine(shouldRun, networkPolicy.syncNetworkVerdict()) { run, v -> if (run) v else NetworkVerdict.NONE }
        // why: a start without a stored identity starts nothing, so sync starts again once the secret store has one; while sync is off that
        // changes nothing, or it would stop the server a pairing dialog started
        combine(verdict, deviceSync.storedIdentity) { v, identity -> v to identity.takeIf { v != NetworkVerdict.NONE } }.distinctUntilChanged().collect { (v, _) ->
            attempt {
                if (v == NetworkVerdict.NONE) {
                    deviceSync.stop()
                } else {
                    deviceSync.dialManualOnly(v == NetworkVerdict.MANUAL_ONLY)
                    deviceSync.start()
                }
            }
        }
    }

    /**
     * Runs a refresh round in the background scope, so it outlives the screen that asked for it: a cancelled screen would cancel
     * the round without its finish, and its stats and retries would not be stored. Its notices go where the start-up ones go ([notices]).
     */
    public fun refreshAndReport(mode: RefreshMode = RefreshMode.SMART): Job = backgroundScope.launch {
        feed.refresh(mode).notices().forEach { channel.send(it) }
    }
}

// why: loop-bound and scheduled: one failed step (offline, a broken extension, no backup folder) must not stop the steps after it; an Error is not caught, so it leaves as before
private suspend fun <T> attempt(block: suspend () -> T): T? = runCatchingExceptions { block() }.getOrNull()

/** Start-up ([AppStartup]) over the repositories it starts. */
// why: a getter, so each graph gets its own module: Koin keeps a single's instance in the module's definition, and the test graphs
// (`testGraph`) each build one that is never closed, so a shared module handed one test's instances to the next
public val startupModule: Module get() = module {
    single {
        AppStartup(
            backgroundScope = get(BackgroundScope),
            clock = get(Clock),
            ioDispatcher = get(IoDispatcher),
            cacheDir = get(CacheDir),
            extensionRows = get(),
            subscriptionRows = get(),
            channelCache = get(),
            textVariants = get(),
            syncHost = get(),
            trackerPush = get(),
            prefs = get(),
            networkPolicy = get(),
            history = get(),
            extensions = get(),
            groups = get(),
            tracking = get(),
            localBooks = get(),
            comics = get(),
            feed = get(),
            feedWrites = get(),
            playlists = get(),
            backup = get(),
            deviceSync = get(),
            titles = get(),
            torrents = get(),
            extensionUsage = get(),
        )
    }
}
