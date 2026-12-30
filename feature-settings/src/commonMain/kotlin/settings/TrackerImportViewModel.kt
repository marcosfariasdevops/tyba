package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ForeignPreview
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.ReadLists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.TrackerLists
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerAccount
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.TrackerSignIns
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerAccountPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers.trackerClientIdPref
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Where the dialog that imports the lists of a tracking service is, until what it read is a preview like that of a file. */
sealed interface ListsStep {
    /** Which service, and from its account or a file. */
    data object Choose : ListsStep

    /** Nobody is signed in to [service]. [refused]: the service ended the sign-in while its lists were read. */
    data class Connect(val service: TrackerService, val refused: Boolean = false) : ListsStep

    /** The lists of [user] are being read; [read] has how many works so far, once a kind began. */
    data class Reading(val service: TrackerService, val user: String, val read: Map<ForeignKind, Int> = emptyMap()) : ListsStep

    /** [service] could not be asked, for [reason]. */
    data class Failed(val service: TrackerService, val reason: String) : ListsStep

    /** The lists of the account of [service] hold nothing. */
    data class Empty(val service: TrackerService) : ListsStep
}

/** What that dialog draws; [step] is null while it is closed. */
data class TrackerImportUiState(
    val step: ListsStep? = null,
    /** The user name of each service that someone is signed in to. */
    val users: Map<TrackerService, String> = emptyMap(),
    /** The service whose sign-in waits for the browser. */
    val signingIn: TrackerService? = null,
    /** The service whose sign-in did not finish. */
    val signInFailed: TrackerService? = null,
    /** What was read, until [TrackerImportViewModel.taken]. */
    val ready: ForeignPreview? = null,
)

/**
 * The import of the lists of a tracking service (docs/backup.md): the choice of the service and the way, the sign-in where there is none, and one
 * reading of the account by [lists]. What it reads goes on as the preview of a file does ([ForeignImportViewModel]).
 */
class TrackerImportViewModel(private val lists: TrackerLists, private val prefs: PrefStore, private val signIns: TrackerSignIns) : ViewModel() {
    private data class Dialog(val step: ListsStep? = null, val ready: ForeignPreview? = null)

    private val dialog = MutableStateFlow(Dialog())
    private val shown = MutableStateFlow(false)
    private var running: Job? = null

    private val accounts = combine(TrackerService.entries.map { prefs.pref(trackerAccountPref(it)) }) { all ->
        TrackerService.entries.zip(all.toList()).mapNotNull { (service, account) -> account?.takeUnless { it.needsLogin }?.let { service to it.userName } }.toMap()
    }

    val uiState: StateFlow<TrackerImportUiState> = combine(dialog, accounts, signIns.current) { dialog, users, signIn ->
        TrackerImportUiState(dialog.step, users, signingIn = signIn?.takeIf { !it.failed }?.service, signInFailed = signIn?.takeIf { it.failed }?.service, ready = dialog.ready)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, TrackerImportUiState())

    /** Whether the dialog is on screen, which it is not while the page of the Client ID covers it. */
    fun shown(on: Boolean) {
        shown.value = on
    }

    /** Opens the dialog on the choice. */
    fun open() = show(ListsStep.Choose)

    /** Reads the lists of the account of [service], after a sign-in where there is none. */
    fun fromAccount(service: TrackerService) {
        running?.cancel()
        running = viewModelScope.launch { read(service) }
    }

    /** Signs in to [service] with the Client ID this device holds, through [open], which shows a page in the browser; [onNoId] is for a device that holds none. */
    fun connect(service: TrackerService, open: (String) -> Boolean, onNoId: () -> Unit) {
        viewModelScope.launch {
            val id = prefs.prefValue(trackerClientIdPref(service))
            if (id == null) onNoId() else signIns.start(service, id, open)
        }
    }

    /** Closes the dialog, and gives up a reading or a sign-in that it waits for. */
    fun close() {
        val waited = (dialog.value.step as? ListsStep.Connect)?.service
        if (waited != null && signIns.current.value?.service == waited) signIns.forget()
        show(null)
    }

    /** The preview was handed on. */
    fun taken() {
        dialog.value = Dialog()
    }

    private fun show(step: ListsStep?) {
        running?.cancel()
        dialog.value = Dialog(step)
    }

    private suspend fun read(service: TrackerService) {
        var refused = false
        while (true) {
            val account = signedIn(service, refused)
            dialog.value = Dialog(ListsStep.Reading(service, account.userName))
            val read = lists.read(service) { kind, works -> progress(kind, works) }
            when (read) {
                is ReadLists.Ready -> dialog.value = if (read.preview.counts.isEmpty()) Dialog(ListsStep.Empty(service)) else Dialog(ready = read.preview)
                is ReadLists.Failed -> dialog.value = Dialog(ListsStep.Failed(service, read.reason))
                ReadLists.SignedOut -> refused = true
            }
            if (read != ReadLists.SignedOut) return
        }
    }

    /** The account of [service], once there is one: the dialog asks for the sign-in meanwhile, which can also end on a page of its own. */
    private suspend fun signedIn(service: TrackerService, refused: Boolean): TrackerAccount {
        val account = prefs.pref(trackerAccountPref(service))
        account.first()?.takeUnless { it.needsLogin }?.let { return it }
        dialog.value = Dialog(ListsStep.Connect(service, refused))
        // why: a sign-in made later for something else must not read the lists behind the person's back
        return combine(account, shown) { now, shown -> now?.takeIf { shown && !it.needsLogin } }.filterNotNull().first()
    }

    private fun progress(kind: ForeignKind, works: Int) = dialog.update { now ->
        val step = now.step as? ListsStep.Reading ?: return@update now
        Dialog(step.copy(read = step.read + (kind to works)))
    }
}
