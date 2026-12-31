package io.gitlab.marcosfariasdev.tyba.sharedlogic.backup

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.errorText
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAuthException
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerListed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.Trackers
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.ImportedWork
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

private val TrackerService.app: ForeignApp get() = when (this) {
    TrackerService.ANILIST -> ForeignApp.ANILIST
    TrackerService.MAL -> ForeignApp.MYANIMELIST
}

/** Whether a file of the lists of this service can be imported ([ForeignImports.open]), which needs no account. */
public val TrackerService.hasListFile: Boolean get() = importFormats.any { it.app == app }

/** [TrackerLists] over the accounts in [prefs]. Koin builds it in `repositoryModule`. */
internal class AccountLists(private val prefs: PrefStore, private val trackers: Trackers, private val defaultDispatcher: CoroutineDispatcher) : TrackerLists {
    // why: user-triggered; whatever the service answers is told on the screen
    override suspend fun read(service: TrackerService, onRead: (ForeignKind, Int) -> Unit): ReadLists = runCatchingExceptions {
        val account = signedIn(service) ?: return ReadLists.SignedOut
        try {
            lists(service, account, onRead)
        } catch (ignored: TrackerAuthException) {
            // why: a token can die before its stated expiry; one new token and one more try tell that from a revoked sign-in
            val renewed = renewed(service, account) ?: return ReadLists.SignedOut
            try {
                lists(service, renewed, onRead)
            } catch (ignored: TrackerAuthException) {
                signOut(service, renewed)
                ReadLists.SignedOut
            }
        }
    }.getOrElse { e -> ReadLists.Failed(e.errorText()) }

    private suspend fun signedIn(service: TrackerService): TrackerAccount? = prefs.prefValue(trackerAccountPref(service))?.takeUnless { it.needsLogin }

    private suspend fun signOut(service: TrackerService, account: TrackerAccount) = prefs.setIf(trackerAccountPref(service), account, account.copy(needsLogin = true))

    /** The account with a token that [refused] does not have; null once the service wants a new sign-in. */
    private suspend fun renewed(service: TrackerService, refused: TrackerAccount): TrackerAccount? = trackers.renewing(service) {
        // why: the push may have renewed it meanwhile
        val now = signedIn(service)
        if (now != refused) return@renewing now
        val new = try {
            trackers[service].renew(refused)
        } catch (ignored: TrackerAuthException) {
            null
        }
        if (new == null) {
            signOut(service, refused)
            return@renewing null
        }
        if (prefs.setIf(trackerAccountPref(service), refused, new)) new else signedIn(service)
    }

    // why: a list of thousands is a reply of megabytes, too long to read on the main thread
    private suspend fun lists(service: TrackerService, account: TrackerAccount, onRead: (ForeignKind, Int) -> Unit): ReadLists = withContext(defaultDispatcher) {
        val series = trackers[service].list(account, comic = false) { onRead(ForeignKind.SERIES, it) }
        val comics = trackers[service].list(account, comic = true) { onRead(ForeignKind.COMICS, it) }
        val works = series.map { it.work(service, ContentType.VIDEO) } + comics.map { it.work(service, ContentType.COMIC) }
        ReadLists.Ready(ForeignPreview(service.app, ForeignLibrary(works = works), account = account.userName))
    }
}

private fun TrackerListed.work(service: TrackerService, type: ContentType) = ForeignWork(
    ref = ids.getValue(service.scheme),
    work = ImportedWork(
        type, title, "", null, entry.status,
        score = entry.score,
        tags = emptyList(),
        startedOn = entry.startedOn, finishedOn = entry.finishedOn,
        // why: as in the file of a list, a work is added when it is linked
        addedAtMillis = 0,
        total = total, repeats = entry.repeats, notes = notes, progress = entry.progress,
        ids = ids,
    ),
    link = page,
)
