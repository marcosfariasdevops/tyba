package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.Room
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingContained
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.props
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph
import io.gitlab.marcosfariasdev.tyba.testing.TestThreads
import io.gitlab.marcosfariasdev.tyba.testing.testGraph
import io.kotest.property.Arb
import io.kotest.property.arbitrary.long
import io.kotest.property.checkAll
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val SMALL_PAGE = 3
private val TYPES = listOf(SyncType.HISTORY, SyncType.SUBSCRIPTIONS)
private val TABLES = listOf("history", "subscriptions")

private enum class PageRead { BEFORE, AFTER }

/** The bundled SQLite, keeping what the page queries over the log ask and letting a test act right before one reads and right after it has read. */
private class WatchedDriver(private val inner: SQLiteDriver = BundledSQLiteDriver()) : SQLiteDriver {
    /** Every page query and count a session makes over the log's `seq`, as Room prepares it. */
    val overSeq = CopyOnWriteArrayList<String>()

    /** The `seq` each page query started after. */
    val startedAfter = CopyOnWriteArrayList<Long>()
    private val armed = AtomicReference<Pair<PageRead, () -> Unit>?>(null)

    /** Whether the last [atNextPage]'s action has run to its end, so what it wrote is committed. */
    @Volatile var done = false
        private set

    /** Runs [action] once, at the next page query. */
    fun atNextPage(at: PageRead, action: () -> Unit) {
        done = false
        armed.set(at to action)
    }

    private fun reached(at: PageRead) {
        val next = armed.get() ?: return
        if (next.first != at || !armed.compareAndSet(next, null)) return
        next.second()
        // why: only now, since two logs that both lack the write are equal, and a test that compares them before it commits proves nothing
        done = true
    }

    override fun open(fileName: String): SQLiteConnection {
        val c = inner.open(fileName)
        return object : SQLiteConnection by c {
            override fun prepare(sql: String): SQLiteStatement {
                val s = c.prepare(sql)
                if ("FROM sync_log WHERE seq >" !in sql || "tbl IN" !in sql) return s
                overSeq += sql
                return if ("LIMIT" in sql) Page(s) else s
            }
        }
    }

    private inner class Page(private val s: SQLiteStatement) : SQLiteStatement by s {
        private var started = false

        override fun bindLong(index: Int, value: Long) {
            if (index == 1) startedAfter += value
            s.bindLong(index, value)
        }

        override fun step(): Boolean {
            if (!started) reached(PageRead.BEFORE)
            started = true
            return s.step().also { if (!it) reached(PageRead.AFTER) }
        }

        override fun reset() {
            started = false
            s.reset()
        }
    }
}

/** A device over a database file, whose reads run beside its writer as in the app; [members] are the other devices of its group. */
private class Member(val id: String, members: List<String>, dir: File, reads: CoroutineDispatcher) {
    val driver = WatchedDriver()
    val db: TybaDatabase = Room.databaseBuilder<TybaDatabase>(File(dir, "$id.db").path).setDriver(driver).setQueryCoroutineContext(reads).addCallback(SyncOpenCallback).build()
    val library: TestGraph = testGraph(db = db, clock = { System.currentTimeMillis() })
    val store = SyncStore(db)
    val selection = SyncSelection(library.prefs, library.clock, store) { members }

    suspend fun watch(item: String, at: Long = System.nanoTime()) = db.history().upsert(HistoryEntry("yt", item, ContentType.VIDEO, item, "u", lastWatchedAtMillis = at))
    suspend fun follow(id: String, name: String = id) = db.subscriptions().upsert(Subscription("yt", id, name))
    suspend fun watched() = db.history().list().map { it.itemId }.toSet()
    suspend fun cursorOf(peer: String) = checkNotNull(db.sync().peer(peer)).cursor

    /** What the log says of every row of [table], without its numbers. */
    suspend fun logged(table: String) = db.sync().after(0, "", Int.MAX_VALUE).filter { it.tbl == table }.associate { it.pk to listOf(it.ts, it.device, it.deleted, it.row) }

    /** One session with [peer] as [AdmittedPeers] runs it, with small pages; [onCount] runs between a page's commit and its cursor. */
    suspend fun session(channel: MessageChannel, peer: String, onCount: () -> Unit = {}) {
        val exchange = selection.exchange(peer)
        var takes = emptySet<String>()
        SyncSession(store, db.sync(), library.clock, flowOf(null), pageSize = SMALL_PAGE).run(
            channel,
            peer,
            exchange.selection,
            onCaughtUp = { exchange.caughtUp(takes) },
            onPull = { takes = it.tables.toSet() },
            onCount = { _, _ -> onCount() },
            onFullPage = { table, seq -> exchange.progressed(table, seq) },
        )
    }
}

private class AppDied : Exception()

/** A connection between two devices with a session at each end. */
private class Link(scope: CoroutineScope, val a: Member, val b: Member, val pipe: Pipe = Pipe(), dieAfterPagesAtB: Int = Int.MAX_VALUE) {
    private var stored = 0
    private val jobs: List<Job> = listOf(
        scope.launch { runCatchingContained { a.session(pipe.a, b.id) } },
        scope.launch {
            runCatchingContained {
                b.session(pipe.b, a.id) { if (++stored >= dieAfterPagesAtB) throw AppDied() }
            }
            pipe.cut()
        },
    )

    /** The connection drops: what was sent still arrives. */
    suspend fun drop() {
        pipe.cut()
        jobs.joinAll()
    }

    /** Both apps end where they are. */
    suspend fun kill() {
        jobs.forEach { it.cancelAndJoin() }
        pipe.cut()
    }

    suspend fun ended() = jobs.joinAll()
}

class SyncLogWalkTest {
    private val dir = File.createTempFile("tyba-walk", "").also {
        it.delete()
        it.mkdirs()
    }
    private val threads = TestThreads(16)
    private val scope = threads.scope()
    private val members = mutableListOf<Member>()

    @AfterTest fun close() = runBlocking<Unit> {
        checkNotNull(scope.coroutineContext[Job]).cancelAndJoin()
        closeMembers()
        threads.close()
        dir.deleteRecursively()
    }

    private suspend fun closeMembers() {
        members.forEach {
            it.library.stop()
            it.db.close()
        }
        members.clear()
        dir.listFiles().orEmpty().forEach { it.delete() }
    }

    private suspend fun group(vararg ids: String): List<Member> {
        val all = ids.map { id -> Member(id, ids.filter { it != id }, dir, threads.dispatcher) }
        members += all
        for (m in all) {
            m.store.start(m.id)
            for (p in ids) if (p != m.id) m.db.sync().putPeer(SyncPeer(p))
        }
        return all
    }

    private suspend fun eventually(what: () -> String, holds: suspend () -> Boolean) {
        val ok = withTimeoutOrNull(15_000) {
            while (!holds()) delay(2)
            true
        }
        assertTrue(ok == true, what())
    }

    /** Waits, on the connections as they are, until [a] and [b] say the same of every row of the types both sync. */
    private suspend fun settled(a: Member, b: Member, context: String = "") {
        val tables = TABLES.filter { it in a.selection.exchange(b.id).selection.tables && it in b.selection.exchange(a.id).selection.tables }
        for (t in tables) eventually({ "$t of ${a.id} and ${b.id} stay apart $context" }) { a.logged(t) == b.logged(t) }
    }

    @Test fun pagesAndCountsReadTheLogByItsNumbers() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        repeat(10) { a.watch("h$it") }
        val link = Link(scope, a, b)
        settled(a, b)
        link.drop()
        val sql = a.driver.overSeq.distinct()
        assertEquals(setOf(true, false), sql.map { "COUNT(*)" in it }.toSet(), sql.toString())
        BundledSQLiteDriver().open(File(dir, "a.db").path).use { c ->
            for (q in sql) {
                val plan = c.prepare("EXPLAIN QUERY PLAN $q").use { st -> buildList { while (st.step()) add(st.getText(3)) } }
                assertEquals(1, plan.size, "$q: $plan")
                assertTrue("index_sync_log_seq (seq>?)" in plan.single(), "$q: $plan")
            }
        }
    }

    @Test fun aRoundStartsPastWhatThePeerWroteInTheRoundsBefore() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        val link = Link(scope, a, b)
        settled(a, b)
        b.watch("theirs")
        settled(a, b)
        val theirs = checkNotNull(a.store.logged("history", """["yt","theirs"]""")).seq
        var n = 0
        eventually({ "every round starts at ${a.driver.startedAfter.max()}, before $theirs" }) {
            b.watch("more${n++}")
            delay(20)
            a.driver.startedAfter.max() >= theirs
        }
        link.drop()
    }

    @Test fun aPeersCursorIsNotMovedPastWhatWasNotForIt() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        val first = Link(scope, a, b)
        settled(a, b)
        first.drop()
        val before = b.cursorOf("a")
        a.selection.setSyncs(SyncType.HISTORY, false)
        a.watch("kept here")
        val link = Link(scope, a, b)
        a.watch("this too")
        b.follow("theirs")
        settled(a, b)
        link.drop()
        assertEquals(before, b.cursorOf("a"))
        assertTrue(link.pipe.fromA.filterIsInstance<Message.Changes>().all { it.changes.isEmpty() && it.upTo == before })
    }

    @Test fun whatWasWrittenWhilePausedGoesOutAfterThePause() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        a.library.prefs.set(SyncPausedPref, true)
        a.watch("before the connection")
        val paused = Link(scope, a, b)
        a.watch("during it")
        b.follow("theirs")
        eventually({ "no page while paused" }) { paused.pipe.fromA.any { it is Message.Changes } }
        a.watch("later")
        paused.drop()
        a.library.prefs.set(SyncPausedPref, false)
        val link = Link(scope, a, b)
        settled(a, b)
        assertEquals(setOf("before the connection", "during it", "later"), b.watched())
        link.drop()
    }

    @Test fun aWriteThatCommitsAroundAPageReadIsSent() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        val link = Link(scope, a, b)
        settled(a, b)
        for ((i, at) in List(6) { PageRead.entries[it % 2] }.withIndex()) {
            // why: the peer's own row starts a round here with nothing to send, the one that moves this side's place in the log; the write commits
            // after the round read the newest number, before or after its page query read
            a.driver.atNextPage(at) { runBlocking { a.watch("mine$i") } }
            b.watch("theirs$i")
            eventually({ "no page query after theirs$i, or its write did not commit" }) { a.driver.done }
            settled(a, b, "after a write $at the page read")
            assertTrue("mine$i" in b.watched())
        }
        link.drop()
    }

    @Test fun aRowLoggedAnewIsSentAgainInTheSameSession() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        a.watch("one")
        a.watch("two")
        val link = Link(scope, a, b)
        settled(a, b)
        b.follow("theirs")
        settled(a, b)
        a.watch("one", at = 5)
        settled(a, b)
        val sentBefore = link.pipe.fromA.size
        a.store.renumber(setOf("history"))
        eventually({ "the renumbered rows did not go out" }) {
            link.pipe.fromA.drop(sentBefore).filterIsInstance<Message.Changes>().flatMap { it.changes }.map { it.pk }.toSet() == setOf("""["yt","one"]""", """["yt","two"]""")
        }
        link.drop()
    }

    @Test fun aRowOneDeviceSentGoesOnToTheThird() = runBlocking<Unit> {
        val (a, b, c) = group("a", "b", "c")
        val ab = Link(scope, a, b)
        val bc = Link(scope, b, c)
        for (i in 0 until 10) {
            listOf(a, b, c)[i % 3].watch("h$i")
            if (i % 4 == 0) settled(b, c)
        }
        settled(a, b)
        settled(b, c)
        settled(a, b)
        assertEquals(List(10) { "h$it" }.toSet(), a.watched())
        assertEquals(a.watched(), c.watched())
        ab.drop()
        bc.drop()
    }

    @Test fun aTypeTurnedOnWhileConnectedSendsWhatChangedWhileItWasOff() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        a.watch("first")
        Link(scope, a, b).also { settled(a, b) }.drop()
        a.selection.setSyncs(SyncType.HISTORY, false)
        val off = Link(scope, a, b)
        a.watch("while off")
        b.follow("theirs")
        b.watch("theirs")
        settled(a, b)
        // why: the switch gives the rows new numbers under the session that still leaves them out, then the app starts the sessions over
        a.selection.setSyncs(SyncType.HISTORY, true)
        off.drop()
        val on = Link(scope, a, b)
        settled(a, b)
        assertEquals(setOf("first", "while off", "theirs"), a.watched())
        assertEquals(a.watched(), b.watched())
        on.drop()
    }

    @Test fun aChangeOfAnotherTypeRightAfterTheSwitchPassesNoRowOver() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        a.selection.setSyncs(SyncType.HISTORY, false)
        a.watch("while off")
        val off = Link(scope, a, b)
        a.follow("before")
        settled(a, b)
        a.selection.setSyncs(SyncType.HISTORY, true)
        a.follow("after")
        // why: the app starts the sessions over a moment after the switch; the one that leaves the type out has that moment to send, or to hold, the new row
        withTimeoutOrNull(1_000) { while (b.db.subscriptions().list().none { it.creatorId == "after" }) delay(2) }
        off.drop()
        val on = Link(scope, a, b)
        settled(a, b)
        assertEquals(setOf("while off"), b.watched())
        on.drop()
    }

    @Test fun aTypeTurnedOnAndOffAgainHoldsNothingBack() = runBlocking<Unit> {
        val (a, b) = group("a", "b")
        a.selection.setSyncs(SyncType.HISTORY, false)
        val link = Link(scope, a, b)
        a.follow("before")
        settled(a, b)
        a.selection.setSyncs(SyncType.HISTORY, true)
        a.follow("between")
        a.selection.setSyncs(SyncType.HISTORY, false)
        a.follow("after")
        settled(a, b)
        assertEquals(setOf("before", "between", "after"), b.db.subscriptions().list().map { it.creatorId }.toSet())
        link.drop()
    }

    @Test fun aSessionThatEndsAtAnyPageIsTakenUpByTheNext() = runBlocking<Unit> {
        for (at in 1..5) {
            for (dies in listOf(false, true)) {
                val (a, b) = group("a", "b")
                repeat(6) { a.watch("h$it") }
                repeat(6) { a.follow("s$it") }
                b.watch("theirs")
                val pipe = Pipe()
                if (!dies) {
                    var pages = 0
                    pipe.relayFromA = { m ->
                        if (m is Message.Changes && ++pages == at) {
                            pipe.cut()
                            emptyList()
                        } else {
                            listOf(m)
                        }
                    }
                }
                Link(scope, a, b, pipe, dieAfterPagesAtB = if (dies) at else Int.MAX_VALUE).ended()
                val again = Link(scope, a, b)
                settled(a, b, "after page $at, app died: $dies")
                again.drop()
                closeMembers()
            }
        }
    }

    /**
     * Three devices write, connect, drop, die, pause and switch types off and on in any order, with writes racing the sessions. Whenever two
     * connected devices are left alone they agree, on the connection they have, so nothing was passed over; at the end all three agree.
     */
    @Test fun noInterleavingPassesARowOver() = runBlocking<Unit> {
        checkAll(props(12), Arb.long()) { seed ->
            val devices = group("a", "b", "c")
            Scenario(Random(seed), devices, "seed $seed").run()
            closeMembers()
        }
    }

    private inner class Scenario(private val random: Random, private val devices: List<Member>, private val name: String) {
        private val links = mutableMapOf<Set<Member>, Link>()
        private val writes = mutableListOf<Job>()
        private val steps = mutableListOf<String>()

        private suspend fun end(link: Link, dies: Boolean) {
            links.values.remove(link)
            if (dies) link.kill() else link.drop()
        }

        /** Ends [d]'s connections, runs [change] on its switches, and connects it again to the same devices, as the app does. */
        private suspend fun switch(d: Member, change: suspend () -> Unit) {
            val mine = links.filterKeys { d in it }.toMap()
            mine.values.forEach { end(it, dies = random.nextBoolean()) }
            change()
            mine.values.forEach { links[setOf(it.a, it.b)] = Link(scope, it.a, it.b) }
        }

        private fun write(d: Member) {
            val n = random.nextInt(1, 6)
            val rows = List(n) { random.nextInt(12) }
            val kind = random.nextInt(4)
            writes += scope.launch {
                for (r in rows) {
                    when (kind) {
                        0 -> d.follow("s$r", "name ${System.nanoTime()}")
                        1 -> d.db.history().delete("yt", "h$r")
                        else -> d.watch("h$r")
                    }
                }
            }
        }

        private suspend fun step() {
            val d = devices.random(random)
            val other = (devices - d).random(random)
            val link = links[setOf(d, other)]
            when (val op = random.nextInt(20)) {
                in 0..9 -> write(d).also { steps += "${d.id} writes" }

                in 10..13 -> if (link == null) {
                    steps += "${d.id}-${other.id} connect"
                    links[setOf(d, other)] = Link(scope, d, other)
                }

                14, 15 -> if (link != null) {
                    steps += "${d.id}-${other.id} ${if (op == 14) "drop" else "die"}"
                    end(link, dies = op == 15)
                }

                16, 17 -> {
                    val type = TYPES.random(random)
                    val on = !d.library.prefs.prefValue(type.onPref)
                    steps += "${d.id} $type $on"
                    switch(d) { d.selection.setSyncs(type, on) }
                }

                18 -> {
                    val paused = !d.library.prefs.prefValue(SyncPausedPref)
                    steps += "${d.id} paused $paused"
                    switch(d) { d.library.prefs.set(SyncPausedPref, paused) }
                }

                else -> delay(random.nextLong(5))
            }
        }

        private suspend fun allSettled() {
            writes.joinAll()
            writes.clear()
            // why: a row can go the long way round, so two connected devices agree only once the third has nothing new for either
            eventually({ "$name: connected devices stay apart after $steps" }) {
                links.keys.all { pair ->
                    val (x, y) = pair.toList()
                    TABLES.filter { it in x.selection.exchange(y.id).selection.tables && it in y.selection.exchange(x.id).selection.tables }.all { x.logged(it) == y.logged(it) }
                }
            }
        }

        suspend fun run() {
            repeat(6) {
                repeat(6) { step() }
                allSettled()
            }
            for (d in devices) {
                switch(d) {
                    d.library.prefs.set(SyncPausedPref, false)
                    for (t in TYPES) d.selection.setSyncs(t, true)
                }
            }
            for ((x, y) in listOf(0 to 1, 1 to 2, 0 to 2)) {
                val pair = setOf(devices[x], devices[y])
                if (pair !in links) links[pair] = Link(scope, devices[x], devices[y])
            }
            steps += "all on"
            allSettled()
            links.values.toList().forEach { it.drop() }
        }
    }
}
