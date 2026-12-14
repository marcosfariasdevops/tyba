package io.gitlab.marcosfariasdev.tyba.sharedlogic.startup

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.AutoBackupFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.BackupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.ExtensionRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.FeedRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.GroupRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.HistoryRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlaylistRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshMode
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshResult
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.RefreshTrigger
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TitlesReload
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.TrackingRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefsLoaded
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pruneCaches
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.sealPlainSecrets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncNetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncShouldRun
import kotlinx.coroutines.CancellationException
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
import org.koin.core.module.Module
import org.koin.dsl.module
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
 * ([notices]). [library] serves the settings, the device sync's network verdict, the secret sealing and the cache pruning until they move
 * off it (#724).
 */
public class AppStartup internal constructor(
    private val library: Library,
    private val history: HistoryRepository,
    private val extensions: ExtensionRepository,
    private val groups: GroupRepository,
    private val tracking: TrackingRepository,
    private val localBooks: LocalBookRepository,
    private val feed: FeedRepository,
    private val playlists: PlaylistRepository,
    private val backup: BackupRepository,
    private val deviceSync: SyncService,
    private val titles: TitlesReload,
) {
    private val started = java.util.concurrent.atomic.AtomicBoolean()
    private val channel = Channel<StartupNotice>(Channel.UNLIMITED)

    /** The notices [start] and [refreshAndReport] report; they wait in a buffer until collected, each reaching one collector. */
    public val notices: Flow<StartupNotice> = channel.receiveAsFlow()

    /**
     * Runs the app's start-up once per library, whatever screen shows first: one-time migrations, the first refresh,
     * the avatar prefetch, then the playlist sync and the auto-backup loops until [scope] ends.
     * [backupFolder] is the platform's folder for auto-backups. Later calls start nothing.
     * What the user should be told arrives on [notices].
     */
    public fun start(
        scope: CoroutineScope = library.scope,
        backupEvery: Duration = 1.hours,
        backupFolder: AutoBackupFolder,
    ) {
        if (!started.compareAndSet(false, true)) return
        library.prefsLoaded
        scope.launch {
            while (true) {
                attempt { history.prune(library.clock()) }
                attempt { library.pruneCaches() }
                delay(1.days)
            }
        }
        scope.launch {
            // why: first, so the plain copies are gone before anything else runs (ADR 0023)
            attempt { library.sealPlainSecrets() }
            // ADR 0004: pre-added on first run and on upgrade unless the user removed it
            attempt { extensions.seedOfficialRepo() }
            if (attempt { groups.splitCategoriesOnce() } == true) channel.send(StartupNotice.CategoriesSplit)
            attempt { tracking.seedScoreScales() }
            attempt { tracking.seedOnce() }
            // why: disk work off the start path, so sync and the first refresh do not wait on it
            launch { attempt { localBooks.prune() } }
            // why: started before the first refresh, which then waits for what the other devices have
            if (attempt { library.prefValue(SyncOnPref) == true && library.syncNetworkVerdict().first() != NetworkVerdict.NONE } == true) attempt { deviceSync.start() }
            launch { runDeviceSync() }
            // why: before the first refresh, so a work that round reloads anyway is skipped by the titles reload (docs/library.md)
            launch { attempt { titles.watchLanguage() } }
            attempt { feed.refresh(RefreshMode.SMART, RefreshTrigger.BACKGROUND) }?.notices()?.forEach { channel.send(it) }
            feed.fetchMissingAvatarsLater()
            launch { playlists.runPlaylistSync() }
            launch { library.trackerPush.run() }
            launch {
                while (true) {
                    attempt { backup.autoBackupIfDue(backupFolder) }
                    delay(backupEvery)
                }
            }
        }
    }

    /** Keeps device sync running while it is on and the platform allows it. */
    internal suspend fun runDeviceSync() = coroutineScope {
        launch { library.syncHost.network.drop(1).collect { if (deviceSync.isRunning) deviceSync.networkChanged() } }
        val shouldRun = combine(library.pref(SyncOnPref), library.syncHost.deviceSyncAllowed, library.pref(SyncReachablePref), ::syncShouldRun)
        combine(shouldRun, library.syncNetworkVerdict()) { run, v -> if (run) v else NetworkVerdict.NONE }.distinctUntilChanged().collect { v ->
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
     * Runs a refresh round in the library's background scope, so it outlives the screen that asked for it: a cancelled screen would cancel
     * the round without its finish, and its stats and retries would not be stored. Its notices go where the start-up ones go ([notices]).
     */
    public fun refreshAndReport(mode: RefreshMode = RefreshMode.SMART): Job = library.scope.launch {
        feed.refresh(mode).notices().forEach { channel.send(it) }
    }
}

// why: one failed step (offline, a broken extension, no backup folder) must not stop the steps after it
private suspend fun <T> attempt(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

/** Start-up; the platform's `Library` holds the instance while the split from it goes on, so both hand out the same one. */
public val startupModule: Module = module {
    single { get<Library>().startup }
}
