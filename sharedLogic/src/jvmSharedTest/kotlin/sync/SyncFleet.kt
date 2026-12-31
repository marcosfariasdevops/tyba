package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.Room
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolderMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SyncPeer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Tables
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tyba
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// why: a row's time is the later of the real clock and one tick past the database's, so setting that one far enough ahead before each
// action stamps the actions in the order of the history, however fast they run
private const val ACTION_GAP = 10_000L
private const val SETTLE_ROUNDS = 12
private val NAMES = listOf("Mix", "mix ", "Tunes")

/** One device: its database and, between restarts, its store and switches. */
private class SimDevice(val id: String, private val scope: TestScope, private val start: Long, val db: TybaDatabase = testDatabase()) {
    val peers = mutableListOf<String>()
    private val prefs = PrefStore(db, scope.backgroundScope)
    val off = mutableSetOf<Switch>()
    var store = SyncStore(db, clock = { start })
    var selection = newSelection()

    private fun newSelection() = SyncSelection(prefs, { start }, store) { peers.toList() }

    suspend fun restart() {
        store = SyncStore(db, clock = { start })
        selection = newSelection()
        store.start(id)
    }

    suspend fun setTime(time: Long) {
        db.useWriterConnection { c ->
            c.usePrepared("UPDATE sync_state SET clock = MAX(clock, ?1)") { st ->
                st.bindLong(1, time)
                st.step()
            }
        }
    }

    /** A session over [channel], wired to the switches as AdmittedPeers wires it. */
    fun session(peer: String, channel: MessageChannel, pageSize: Int, caughtUp: CompletableDeferred<Unit>): Deferred<String?> {
        val store = store
        val selection = selection
        return scope.async {
            val exchange = selection.exchange(peer)
            var peerTakes = emptySet<String>()
            SyncSession(store, db.sync(), { start }, MutableStateFlow(null), pageSize = pageSize).run(
                channel,
                peer,
                exchange.selection,
                onCaughtUp = {
                    exchange.caughtUp(peerTakes)
                    caughtUp.complete(Unit)
                },
                onPull = { peerTakes = it.tables.toSet() },
                onFullPage = exchange::progressed,
            )
        }
    }
}

/** Holds back page [page] of the changes, counted over both ends, until [release]. */
private class Gate(private val page: Int) {
    private var pages = 0
    val release = CompletableDeferred<Unit>()
    val reached get() = page > 0 && pages >= page

    fun around(inner: MessageChannel): MessageChannel = object : MessageChannel by inner {
        override suspend fun send(m: Message) {
            if (m is Message.Changes && ++pages == page) release.await()
            inner.send(m)
        }
    }
}

/** The devices of one [history], which it plays on real stores and sessions while [model] notes what the people did. */
internal class SyncFleet(private val scope: TestScope, private val history: SyncHistory) {
    // why: the store refuses a change stamped over a day ahead of its clock, and no history takes that many actions
    private val start = System.currentTimeMillis()
    private var time = start
    private val devices = List(history.devices) { SimDevice("abc"[it].toString(), scope, start) }
    private val model = SyncModel()

    fun close() = devices.forEach { it.db.close() }

    suspend fun play() {
        for ((x, y) in history.links) {
            devices[x].peers += devices[y].id
            devices[y].peers += devices[x].id
        }
        for (d in devices) {
            d.store.start(d.id)
            d.peers.forEach { d.db.sync().putPeer(SyncPeer(it)) }
        }
        history.steps.forEach { play(it) }
        play(Step.Settle)
    }

    private suspend fun play(step: Step) {
        when (step) {
            is Step.Do -> {
                val d = devices[step.device]
                time += ACTION_GAP
                d.setTime(time)
                Person(d.db, model).act(step)
            }

            is Step.Sync -> sync(step)

            is Step.Restart -> devices[step.device].restart()

            is Step.Toggle -> {
                val d = devices[step.device]
                val on = step.switch in d.off
                if (on) d.off -= step.switch else d.off += step.switch
                step.switch.types.forEach { d.selection.setSyncs(it, on) }
            }

            Step.Settle -> settle()
        }
    }

    /** Returns how many changes travelled, and whether both sides caught up. */
    private suspend fun sync(step: Step.Sync): Pair<Int, Boolean> {
        val pipe = Pipe()
        val gate = Gate(step.page)
        val from = devices[step.from]
        val to = devices[step.to]
        val caughtUp = List(2) { CompletableDeferred<Unit>() }
        val ends = listOf(
            from.session(to.id, gate.around(pipe.a), history.pageSize, caughtUp[0]),
            to.session(from.id, gate.around(pipe.b), history.pageSize, caughtUp[1]),
        )
        scope.runCurrent()
        val held = gate.reached
        if (held) step.meanwhile.forEach { play(it) }
        if (held && step.drop) pipe.cut()
        gate.release.complete(Unit)
        scope.runCurrent()
        val done = caughtUp.all { it.isCompleted }
        pipe.cut()
        scope.runCurrent()
        check(ends.all { it.isCompleted }) { "hung: a session of $step did not end" }
        ends.forEach { it.await() }
        return (pipe.fromA + pipe.fromB).filterIsInstance<Message.Changes>().sumOf { it.changes.size } to done
    }

    private suspend fun settle() {
        for (d in devices) {
            d.off.toList().forEach { play(Step.Toggle(devices.indexOf(d), it)) }
        }
        var rounds = 0
        do {
            check(++rounds <= SETTLE_ROUNDS) { "never quiet: the devices still send changes after $SETTLE_ROUNDS rounds" }
            var moved = 0
            for ((x, y) in history.links) {
                val (changes, done) = sync(Step.Sync(x, y))
                check(done) { "stalled: ${devices[x].id} and ${devices[y].id} never caught up" }
                moved += changes
            }
        } while (moved > 0)
        verify()
    }

    private suspend fun verify() {
        val first = devices.first()
        for (table in Tables.synced) {
            val rows = dump(first.db, table)
            for (other in devices.drop(1)) {
                val theirs = dump(other.db, table)
                check(rows == theirs) { "differ: ${table.name}, only on ${first.id}: ${rows - theirs.toSet()}, only on ${other.id}: ${theirs - rows.toSet()}" }
            }
        }
        for (d in devices) {
            val orphans = d.db.useReaderConnection { c -> c.usePrepared("PRAGMA foreign_key_check") { st -> buildList { while (st.step()) add(st.getText(0)) } } }
            check(orphans.isEmpty()) { "orphans: on ${d.id} in $orphans" }
        }
        val wrong = model.check(shown(first.db))
        check(wrong.isEmpty()) { wrong.joinToString("; ") }
    }

    private suspend fun dump(db: TybaDatabase, table: SyncedTable): List<String> = db.useReaderConnection { c ->
        val columns = c.usePrepared("PRAGMA table_info(${quoted(table.name)})") { st -> buildList { while (st.step()) add(st.getText(1)) } }
        val row = columns.joinToString { "R.${quoted(it)}" }
        c.usePrepared("SELECT json_array($row) FROM ${quoted(table.name)} R WHERE 1${table.keepFor("R")} ORDER BY 1") { st -> buildList { while (st.step()) add(st.getText(0)) } }
    }

    private suspend fun shown(db: TybaDatabase): Shown {
        val playlists = db.playlists().list().associate { it.id to nameKey(it.name) }
        val folders = db.playlists().listFolders().associate { it.id to nameKey(it.name) }
        val groups = db.groups().list().associate { it.id to nameKey(it.name) }
        return Shown(
            follows = db.subscriptions().list().associate { it.creatorId to it.name },
            feed = db.feed().list().map { it.itemId }.toSet(),
            history = db.history().list().associate { it.itemId to it.positionMillis },
            boxes = mapOf(Box.PLAYLIST to playlists.values.toSet(), Box.FOLDER to folders.values.toSet(), Box.GROUP to groups.values.toSet()),
            entries = db.playlists().listEntries().map { playlists.getValue(it.playlistId) to it.itemId }.toSet(),
            members = db.groups().listMembers().map { groups.getValue(it.groupId) to it.creatorId }.toSet(),
            filed = db.playlists().listFolderMembers().map { folders.getValue(it.folderId) to playlists.getValue(it.playlistId) }.toSet(),
        )
    }
}

/** Does one [Step.Do] on a device, as far as what it shows allows, and tells the [model]. */
private class Person(private val db: TybaDatabase, private val model: SyncModel) {
    suspend fun act(s: Step.Do) {
        when (s.act) {
            Act.FOLLOW, Act.UNFOLLOW, Act.RENAME_CHANNEL, Act.FEED, Act.WATCH, Act.UNWATCH -> channelAct(s)
            Act.NEW_PLAYLIST, Act.RENAME_PLAYLIST, Act.DELETE_PLAYLIST, Act.ADD_ENTRY, Act.REMOVE_ENTRY -> playlistAct(s)
            Act.NEW_FOLDER, Act.RENAME_FOLDER, Act.DELETE_FOLDER, Act.FILE, Act.UNFILE -> folderAct(s)
            Act.NEW_GROUP, Act.RENAME_GROUP, Act.DELETE_GROUP, Act.ADD_MEMBER, Act.REMOVE_MEMBER -> groupAct(s)
        }
    }

    private fun <T> List<T>.pick(n: Int): T? = if (isEmpty()) null else this[n % size]

    // why: renaming to the name it has writes nothing, so it is no action
    private fun name(s: Step.Do) = NAMES.getOrNull(s.other % (NAMES.size * 2)) ?: "n${s.id}"

    private suspend fun channelAct(s: Step.Do) {
        val followed = db.subscriptions().list().sortedBy { it.creatorId }
        when (s.act) {
            Act.FOLLOW -> {
                val ids = if (s.count > 1) List(s.count) { "c${s.id}-$it" } else listOf("c${s.pick % 6}")
                for (id in ids - followed.map { it.creatorId }.toSet()) {
                    db.subscriptions().upsert(Subscription("yt", id, "$id by ${s.id}"))
                    model.channel(id, "$id by ${s.id}")
                }
            }

            Act.UNFOLLOW -> followed.pick(s.pick)?.let { unfollow(it.creatorId) }

            Act.RENAME_CHANNEL -> followed.pick(s.pick)?.let {
                db.subscriptions().upsert(it.copy(name = "${it.creatorId} by ${s.id}"))
                model.channel(it.creatorId, "${it.creatorId} by ${s.id}")
            }

            Act.FEED -> followed.pick(s.pick)?.let { sub ->
                val items = List(s.count) { "v${s.id}-$it" }
                db.feed().upsertAll(items.map { FeedItem("yt", it, sub.creatorId, sub.name, ContentType.VIDEO, it, "u", fetchedAtMillis = 1) })
                items.forEach { model.row(it, sub.creatorId) }
            }

            Act.WATCH -> {
                val item = "h${s.pick % 6}"
                db.history().upsert(HistoryEntry("yt", item, ContentType.VIDEO, item, "u", positionMillis = s.id, lastWatchedAtMillis = s.id))
                model.watched(item, s.id)
            }

            else -> db.history().list().map { it.itemId }.sorted().pick(s.pick)?.let {
                db.history().delete("yt", it)
                model.unwatched(it)
            }
        }
    }

    private suspend fun unfollow(id: String) {
        val groups = db.groups().listMembers().filter { it.creatorId == id }.map { model.familyOf(Box.GROUP, it.groupId) }.toSet()
        val rows = db.feed().list().filter { it.creatorId == id }.map { it.itemId }.toSet()
        db.subscriptions().delete("yt", id)
        model.unfollow(id, groups, rows)
    }

    private suspend fun playlistAct(s: Step.Do) {
        val dao = db.playlists()
        val list = dao.list().sortedBy { it.id }.pick(s.pick)
        when {
            s.act == Act.NEW_PLAYLIST -> {
                dao.insert(Playlist(id = s.id, name = name(s)))
                model.create(Box.PLAYLIST, s.id, name(s))
            }

            list == null -> return

            s.act == Act.RENAME_PLAYLIST -> if (name(s) != list.name && model.mayRename(Box.PLAYLIST, list.id)) {
                dao.rename(list.id, name(s))
                model.rename(Box.PLAYLIST, list.id, name(s))
            }

            s.act == Act.DELETE_PLAYLIST -> {
                val seen = dao.entries(list.id).map { it.itemId }.toSet()
                val folders = dao.listFolderMembers().filter { it.playlistId == list.id }.map { model.familyOf(Box.FOLDER, it.folderId) }.toSet()
                dao.delete(list.id)
                model.delete(Box.PLAYLIST, list.id, seen, folders)
            }

            s.act == Act.ADD_ENTRY -> {
                val next = (dao.maxPosition(list.id) ?: -1) + 1
                val items = List(s.count) { "i${s.id}-$it" }
                dao.insertEntries(items.mapIndexed { i, it -> PlaylistEntry(list.id, "yt", it, ContentType.VIDEO, it, "u", position = next + i, addedAtMillis = 1) })
                items.forEach { model.put(Box.PLAYLIST, list.id, it) }
            }

            else -> dao.entries(list.id).map { it.itemId }.sorted().pick(s.other)?.let {
                dao.deleteEntry(list.id, "yt", it)
                model.take(Box.PLAYLIST, list.id, it)
            }
        }
    }

    private suspend fun folderAct(s: Step.Do) {
        val dao = db.playlists()
        val folder = dao.listFolders().sortedBy { it.id }.pick(s.pick)
        when {
            s.act == Act.NEW_FOLDER -> {
                dao.insertFolder(PlaylistFolder(id = s.id, name = name(s)))
                model.create(Box.FOLDER, s.id, name(s))
            }

            folder == null -> return

            s.act == Act.RENAME_FOLDER -> if (name(s) != folder.name && model.mayRename(Box.FOLDER, folder.id)) {
                dao.renameFolder(folder.id, name(s))
                model.rename(Box.FOLDER, folder.id, name(s))
            }

            s.act == Act.DELETE_FOLDER -> {
                val seen = dao.listFolderMembers().filter { it.folderId == folder.id }.map { model.familyOf(Box.PLAYLIST, it.playlistId) }.toSet()
                dao.deleteFolder(folder.id)
                model.delete(Box.FOLDER, folder.id, seen)
            }

            // why: filing what the device already shows there writes nothing, so it is no action
            s.act == Act.FILE -> dao.list().sortedBy { it.id }.pick(s.other)?.takeIf { PlaylistFolderMember(folder.id, it.id) !in dao.listFolderMembers() }?.let {
                dao.insertFolderMembers(listOf(PlaylistFolderMember(folder.id, it.id)))
                model.put(Box.FOLDER, folder.id, model.familyOf(Box.PLAYLIST, it.id))
            }

            else -> dao.listFolderMembers().filter { it.folderId == folder.id }.map { it.playlistId }.sorted().pick(s.other)?.let {
                dao.deleteFolderMember(folder.id, it)
                model.take(Box.FOLDER, folder.id, model.familyOf(Box.PLAYLIST, it))
            }
        }
    }

    private suspend fun groupAct(s: Step.Do) {
        val dao = db.groups()
        val group = dao.list().sortedBy { it.id }.pick(s.pick)
        when {
            s.act == Act.NEW_GROUP -> {
                dao.insert(Group(id = s.id, name = name(s), position = 0))
                model.create(Box.GROUP, s.id, name(s))
            }

            group == null -> return

            s.act == Act.RENAME_GROUP -> if (name(s) != group.name && model.mayRename(Box.GROUP, group.id)) {
                dao.update(listOf(group.copy(name = name(s))))
                model.rename(Box.GROUP, group.id, name(s))
            }

            s.act == Act.DELETE_GROUP -> {
                val seen = dao.listMembers().filter { it.groupId == group.id }.map { it.creatorId }.toSet()
                dao.delete(group.id)
                model.delete(Box.GROUP, group.id, seen)
            }

            s.act == Act.ADD_MEMBER -> db.subscriptions().list().map { it.creatorId }.sorted().pick(s.other)?.takeIf { GroupMember(group.id, "yt", it) !in dao.listMembers() }?.let {
                dao.addMembers(listOf(GroupMember(group.id, "yt", it)))
                model.put(Box.GROUP, group.id, it)
            }

            else -> dao.listMembers().filter { it.groupId == group.id }.map { it.creatorId }.sorted().pick(s.other)?.let {
                dao.removeMember(group.id, "yt", it)
                model.take(Box.GROUP, group.id, it)
            }
        }
    }
}

class UpgradeTry {
    private suspend fun rows(db: TybaDatabase, table: SyncedTable): List<String> = db.useReaderConnection { c ->
        val columns = c.usePrepared("PRAGMA table_info(${quoted(table.name)})") { st -> buildList { while (st.step()) add(st.getText(1)) } }
        val row = columns.joinToString { "R.${quoted(it)}" }
        c.usePrepared("SELECT json_array($row) FROM ${quoted(table.name)} R WHERE 1${table.keepFor("R")} ORDER BY 1") { st -> buildList { while (st.step()) add(st.getText(0)) } }
    }

    @Test fun theLibraryOfThePreviousReleaseUpgradesAndSyncs() = runTest {
        val dir = File(System.getenv("UPGRADE_DIR"))
        val now = System.currentTimeMillis()
        val old = SimDevice("a", this, now, Room.databaseBuilder<TybaDatabase>(File(dir, "upgraded.db").path).tyba(Dispatchers.Unconfined))
        val fresh = SimDevice("b", this, now, Room.databaseBuilder<TybaDatabase>(File(dir, "fresh.db").path).tyba(Dispatchers.Unconfined))
        val ends = listOf(old, fresh)
        old.peers += "b"
        fresh.peers += "a"
        for (d in ends) {
            d.store.start(d.id)
            d.peers.forEach { d.db.sync().putPeer(SyncPeer(it)) }
        }
        var round = 0
        do {
            check(++round <= 12) { "never quiet" }
            val pipe = Pipe()
            val up = List(2) { CompletableDeferred<Unit>() }
            val sessions = listOf(old.session("b", pipe.a, 200, up[0]), fresh.session("a", pipe.b, 200, up[1]))
            testScheduler.runCurrent()
            check(up.all { it.isCompleted }) { "stalled" }
            pipe.cut()
            testScheduler.runCurrent()
            sessions.forEach { it.await() }
            val moved = (pipe.fromA + pipe.fromB).filterIsInstance<Message.Changes>().sumOf { it.changes.size }
            println("UPGRADE round $round moved $moved")
            if (round == 1) fresh.db.pendingWorks().upsertAll(listOf(PendingWork("w", "Mihon", ContentType.COMIC, "W", addedAtMillis = now, updatedAtMillis = now)))
        } while (moved > 0 || round < 2)
        var total = 0
        for (table in Tables.synced) {
            val mine = rows(old.db, table)
            val theirs = rows(fresh.db, table)
            println("UPGRADE ${table.name}: ${mine.size} and ${theirs.size}")
            total += mine.size
            // why: the fixtures' extensions have no signature a peer accepts, so they stay on the device that has them (docs/sync.md)
            if (table.name != "extensions" && table.name != "grants") assertEquals(mine, theirs, table.name)
        }
        assertTrue(total > 50, "the library is empty")
        assertEquals(listOf("w"), old.db.pendingWorks().listAll().map { it.id })
        ends.forEach { it.db.close() }
    }
}
