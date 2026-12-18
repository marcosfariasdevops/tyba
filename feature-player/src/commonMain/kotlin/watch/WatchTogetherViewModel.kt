package io.gitlab.marcosfariasdev.tyba.sharedui.watch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import okio.IOException
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

private val RejectReason.message: StringResource
    get() = when (this) {
        RejectReason.HOST_ONLY -> PlayerRes.string.watch_reject_host_only
        RejectReason.NOT_HOST -> PlayerRes.string.watch_reject_not_host
        RejectReason.NO_ITEM -> PlayerRes.string.watch_reject_no_item
        RejectReason.INVALID -> PlayerRes.string.watch_reject_invalid
        RejectReason.NOT_PARTICIPANT -> PlayerRes.string.watch_reject_not_participant
        RejectReason.PERMISSION_DENIED -> PlayerRes.string.watch_reject_permission_denied
    }

/**
 * Watch together's state over [watch] (docs/ui.md): the invite sheet, the join, the end confirmation and the participants sheet. The pasted or scanned [link]
 * and whether the link entry is open live in [handle], so they survive process death; the rest holds live session objects and is Compose state.
 * [messages] carries the notices the destination shows: a network error, a session that ended and a rejected command.
 */
class WatchTogetherViewModel(val watch: WatchTogether, private val deviceSync: SyncService, private val handle: SavedStateHandle) : ViewModel() {
    private var enteringLinkState by mutableStateOf(handle.get<Boolean>(ENTERING_LINK) ?: false)
    private var linkState by mutableStateOf(handle.get<String>(LINK))

    /** Whether the invite link entry is open. */
    var enteringLink: Boolean
        get() = enteringLinkState
        set(value) {
            enteringLinkState = value
            handle[ENTERING_LINK] = value
        }

    /** The invite link waiting for confirmation. */
    var link: String?
        get() = linkState
        set(value) {
            linkState = value
            handle[LINK] = value
        }

    var joining by mutableStateOf<WatchJoin?>(null)
    var working by mutableStateOf(false)
        private set
    var participants by mutableStateOf<SessionControl?>(null)
    var queueOpen by mutableStateOf(false)
    var ending by mutableStateOf<WatchEndRequest?>(null)
        private set
    var invitation by mutableStateOf<Pair<WatchHost, WatchInvite>?>(null)
        private set

    private val outbox = Channel<String>(Channel.BUFFERED)

    /** What the destination shows as notices, once each. */
    val messages: Flow<String> = outbox.receiveAsFlow()

    val scope: CoroutineScope get() = viewModelScope

    init {
        viewModelScope.launch {
            var wasActive = false
            watch.session.collectLatest { session ->
                if (session == null && wasActive) outbox.send(getString(PlayerRes.string.watch_ended))
                wasActive = session != null
                session?.rejections?.collect { outbox.send(getString(it.message)) }
            }
        }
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
            if ((watch.active.value as? ActiveWatch.Hosting)?.host !== host || host.port.value == null) return
            throw e
        }
        invitation = host to invite
        participants = null
    }

    fun closeInvite() {
        invitation = null
    }

    fun join(invite: WatchInvite) = act {
        joining = WatchJoin(invite, watch.join(invite, deviceSync.name()))
        link = null
    }

    fun requestEnd(expected: ActiveWatch, quit: ((ActiveWatch.Hosting) -> Unit)? = null) {
        if (watch.active.value !== expected) return
        when (expected) {
            is ActiveWatch.Hosting -> ending = WatchEndRequest(expected, quit)
            is ActiveWatch.Guesting -> end(expected)
        }
    }

    fun cancelEnd() {
        ending = null
    }

    fun confirmEnd(request: WatchEndRequest) {
        if (ending !== request) return
        ending = null
        participants = null
        val quit = request.quit
        if (quit == null) end(request.active) else quit(request.active)
    }

    private fun end(expected: ActiveWatch) = act {
        participants = null
        watch.end(expected)
    }

    private fun act(action: suspend () -> Unit) {
        if (working) return
        working = true
        viewModelScope.launch {
            try {
                action()
            } catch (_: IOException) {
                outbox.send(getString(PlayerRes.string.watch_network_error))
            } finally {
                working = false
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
