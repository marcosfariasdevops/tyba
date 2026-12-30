package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncDao
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okio.IOException
import kotlin.concurrent.Volatile
import kotlin.coroutines.coroutineContext

/** Both directions of one connection to a peer, one [Message] at a time. */
internal interface MessageChannel {
    suspend fun send(m: Message)

    /** Null once the peer has closed its side. */
    suspend fun receive(): Message?
    fun close()

    /** How long [receive] waits for a frame before the connection counts as gone. */
    fun readTimeout(millis: Int) {}
}

/** How long closing a connection waits for the peer's close_notify. */
private const val CLOSE_WAIT_MILLIS = 1

/** Closes this socket without waiting for the peer, which also ends a dial, handshake, read or write under way on it. Never throws. */
internal fun TlsSocket.closeNow() {
    // why: closing a TLS socket reads until the peer answers its close_notify or the read timeout ends, and a peer waiting on its
    // user (a pairing code, up to 2 min) or a silent member (90 s) answers late. Nothing is read after close, so the wait is cut short (#541)
    val _ = runCatching { soTimeout = CLOSE_WAIT_MILLIS }
    val _ = runCatching { close() }
}

/** The production [MessageChannel]: length-prefixed frames over a TLS socket. */
internal class SocketChannel(private val socket: TlsSocket, private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO) : MessageChannel {
    private val writeLock = Mutex()

    /** The largest frame [receive] takes; small until the peer is admitted. */
    @Volatile var maxFrameBytes: Int = MAX_GREETING_FRAME_BYTES

    private var saidGoodbye = false

    // why: whoever closes says goodbye while the session's own senders still run, and the goodbye is the last thing the peer hears
    override suspend fun send(m: Message) = writeLock.withLock {
        if (saidGoodbye) throw IOException("the goodbye was sent")
        saidGoodbye = m is Message.Bye
        withContext(ioDispatcher) { socket.output.writeMessage(m) }
    }

    override suspend fun receive(): Message? = withContext(ioDispatcher) { socket.input.readMessage(maxFrameBytes) }
    override fun close() = socket.closeNow()
    override fun readTimeout(millis: Int) {
        val _ = runCatching { socket.soTimeout = millis }
    }
}

/**
 * How the hellos went: [Ready] to pair or sync, or [Mismatch] when the versions differ, after which this side has said [Message.Bye].
 * [Tunnel]: the peer asked for a tunnel instead of saying hello (ADR 0007).
 */
internal sealed interface Greeting {
    data class Ready(val hello: Message.Hello) : Greeting
    data class Mismatch(val hello: Message.Hello, val problem: PeerProblem) : Greeting
    data class Tunnel(val request: Message.Tunnel) : Greeting
}

/** The first frames both ways: sends [mine], reads the peer's hello or tunnel request. Null when the peer sent something else or closed. */
internal suspend fun greet(channel: MessageChannel, mine: Message.Hello): Greeting? {
    channel.send(mine)
    val theirs = when (val m = channel.receive()) {
        is Message.Hello -> m
        is Message.Tunnel -> return Greeting.Tunnel(m)
        else -> return null
    }
    if (theirs.protocol == mine.protocol && theirs.dbVersion == mine.dbVersion) return Greeting.Ready(theirs)
    channel.send(Message.Bye(BYE_VERSION))
    val theirsNewer = if (theirs.dbVersion != mine.dbVersion) theirs.dbVersion > mine.dbVersion else theirs.protocol > mine.protocol
    return Greeting.Mismatch(theirs, if (theirsNewer) PeerProblem.UPDATE_THIS else PeerProblem.UPDATE_PEER)
}

internal const val BYE_VERSION = "version"
internal const val BYE_NOT_PAIRED = "not paired"
internal const val BYE_PAIRING_CLOSED = "pairing closed"

/** The sender ends the session, to start a new one with its current switches or because its sync stops; the receiver dials again at once (#541). */
internal const val BYE_RESTART = "restart"

internal const val PAGE = 200
internal const val PING_EVERY_MILLIS = 30_000L
internal const val IDLE_PING_EVERY_MILLIS = 240_000L
internal const val IDLE_FLUSH_EVERY_MILLIS = 120_000L

/** How long to wait for a frame from a peer that pings every [pingEveryMillis]: two pings and some slack. */
internal fun readTimeoutFor(pingEveryMillis: Long): Int = (pingEveryMillis * 2 + 30_000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

/**
 * The sync protocol between two paired devices once their hellos match (ADR 0007). Each side asks for the peer's changes after its
 * stored cursor, of the tables it takes, sends its own changes of the tables both sides take in pages as they happen, applies each page of
 * the peer's changes as it arrives and stores the cursor after it, so a dropped connection resumes from the last stored page. It also carries what each device plays, when
 * handoff is on, and keeps the connection alive with pings.
 */
internal class SyncSession(
    private val store: SyncStore,
    private val peers: SyncDao,
    private val clock: () -> Long,
    /** What this device plays; every value goes to the peer. */
    private val playback: Flow<RemotePlayback?>,
    /** What this device offers as a relay; every value goes to the peer. */
    private val offer: Flow<Message.Offer> = emptyFlow(),
    private val pageSize: Int = PAGE,
    private val pingEveryMillis: Long = PING_EVERY_MILLIS,
    /** True while the app is off screen and nothing plays: pings slow down and local changes go out in batches. */
    private val idle: Flow<Boolean> = flowOf(false),
    private val idlePingEveryMillis: Long = IDLE_PING_EVERY_MILLIS,
    private val idleFlushEveryMillis: Long = IDLE_FLUSH_EVERY_MILLIS,
    /** Runs after a batch of the peer's changes is applied, or after the pages of it that arrived when the session ends half way, with the tables they touched; none for an empty batch, which a session starts with when nothing is new. */
    private val onApplied: suspend (Set<String>) -> Unit = {},
) {
    /**
     * Runs the session with [peerId] over [channel] until the connection ends, exchanging what [selection] allows.
     * [onCaughtUp]: a batch of the peer's changes is applied and stored; the first one means this side has what the peer had when it
     * connected (and the tables it asked in full). [onRemote]: the peer told what it plays, dated on this clock. [onIncoming]: a page arrived, with how many
     * changes of the batch came so far and how many still follow. [onSent]: this side sent the peer everything of [Selection.tables]
     * the peer takes, up to that `seq`. [onPull]: the peer said what it takes. [onCount]: changes sent to and applied from the peer, as they go.
     * [onFullPage]: a page of a full pull was stored: the table and the last `seq` of it that is stored, to resume from.
     * [onClockAhead]: after a batch, whether the peer sent a change dated more than a day ahead of this clock, which waits until the clocks agree.
     * Returns the reason of the peer's [Message.Bye], or null when the connection ended without one.
     */
    suspend fun run(
        channel: MessageChannel,
        peerId: String,
        selection: Selection = Selection.ALL,
        onCaughtUp: suspend () -> Unit = {},
        onRemote: (RemotePlayback?) -> Unit = {},
        onIncoming: (received: Long, remaining: Long) -> Unit = { _, _ -> },
        onSent: (upTo: Long, tables: Set<String>) -> Unit = { _, _ -> },
        onOffer: (Message.Offer) -> Unit = {},
        onPull: (Message.Pull) -> Unit = {},
        onCount: (sent: Int, received: Int) -> Unit = { _, _ -> },
        onClockAhead: (Boolean) -> Unit = {},
        onFullPage: suspend (table: String, seq: Long) -> Unit = { _, _ -> },
    ): String? = try {
        coroutineScope {
            val asked = CompletableDeferred<Message.Pull>()
            val idleNow = idle.distinctUntilChanged().stateIn(this)
            val sender = launch { sendQuietly { push(channel, peerId, asked.await(), selection.tables, idleNow, onSent, onCount) } }
            val pinger = launch {
                sendQuietly {
                    idleNow.collectLatest { i ->
                        val every = if (i) idlePingEveryMillis else pingEveryMillis
                        channel.send(Message.Pace(every))
                        while (true) {
                            delay(every)
                            channel.send(Message.Ping)
                        }
                    }
                }
            }
            // why: a peer may still hold what this device played before handoff was turned off here
            val live = launch {
                sendQuietly {
                    if (selection.handoff) {
                        playback.collect { channel.send(Message.Now(it, it?.let { p -> (clock() - p.atMillis).coerceAtLeast(0) })) }
                    } else {
                        channel.send(Message.Now(null))
                    }
                }
            }
            val offers = launch { sendQuietly { offer.collect { channel.send(it) } } }
            sendQuietly { channel.send(Message.Pull(peers.peer(peerId)?.cursor ?: 0, selection.tables.sorted(), selection.refetch.sorted(), selection.handoff, selection.fullFrom)) }
            // why: the work after a batch grows with the whole library, not with the page, so the pages of a first pairing share one run of it
            val touched = mutableSetOf<String>()
            try {
                pull(channel, peerId, asked, selection, touched, onCaughtUp, onRemote, onIncoming, onOffer, onPull, onCount, onClockAhead, onFullPage)
            } finally {
                // why: the idle state's own collector is a child too, and the scope waits for it
                coroutineContext.cancelChildren()
                // why: the pages that arrived are stored whatever ended the session, a stopped sync included, and the rest may never come
                if (touched.isNotEmpty()) withContext(NonCancellable) { batchApplied(touched) }
            }
        }
    } catch (_: IOException) {
        null
    }

    // why: a write failure while the peer is closing with Bye must not abort pull() before it reads that Bye (#566)
    private suspend fun sendQuietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (ignored: IOException) {
            // pull() observes the peer's Bye, EOF, or IOException and ends the session
        }
    }

    private suspend fun pull(
        channel: MessageChannel,
        peerId: String,
        asked: CompletableDeferred<Message.Pull>,
        selection: Selection,
        /** The tables of the pages stored since [onApplied] last ran. */
        touched: MutableSet<String>,
        onCaughtUp: suspend () -> Unit,
        onRemote: (RemotePlayback?) -> Unit,
        onIncoming: (Long, Long) -> Unit,
        onOffer: (Message.Offer) -> Unit,
        onPull: (Message.Pull) -> Unit,
        onCount: (Int, Int) -> Unit,
        onClockAhead: (Boolean) -> Unit,
        onFullPage: suspend (String, Long) -> Unit,
    ): String? {
        // why: changes whose parent has not arrived yet wait for the page that brings it, so each page commits on its own
        val waiting = HeldRows()
        var batchReceived = 0L
        var batchClockAhead = false
        var batchTaken = false
        while (true) {
            when (val m = channel.receive() ?: return null) {
                is Message.Pull -> {
                    asked.complete(m)
                    onPull(m)
                }

                is Message.Changes -> {
                    // why: a parent sent ahead of its rows comes again in its own turn, and only that one is in the sender's count
                    batchReceived += if (m.fullTable != null) m.changes.size else m.changes.count { it.seq <= m.upTo }
                    onIncoming(batchReceived, m.remaining)
                    // why: a table this device does not take is never applied, whatever the peer sent
                    val fresh = m.changes.filter { it.table in selection.tables }
                    val taken = (if (m.more) waiting.release(fresh) else waiting.releaseAll()) + fresh
                    var cursor = m.upTo
                    if (taken.isNotEmpty()) {
                        // why: before the page is stored, so a session cancelled as it commits still counts it
                        taken.mapTo(touched) { it.table }
                        val r = store.apply(taken, last = !m.more)
                        val _ = r.held.zip(store.parentsOf(r.held)) { ch, parents ->
                            // why: a parent of a type this device does not take never comes, so its rows are not kept in memory for the last page
                            if (parents.isEmpty() || parents.any { it.table in selection.tables }) waiting.hold(ch, parents) else waiting.drop(ch)
                        }
                        batchTaken = true
                        batchClockAhead = batchClockAhead || r.clockAheadSeq != null
                        onCount(0, r.applied)
                        // why: a change the clock check rejected or a held or dropped one is never asked for again once the cursor passes it, so the cursor stops just before it
                        r.clockAheadSeq?.let { cursor = minOf(cursor, it - 1) }
                    }
                    waiting.lowestSeq()?.let { cursor = minOf(cursor, it - 1) }
                    // why: before the cursor moves, so an app that dies in between gets the last page, and this run, again; and after an empty batch too,
                    // which is all that is left to come when the app died after the last row was stored
                    if (!m.more) batchApplied(touched)
                    peers.advanceCursor(peerId, cursor, clock())
                    m.fullTable?.let { table ->
                        val seq = waiting.lowestSeq(table)?.let { it - 1 } ?: m.changes.lastOrNull { it.table == table }?.seq
                        if (seq != null) onFullPage(table, seq)
                    }
                    if (!m.more) {
                        if (batchTaken) onClockAhead(batchClockAhead)
                        onCaughtUp()
                        batchReceived = 0
                        batchClockAhead = false
                        batchTaken = false
                    }
                }

                is Message.Pace -> channel.readTimeout(readTimeoutFor(m.pingEveryMillis))

                // why: the sender's clock may differ; its age, not its date, says how old the playback is
                is Message.Now -> if (selection.handoff) onRemote(m.state?.let { s -> s.copy(atMillis = clock() - (m.ageMillis ?: 0L).coerceAtLeast(0)) })

                is Message.Offer -> onOffer(m)

                is Message.Bye -> return m.reason

                else -> {}
            }
        }
    }

    private suspend fun batchApplied(touched: MutableSet<String>) {
        onApplied(touched.toSet())
        // why: after the call, so one that a stopped sync cancelled runs again when the session ends
        touched.clear()
    }

    private suspend fun push(channel: MessageChannel, peerId: String, asked: Message.Pull, mine: Set<String>, idleNow: StateFlow<Boolean>, onSent: (Long, Set<String>) -> Unit, onCount: (Int, Int) -> Unit) {
        val tables = mine intersect asked.tables.toSet()
        val full = tables intersect asked.full.toSet()
        var after = asked.after
        // why: the first round ends with a page even when there is nothing to send, so the peer learns it is caught up
        var first = true
        store.observeLastSeq().conflate().collect { newest ->
            // why: the flow is conflated, so changes made while held go out together; the first round is never held
            if (!first && idleNow.value) withTimeoutOrNull(idleFlushEveryMillis) { idleNow.first { !it } }
            if (first && full.isNotEmpty()) {
                // why: the delta round below ends the batch, so these pages say more and carry the delta cursor; tables go parents first
                val order = Tables.synced.map { it.name }.filter { it in full }
                // why: counted once per table and lowered by each page, so a page costs no COUNT over the log
                val delta = store.count(after, peerId, tables)
                for ((i, table) in order.withIndex()) {
                    var from = asked.fullFrom[table] ?: 0L
                    val later = store.countFull(0, order.drop(i + 1).toSet())
                    var left = store.countFull(from, setOf(table))
                    while (true) {
                        // why: a full pull replaces the receiver's copy of a type (ADR 0007), so it also carries the rows the receiver wrote itself
                        val page = store.fullAfter(from, table, left, pageSize)
                        if (page.isEmpty()) break
                        from = page.last().seq
                        left = (left - page.size).coerceAtLeast(0)
                        channel.send(Message.Changes(page, more = true, upTo = after, remaining = left + later + delta, fullTable = table))
                        onCount(page.size, 0)
                    }
                }
            }
            var open = first
            first = false
            var pending: Long? = null
            // why: once per round, since a parent changed since then has a newer entry that comes with its own page
            val ahead = HashSet<RowKey>()
            while (true) {
                val page = store.after(after, peerId, pageSize, tables)
                // why: asked once the page is read, so one that goes out was read before any entry got its new number and is numbered before them all
                if (page.isNotEmpty() && !mine.containsAll(store.returning.value)) {
                    store.returning.first { mine.containsAll(it) }
                    continue
                }
                if (page.isEmpty()) {
                    if (open) channel.send(Message.Changes(emptyList(), more = false, upTo = after))
                    break
                }
                after = page.last().seq
                open = page.size == pageSize
                // why: counted at the first full page and lowered by each later one, so a round of one page costs no COUNT over the log
                pending = if (!open) 0 else pending?.let { (it - page.size).coerceAtLeast(0) } ?: store.count(after, peerId, tables)
                // why: a parent changed after its rows is logged behind them, and the peer would take those rows back out until it comes; the
                // parent goes again in its own turn, where the peer skips it, so [after] and the counts are the page's own
                val parents = if (open) store.parentsLoggedLater(page, peerId, tables, ahead) else emptyList()
                channel.send(Message.Changes(parents + page, more = open, upTo = after, remaining = pending))
                onCount(page.size, 0)
                if (!open) break
            }
            // why: the last query saw every entry up to [newest], which was read before it and is only ever followed by greater numbers, so what it
            // left out is the peer's own or of a table this session does not send, and a commit after either read starts another round. Without this
            // each commit reads all of the peer's rows again. The peer is not told: a pause ends, and its stored cursor must not have passed the rows held back
            after = maxOf(after, newest)
            onSent(after, tables)
        }
    }
}
