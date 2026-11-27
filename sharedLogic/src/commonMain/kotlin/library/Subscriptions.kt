package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.CreatorRef
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

public data class ImportResult(val added: Int, val existing: Int, val groups: Int, val skipped: Int = 0)

/** Subscription reads and writes; the one place the UI goes through for them. */
public class Subscriptions internal constructor(private val library: Library) {
    private val db get() = library.db
    private val importsFlow = MutableStateFlow(0)

    /** How many imports added subscriptions since start, so the Feed can go to the newest items after one. */
    public val imports: StateFlow<Int> = importsFlow.asStateFlow()

    public fun all(): Flow<List<Subscription>> = db.subscriptions().observe()

    public fun failed(): Flow<List<Subscription>> = db.subscriptions().observeFailed()

    public fun of(source: String, creatorId: String): Flow<Subscription?> =
        db.subscriptions().observe().map { subs -> subs.firstOrNull { it.source == source && it.creatorId == creatorId } }.distinctUntilChanged()

    /**
     * Creates [newGroups], writes the row (when missing) and ticks [groupIds] plus the new groups as the Groups dialog does
     * ([setGroupsOfAll]: an unticked group whose rule matches bans the channel) in one transaction, then starts the uploads fetch. Returns the created group ids.
     */
    public suspend fun subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long> {
        val created = add(Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = library.clock()), groupIds, newGroups)
        library.subscribe(source, creator)
        return created
    }

    /** The write half of [subscribe] for any kind: creates [newGroups], writes [row] when missing and ticks the groups, in one transaction. */
    internal suspend fun add(row: Subscription, groupIds: Set<Long>, newGroups: List<String>): List<Long> =
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val ids = newGroups.map { library.createGroupNamed(it) }
                if (db.subscriptions().get(row.source, row.creatorId) == null) {
                    db.subscriptions().upsert(row)
                    library.rememberUrlId(row.memberKey, row.url)
                }
                library.applyTicks(library.groupModel(), listOf(row.key), groupIds + ids)
                ids
            }
        }

    /** Feed items and memberships go with the row through the foreign-key cascade, the channel's cached pages with it; its media link members stay, unfollowed (ADR 0071). */
    public suspend fun remove(source: String, creatorId: String) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val links = db.mediaLinks().membersFor(source, creatorId).map { it.linkId }.distinct()
                db.subscriptions().delete(source, creatorId)
                db.channelCache().deleteChannel(source, creatorId)
                library.rematchMediaLinks(links)
            }
        }
    }

    /** Adds [subs] that are not subscribed yet and puts members into groups by name (creating missing groups at the end). */
    public suspend fun importAll(
        subs: List<Subscription>,
        groups: List<Pair<String, List<SubKey>>> = emptyList(),
        skipped: Int = 0,
    ): ImportResult = db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val now = library.clock()
            val unique = subs.distinctBy { it.key }
            // why: one millisecond apart, so the refresh round (oldest added first among equals) follows the import file's order
            val inserted = db.subscriptions().insertIgnore(unique.mapIndexed { i, s -> s.copy(addedAtMillis = now + i) })
            unique.zip(inserted).filter { it.second != -1L }.forEach { (s, _) -> library.rememberUrlId(s.memberKey, s.url) }
            val added = inserted.count { it != -1L }
            val subscribed = db.subscriptions().list().map { it.key }.toSet()
            var touched = 0
            for ((name, keys) in groups) {
                val members = keys.filter { it in subscribed }.distinct()
                if (members.isEmpty()) continue
                if (library.addToGroupNamed(name, members)) touched++
            }
            ImportResult(added, unique.size - added, touched, skipped)
        }
    }.also {
        if (it.added > 0) {
            importsFlow.update { n -> n + 1 }
            library.refreshLater()
            library.fetchMissingAvatarsLater()
        }
    }
}
