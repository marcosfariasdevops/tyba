package io.gitlab.marcosfariasdev.tyba.sharedlogic.sync

import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Group
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.GroupMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Playlist
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolder
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PlaylistFolderMember
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SmartExclusion
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.testDatabase
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock

private const val SMALLER = 1_000L
private const val GREATER = 2_000L

/** One kind of thing that merges by name, as a person uses it; what it holds are the numbers 0 to 9. */
private enum class Kind {
    PLAYLIST {
        override suspend fun make(db: TybaDatabase, id: Long, name: String) {
            db.playlists().insert(Playlist(id = id, name = name))
        }

        override suspend fun put(db: TybaDatabase, id: Long, n: Int) = db.playlists().insertEntries(listOf(PlaylistEntry(id, "yt", "$n", ContentType.VIDEO, "$n", "u", position = n, addedAtMillis = 1)))

        override suspend fun take(db: TybaDatabase, id: Long, n: Int) = db.playlists().deleteEntry(id, "yt", "$n")

        override suspend fun rename(db: TybaDatabase, id: Long, name: String) = db.playlists().rename(id, name)

        override suspend fun delete(db: TybaDatabase, id: Long) = db.playlists().delete(id)

        override suspend fun shown(db: TybaDatabase): Map<String, List<Int>> {
            val held = db.playlists().listEntries().groupBy({ it.playlistId }, { it.itemId.toInt() })
            return db.playlists().list().filter { it.builtin == null && it.id < THINGS }.associate { "${it.id} ${it.name}" to held[it.id].orEmpty().sorted() }
        }
    },
    GROUP {
        override suspend fun make(db: TybaDatabase, id: Long, name: String) {
            db.groups().insert(Group(id = id, name = name, position = 0))
        }

        override suspend fun put(db: TybaDatabase, id: Long, n: Int) = db.groups().addMembers(listOf(GroupMember(id, "yt", "$n")))

        override suspend fun take(db: TybaDatabase, id: Long, n: Int) = db.groups().removeMember(id, "yt", "$n")

        override suspend fun rename(db: TybaDatabase, id: Long, name: String) = db.groups().update(listOf(db.groups().list().single { it.id == id }.copy(name = name)))

        override suspend fun delete(db: TybaDatabase, id: Long) = db.groups().delete(id)

        override suspend fun shown(db: TybaDatabase): Map<String, List<Int>> {
            val held = db.groups().listMembers().groupBy({ it.groupId }, { it.creatorId.toInt() })
            return db.groups().list().associate { "${it.id} ${it.name}" to held[it.id].orEmpty().sorted() }
        }
    },
    FOLDER {
        override suspend fun make(db: TybaDatabase, id: Long, name: String) {
            db.playlists().insertFolder(PlaylistFolder(id = id, name = name))
        }

        override suspend fun put(db: TybaDatabase, id: Long, n: Int) = db.playlists().insertFolderMembers(listOf(PlaylistFolderMember(id, THINGS + n)))

        override suspend fun take(db: TybaDatabase, id: Long, n: Int) = db.playlists().deleteFolderMember(id, THINGS + n)

        override suspend fun rename(db: TybaDatabase, id: Long, name: String) = db.playlists().renameFolder(id, name)

        override suspend fun delete(db: TybaDatabase, id: Long) = db.playlists().deleteFolder(id)

        override suspend fun shown(db: TybaDatabase): Map<String, List<Int>> {
            val held = db.playlists().listFolderMembers().groupBy({ it.folderId }, { (it.playlistId - THINGS).toInt() })
            return db.playlists().listFolders().associate { "${it.id} ${it.name}" to held[it.id].orEmpty().sorted() }
        }
    }, ;

    abstract suspend fun make(db: TybaDatabase, id: Long, name: String)
    abstract suspend fun put(db: TybaDatabase, id: Long, n: Int)
    abstract suspend fun take(db: TybaDatabase, id: Long, n: Int)
    abstract suspend fun rename(db: TybaDatabase, id: Long, name: String)
    abstract suspend fun delete(db: TybaDatabase, id: Long)

    /** What is there, by id and name, with what each holds. */
    abstract suspend fun shown(db: TybaDatabase): Map<String, List<Int>>

    companion object {
        /** The playlists a folder can hold have ids from here on. */
        const val THINGS = 10_000L
    }
}

/** Devices whose actions are stamped in the order the test takes them, a minute apart, whatever the wall clock of the machine does. */
private class Devices(private val kind: Kind, ids: String) {
    private val all = ids.map { One(it.toString()) }
    private val start = Clock.System.now().toEpochMilliseconds()
    private var time = 0L

    private inner class One(val id: String) {
        val db = testDatabase()
        val store = SyncStore(db)
        val cursors = mutableMapOf<String, Long>()
    }

    private fun of(id: Char) = all.single { it.id == "$id" }

    fun db(id: Char) = of(id).db

    suspend fun start() {
        val first = all.first()
        first.store.start(first.id)
        repeat(10) {
            first.db.subscriptions().upsert(Subscription("yt", "$it", "$it"))
            first.db.playlists().insert(Playlist(id = Kind.THINGS + it, name = "thing $it"))
        }
        for (d in all.drop(1)) {
            d.store.start(d.id)
            pull(d.id.single(), first.id.single())
        }
    }

    /** [action] by the person on [id], a minute after everything before it. */
    suspend fun on(id: Char, action: suspend Kind.(TybaDatabase) -> Unit) = at(id, ++time, action)

    /** [action] on [id], whose clock shows [minute] unless it has already heard of something later. */
    suspend fun at(id: Char, minute: Long, action: suspend Kind.(TybaDatabase) -> Unit) {
        val db = of(id).db
        db.useWriterConnection { c ->
            c.usePrepared("UPDATE sync_state SET clock = MAX(clock, ?1)") { st ->
                st.bindLong(1, start + minute * 60_000)
                st.step()
            }
        }
        kind.action(db)
    }

    suspend fun restart(id: Char) = of(id).store.start("$id")

    /** Everything [from] has that [to] has not seen, as one batch; returns how many changes that was. */
    suspend fun pull(to: Char, from: Char): Int {
        val (t, f) = of(to) to of(from)
        val page = f.store.after(t.cursors[f.id] ?: 0, t.id, limit = 1_000)
        if (page.isEmpty()) return 0
        t.store.apply(page)
        t.cursors[f.id] = page.last().seq
        return page.size
    }

    /** Syncs every pair until nothing is left to send. */
    suspend fun settle() {
        repeat(10) {
            var moved = 0
            for (x in all) for (y in all) if (x !== y) moved += pull(x.id.single(), y.id.single())
            if (moved == 0) return
        }
        error("The devices still send changes")
    }

    suspend fun shown() = all.associate { it.id to kind.shown(it.db) }

    suspend fun sent(from: Char, to: Char) = of(from).store.after(of(to).cursors["$from"] ?: 0, "$to", limit = 1_000)

    /** How many rows [id] keeps for want of their parent. */
    suspend fun setAside(id: Char) = of(id).db.useWriterConnection { c ->
        c.usePrepared("SELECT COUNT(*) FROM sync_log WHERE tbl LIKE 'aside:%'") { st ->
            st.step()
            st.getLong(0).toInt()
        }
    }

    suspend fun pruneMuchLater(id: Char) = SyncStore(of(id).db, clock = { start + 2 * TOMBSTONE_MAX_AGE_MILLIS }).prune()

    suspend fun lastSeq(id: Char) = of(id).store.lastSeq()

    /** Every device shows [expected]. */
    suspend fun assertAll(expected: Map<String, List<Int>>, why: String = "") = assertEquals(all.associate { it.id to expected }, shown(), "$kind $why")
}

private fun onEveryKind(devices: String, test: suspend Devices.() -> Unit) = runBlocking<Unit> {
    for (kind in Kind.entries) Devices(kind, devices).apply { start() }.test()
}

/** Playlists, groups and folders that merge by name (docs/sync.md) while one of them is deleted, renamed or changed elsewhere. */
class SameNamesTest {
    private val mix = "$SMALLER Mix"

    // why: the case of #2128
    @Test fun aNewOneMergedIntoOneDeletedElsewhereOutlivesTheDeletion() = onEveryKind("abc") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('c') { db ->
            make(db, GREATER, "Mix")
            (0..2).forEach { put(db, GREATER, it) }
        }
        pull('b', 'c')
        pull('c', 'b')
        pull('b', 'a')
        pull('a', 'b')
        settle()
        assertAll(mapOf(mix to listOf(0, 1, 2)))
    }

    @Test fun theDeviceThatDeletedItMayHearOfTheMergeFirst() = onEveryKind("abc") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('c') { db ->
            make(db, GREATER, "Mix")
            (0..2).forEach { put(db, GREATER, it) }
        }
        pull('b', 'c')
        pull('a', 'b')
        settle()
        assertAll(mapOf(mix to listOf(0, 1, 2)))
    }

    @Test fun aSecondOneMadeOnTheSameDeviceOutlivesAnOlderDeletionAfterARestart() = onEveryKind("ab") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('b') { db ->
            make(db, GREATER, "Mix")
            (0..2).forEach { put(db, GREATER, it) }
        }
        restart('b')
        pull('b', 'a')
        settle()
        assertAll(mapOf(mix to listOf(0, 1, 2)))
    }

    @Test fun whatBothOfThemHeldOutlivesTheDeletionToo() = onEveryKind("abc") {
        on('b') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 0)
            put(db, SMALLER, 1)
        }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('c') { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 1)
            put(db, GREATER, 2)
        }
        pull('b', 'c')
        // why: a hears of the merge before it sends its deletion, so only the deletions of the single children reach b
        pull('a', 'b')
        settle()
        assertAll(mapOf(mix to listOf(1, 2)))
    }

    @Test fun whatBothOfThemHeldOutlivesTheDeletionOnADeviceThatAppliedItBeforeTheMerge() = onEveryKind("abc") {
        on('b') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 1)
        }
        pull('a', 'b')
        pull('c', 'b')
        on('a') { delete(it, SMALLER) }
        on('c') { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 1)
            put(db, GREATER, 2)
        }
        // why: c still has the old one as well, so it takes what that one held away itself, later than the merge on b is dated
        pull('b', 'c')
        pull('c', 'a')
        settle()
        assertAll(mapOf(mix to listOf(1, 2)))
    }

    @Test fun aDeletionAfterTheMergeStillWins() = onEveryKind("abc") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('c') { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 0)
        }
        settle()
        assertAll(mapOf(mix to listOf(0)))
        on('a') { delete(it, SMALLER) }
        settle()
        assertAll(emptyMap())
    }

    @Test fun aDeletionMadeAfterTheNewOneByADeviceThatHasNotHeardOfItStillWins() = onEveryKind("abc") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('c') { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 0)
        }
        on('a') { delete(it, SMALLER) }
        pull('b', 'c')
        pull('a', 'b')
        settle()
        assertAll(emptyMap())
    }

    // why: whoever has seen the merge is stamped after it, however far behind the own clock is
    @Test fun aDeletionAfterTheMergeWinsOnADeviceWhoseClockIsBehind() = onEveryKind("abc") {
        at('b', 1) { make(it, SMALLER, "Mix") }
        at('c', 500) { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 0)
        }
        settle()
        assertAll(mapOf(mix to listOf(0)))
        at('a', 2) { delete(it, SMALLER) }
        settle()
        assertAll(emptyMap())
    }

    @Test fun twoDevicesThatMergeAtOnceEndWithTheSame() = onEveryKind("abcd") {
        on('a') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 0)
        }
        settle()
        on('a') { delete(it, SMALLER) }
        on('d') { db ->
            make(db, GREATER, "mix")
            put(db, GREATER, 1)
            put(db, GREATER, 2)
        }
        pull('b', 'd')
        pull('c', 'd')
        pull('b', 'c')
        pull('c', 'b')
        settle()
        assertEquals(1, shown().values.toSet().size, shown().toString())
        val (name, held) = shown().getValue("a").entries.single()
        assertEquals(mix, name)
        assertEquals(listOf(1, 2), held - 0)
    }

    @Test fun oneTakenOutBeforeTheMergeStaysOut() = onEveryKind("abc") {
        on('b') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 0)
            put(db, SMALLER, 1)
        }
        pull('a', 'b')
        on('a') { take(it, SMALLER, 0) }
        on('c') { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 2)
        }
        pull('b', 'c')
        settle()
        assertAll(mapOf(mix to listOf(1, 2)))
    }

    @Test fun nothingIsLoggedWhenNothingMerges() = onEveryKind("ab") {
        on('b') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 0)
        }
        on('a') { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 1)
        }
        settle()
        val before = lastSeq('a') to lastSeq('b')
        repeat(2) {
            restart('a')
            restart('b')
        }
        settle()
        assertEquals(before, lastSeq('a') to lastSeq('b'))
    }

    @Test fun aMergeSendsNothingOfASurvivorThatIsTheNewerOne() = onEveryKind("a") {
        on('a') { make(it, GREATER, "Mix") }
        on('a') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 0)
        }
        val before = lastSeq('a')
        restart('a')
        // why: the deletion of the one merged away is all there is to tell
        assertEquals(before + 1, lastSeq('a'))
    }

    // why: the case of #2152
    @Test fun oneRenamedAfterItsDeletionElsewhereHoldsTheSameOnBoth() = onEveryKind("ab") {
        on('b') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 0)
        }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('b') { put(it, SMALLER, 1) }
        pull('a', 'b')
        on('b') { rename(it, SMALLER, "Tunes") }
        pull('a', 'b')
        settle()
        assertAll(mapOf("$SMALLER Tunes" to listOf(1)))
    }

    @Test fun aMergeBringsBackWhatTheDeviceThatDeletedHadDropped() = onEveryKind("abc") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('b') { put(it, SMALLER, 0) }
        pull('a', 'b')
        on('c') { db ->
            make(db, GREATER, "Mix")
            put(db, GREATER, 1)
        }
        pull('b', 'c')
        pull('a', 'b')
        settle()
        assertAll(mapOf(mix to listOf(0, 1)))
    }

    @Test fun whatWasDroppedStaysAwayWhenItWasTakenOutBeforeTheRename() = onEveryKind("ab") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('b') { db ->
            put(db, SMALLER, 0)
            put(db, SMALLER, 1)
        }
        pull('a', 'b')
        on('b') { db ->
            take(db, SMALLER, 0)
            rename(db, SMALLER, "Tunes")
        }
        pull('a', 'b')
        settle()
        assertAll(mapOf("$SMALLER Tunes" to listOf(1)))
    }

    @Test fun whatWasDroppedGoesForGoodWithTheDeletion() = onEveryKind("abc") {
        on('b') { make(it, SMALLER, "Mix") }
        settle()
        on('a') { delete(it, SMALLER) }
        on('b') { put(it, SMALLER, 0) }
        pull('a', 'b')
        // why: only live rows are news to a peer, and a has none to send
        assertEquals(emptyList(), sent('a', to = 'c').filter { !it.deleted && it.device == "b" })
        settle()
        assertAll(emptyMap())
        restart('a')
        settle()
        assertAll(emptyMap())
    }

    @Test fun whatWasDroppedIsForgottenWithTheTombstones() = onEveryKind("ab") {
        on('b') { make(it, SMALLER, "Mix") }
        pull('a', 'b')
        on('a') { delete(it, SMALLER) }
        on('b') { put(it, SMALLER, 0) }
        pull('a', 'b')
        assertEquals(1, setAside('a'))
        pruneMuchLater('a')
        assertEquals(0, setAside('a'))
    }

    @Test fun aChannelChangedAfterItWasUnfollowedElsewhereHasItsRowsOnBoth() = runBlocking<Unit> {
        val d = Devices(Kind.GROUP, "ab").apply { start() }
        d.on('a') { it.subscriptions().delete("yt", "0") }
        d.on('b') { db ->
            make(db, SMALLER, "Mix")
            put(db, SMALLER, 0)
            db.feed().upsertAll(listOf(FeedItem("yt", "v", "0", "0", ContentType.VIDEO, "V", "u", fetchedAtMillis = 1)))
        }
        d.pull('a', 'b')
        d.on('b') { it.subscriptions().upsert(Subscription("yt", "0", "renamed")) }
        d.pull('a', 'b')
        d.settle()
        d.assertAll(mapOf(mix to listOf(0)))
        for (id in "ab") assertEquals(listOf("v"), d.db(id).feed().list().map { it.itemId }, "$id")
    }

    @Test fun whatASmartPlaylistLeavesOutOutlivesTheDeletion() = runBlocking<Unit> {
        val d = Devices(Kind.PLAYLIST, "abc").apply { start() }
        d.on('b') { make(it, SMALLER, "Mix") }
        d.pull('a', 'b')
        d.on('a') { delete(it, SMALLER) }
        d.on('c') { db ->
            make(db, GREATER, "Mix")
            db.playlists().insertExclusions(listOf(SmartExclusion(GREATER, "yt", "x")))
        }
        d.pull('b', 'c')
        d.pull('b', 'a')
        d.settle()
        for (id in "abc") assertEquals(listOf(SmartExclusion(SMALLER, "yt", "x")), d.db(id).playlists().listExclusions(), "$id")
    }
}
