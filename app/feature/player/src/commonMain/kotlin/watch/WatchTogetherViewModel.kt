package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.PlayerRes
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_ended
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_network_error
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_reject_host_only
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_reject_invalid
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_reject_no_item
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_reject_not_host
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_reject_not_participant
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_reject_permission_denied
import io.gitlab.marcosfariasdev.tyba.featureplayer.resources.watch_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.SyncService
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.toWire
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ActiveWatch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.Command
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.ReaderPosition
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.RejectReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.SessionControl
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchGuest
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchHost
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchInvite
import io.gitlab.marcosfariasdev.tyba.sharedlogic.watch.WatchTogether
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okio.IOException
import org.jetbrains.compose.resources.StringResource

private val RejectReason.message: StringResource
    get() = when (this) {
        RejectReason.HOST_ONLY -> PlayerRes.string.watch_reject_host_only
        RejectReason.NOT_HOST -> PlayerRes.string.watch_reject_not_host
        RejectReason.NO_ITEM -> PlayerRes.string.watch_reject_no_item
        RejectReason.INVALID -> PlayerRes.string.watch_reject_invalid
        RejectReason.NOT_PARTICIPANT -> PlayerRes.string.watch_reject_not_participant
        RejectReason.PERMISSION_DENIED -> PlayerRes.string.watch_reject_permission_denied
    }

/** What Watch together's dialogs and sheets draw (docs/ui.md): the invite link entry, the join, the end confirmation and the participants sheet. */
data class WatchTogetherUiState(
    /** Whether the invite link entry is open. */
    val enteringLink: Boolean = false,

    /** The invite link waiting for confirmation. */
    val link: String? = null,
    val joining: WatchJoin? = null,
    val working: Boolean = false,
    val participants: SessionControl? = null,
    val queueOpen: Boolean = false,
    val ending: WatchEndRequest? = null,
    val invitation: Pair<WatchHost, WatchInvite>? = null,
)

/**
 * Watch together's state over [watch] (docs/ui.md): the invite sheet, the join, the end confirmation and the participants sheet. The pasted or scanned [link]
 * and whether the link entry is open live in [handle], so they survive process death. [messages] carries the resources the destination shows: a network error,
 * a session that ended and a rejected command.
 */
class WatchTogetherViewModel(val watch: WatchTogether, private val deviceSync: SyncService, private val handle: SavedStateHandle) : ViewModel() {
    private val state = MutableStateFlow(
        WatchTogetherUiState(
            enteringLink = handle.get<Boolean>(ENTERING_LINK) ?: false,
            link = handle.get<String>(LINK),
        ),
    )

    /** What the watch together dialogs and sheets draw. */
    val uiState: StateFlow<WatchTogetherUiState> = state.asStateFlow()

    private val outbox = Channel<WatchMessage>(Channel.BUFFERED)

    /** What the destination shows as notices, once each. */
    val messages: Flow<WatchMessage> = outbox.receiveAsFlow()

    init {
        viewModelScope.launch {
            var wasActive = false
            watch.session.collectLatest { session ->
                if (session == null && wasActive) outbox.send(WatchMessage(PlayerRes.string.watch_ended))
                wasActive = session != null
                session?.rejections?.collect { outbox.send(WatchMessage(it.message)) }
            }
        }
    }

    /** Opens or closes the invite link entry. */
    fun setEnteringLink(entering: Boolean) {
        if (entering && refused()) return
        state.update { it.copy(enteringLink = entering) }
        handle[ENTERING_LINK] = entering
    }

    /** Shows [link] as the invite waiting for confirmation; null clears it. */
    fun setLink(link: String?) {
        state.update { it.copy(link = link) }
        handle[LINK] = link
    }

    /** Takes an opened watch link: closes the link entry and shows the link for confirmation. */
    fun presentLink(link: String) {
        if (refused()) return
        state.update { it.copy(enteringLink = false, link = link) }
        handle[ENTERING_LINK] = false
        handle[LINK] = link
    }

    fun start(item: PlayItem, positionMillis: Long, reader: ReaderPosition?) {
        if (watch.active.value != null) return
        act {
            val host = watch.host()
            watch.session.value?.command(Command.Open(item.toWire(), positionMillis.coerceAtLeast(0), reader))
            issueInvite(host)
        }
    }

    fun newInvite(host: WatchHost) = act { issueInvite(host) }

    private suspend fun issueInvite(host: WatchHost) {
        if ((watch.active.value as? ActiveWatch.Hosting)?.host !== host) return
        val invite = try {
            host.invite()
        } catch (e: IllegalStateException) {
            // why: a cancellation is an IllegalStateException too, and one of this coroutine is not the host's to explain
            if (e is CancellationException) currentCoroutineContext().ensureActive()
            if ((watch.active.value as? ActiveWatch.Hosting)?.host !== host || host.port.value == null) return
            throw e
        }
        state.update { it.copy(invitation = host to invite, participants = null) }
    }

    fun closeInvite() {
        state.update { it.copy(invitation = null) }
    }

    fun join(invite: WatchInvite) = act {
        val joining = WatchJoin(invite, watch.join(invite, deviceSync.name()))
        state.update { it.copy(joining = joining, link = null) }
        handle[LINK] = null
    }

    /** Clears the join dialog [join] when it is still the one shown. */
    fun clearJoining(join: WatchJoin) {
        state.update { if (it.joining === join) it.copy(joining = null) else it }
    }

    /** Leaves the join whose dialog [join] opened. */
    fun leaveJoin(join: WatchJoin) {
        viewModelScope.launch { join.guest.leave() }
    }

    /** Sends [command] to the running [session]. */
    fun command(session: SessionControl, command: Command) {
        viewModelScope.launch { session.command(command) }
    }

    /** Opens the participants sheet for [session]. */
    fun showParticipants(session: SessionControl) {
        state.update { it.copy(participants = session) }
    }

    fun closeParticipants() {
        state.update { it.copy(participants = null) }
    }

    /** Closes the participants sheet and opens the queue sheet. */
    fun openQueue() {
        state.update { it.copy(participants = null, queueOpen = true) }
    }

    fun closeQueue() {
        state.update { it.copy(queueOpen = false) }
    }

    fun requestEnd(expected: ActiveWatch, quit: ((ActiveWatch.Hosting) -> Unit)? = null) {
        if (watch.active.value !== expected) return
        when (expected) {
            is ActiveWatch.Hosting -> state.update { it.copy(ending = WatchEndRequest(expected, quit)) }
            is ActiveWatch.Guesting -> end(expected)
        }
    }

    fun cancelEnd() {
        state.update { it.copy(ending = null) }
    }

    fun confirmEnd(request: WatchEndRequest) {
        if (state.value.ending !== request) return
        state.update { it.copy(ending = null, participants = null) }
        val quit = request.quit
        if (quit == null) end(request.active) else quit(request.active)
    }

    private fun end(expected: ActiveWatch) = act {
        state.update { it.copy(participants = null) }
        watch.end(expected)
    }

    /** True on a platform without Watch together, after the notice that says so. */
    private fun refused(): Boolean {
        if (watch.available) return false
        outbox.trySend(WatchMessage(PlayerRes.string.watch_unavailable))
        return true
    }

    private fun act(action: suspend () -> Unit) {
        if (refused()) return
        if (state.value.working) return
        state.update { it.copy(working = true) }
        viewModelScope.launch {
            try {
                action()
            } catch (_: IOException) {
                outbox.send(WatchMessage(PlayerRes.string.watch_network_error))
            } finally {
                state.update { it.copy(working = false) }
            }
        }
    }

    private companion object {
        const val LINK = "link"
        const val ENTERING_LINK = "enteringLink"
    }
}

data class WatchJoin(val invite: WatchInvite, val guest: WatchGuest)

data class WatchEndRequest(val active: ActiveWatch.Hosting, val quit: ((ActiveWatch.Hosting) -> Unit)?)
