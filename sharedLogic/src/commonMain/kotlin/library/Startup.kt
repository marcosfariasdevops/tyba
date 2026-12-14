package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.pruneLocalBooks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.seedOfficialRepo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.AppNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.applyNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.watchNetwork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.NetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncOnPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncReachablePref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncNetworkVerdict
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.syncShouldRun
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.runTrackerPush
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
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
 * Runs the app's start-up once per library, whatever screen shows first: one-time migrations, the first refresh,
 * the avatar prefetch, then the playlist sync and the auto-backup loops until [scope] ends.
 * [backupFolder] is the platform's folder for auto-backups. Later calls start nothing.
 * What the user should be told arrives on [startupNotices].
 */
public fun Library.start(
    scope: CoroutineScope = this.scope,
    backupEvery: Duration = 1.hours,
    backupFolder: AutoBackupFolder,
) {
    if (!started.compareAndSet(false, true)) return
    prefsLoaded
    scope.launch {
        while (true) {
            attempt { history.prune(clock()) }
            attempt { pruneCaches() }
            delay(1.days)
        }
    }
    scope.launch {
        // why: first, so the plain copies are gone before anything else runs (ADR 0023)
        attempt { sealPlainSecrets() }
        // ADR 0004: pre-added on first run and on upgrade unless the user removed it
        attempt { seedOfficialRepo() }
        if (attempt { groups.splitCategoriesOnce() } == true) startupChannel.send(StartupNotice.CategoriesSplit)
        attempt { seedScoreScales() }
        attempt { tracking.seedOnce() }
        // why: disk work off the start path, so sync and the first refresh do not wait on it
        launch { attempt { pruneLocalBooks() } }
        // why: started before the first refresh, which then waits for what the other devices have
        if (attempt { prefValue(SyncOnPref) == true && syncNetworkVerdict().first() != NetworkVerdict.NONE } == true) attempt { deviceSync.start() }
        launch { runDeviceSync() }
        // why: before the first refresh, so a work that round reloads anyway is skipped by the titles reload (docs/library.md)
        launch { attempt { watchTitlesLanguage() } }
        attempt { feed.refresh(RefreshMode.SMART, RefreshTrigger.BACKGROUND) }?.notices()?.forEach { startupChannel.send(it) }
        feed.fetchMissingAvatarsLater()
        launch { runPlaylistSync() }
        launch { runTrackerPush() }
        launch {
            while (true) {
                attempt { autoBackupIfDue(backupFolder) }
                delay(backupEvery)
            }
        }
    }
}

/** Keeps device sync running while it is on and the platform allows it. */
internal suspend fun Library.runDeviceSync() = coroutineScope {
    launch { syncHost.network.drop(1).collect { if (deviceSync.isRunning) deviceSync.networkChanged() } }
    val shouldRun = combine(pref(SyncOnPref), syncHost.deviceSyncAllowed, pref(SyncReachablePref), ::syncShouldRun)
    combine(shouldRun, syncNetworkVerdict()) { run, v -> if (run) v else NetworkVerdict.NONE }.distinctUntilChanged().collect { v ->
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
 * Runs a [refresh] round in [Library.scope], so it outlives the screen that asked for it: a cancelled screen would cancel
 * the round without its finish, and its stats and retries would not be stored. Its notices go where the start-up ones go ([startupNotices]).
 */
public fun Library.refreshAndReport(mode: RefreshMode = RefreshMode.SMART): Job = scope.launch {
    feed.refresh(mode).notices().forEach { startupChannel.send(it) }
}

/** The notices [start] reports; they wait in a buffer until collected, each reaching one collector. */
public val Library.startupNotices: Flow<StartupNotice> get() = startupChannel.receiveAsFlow()

// why: one failed step (offline, a broken extension, no backup folder) must not stop the steps after it
private suspend fun <T> attempt(block: suspend () -> T): T? = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

// why: the stored proxy and resolver are read before anything can make a request, so the first one cannot go around them
internal fun Library.withNetwork(): Library = apply {
    AppNetwork.tunnelHooks = tunnelControl
    tunnelControl.start()
    runBlocking { applyNetwork() }
    watchNetwork()
}
