package io.gitlab.marcosfariasdev.tyba.core.library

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
     * Creates [newGroups], writes the row (when missing) and the memberships of [groupIds] (allChannels = false only)
     * plus the new groups in one transaction, then starts the uploads fetch. Returns the created group ids.
     */
    public suspend fun subscribe(source: String, creator: CreatorRef, groupIds: Set<Long>, newGroups: List<String> = emptyList()): List<Long> {
        val created = db.useWriterConnection { tx ->
            tx.immediateTransaction {
                val groups = db.groups()
                val ids = newGroups.map { name ->
                    val n = name.trim()
                    require(n.isNotEmpty()) { "Group name is blank" }
                    require(groups.nameTaken(n, 0) == null) { "Group name taken: $n" }
                    groups.insert(Group(name = n, position = groups.nextPosition()))
                }
                if (db.subscriptions().get(source, creator.id) == null) {
                    db.subscriptions().upsert(Subscription(source, creator.id, creator.name, avatar = creator.avatar, addedAtMillis = library.clock()))
                }
                val explicit = groupIds.filter { id -> groups.get(id)?.allChannels == false }
                groups.addMembers((explicit + ids).distinct().map { GroupMember(it, source, creator.id) })
                ids
            }
        }
        library.subscribe(source, creator)
        return created
    }

    /** Feed items and memberships go with the row through the foreign-key cascade; a creator left with one subscription goes too. */
    public suspend fun remove(source: String, creatorId: String) {
        db.useWriterConnection { tx ->
            tx.immediateTransaction {
                db.subscriptions().delete(source, creatorId)
                db.creators().prune()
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
            val added = db.subscriptions().insertIgnore(unique.mapIndexed { i, s -> s.copy(addedAtMillis = now + i) }).count { it != -1L }
            val subscribed = db.subscriptions().list().map { it.key }.toSet()
            var touched = 0
            for ((name, keys) in groups) {
                val members = keys.filter { it in subscribed }.distinct()
                if (members.isEmpty()) continue
                val id = db.groups().byName(name)?.id ?: db.groups().insert(Group(name = name, position = db.groups().nextPosition()))
                db.groups().addMembers(members.map { GroupMember(id, it.source, it.creatorId) })
                touched++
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
