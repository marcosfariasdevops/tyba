package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** One creator over subscriptions on different sources, linked by the user (ADR 0027, 0040). [avatarSource]/[avatarCreatorId] name the member whose avatar it shows; null = the first member's. */
@Entity(tableName = "linked_creators")
public data class LinkedCreator(
    @PrimaryKey(autoGenerate = true) val id: Long = newRowId(),
    val name: String,
    val avatarSource: String? = null,
    val avatarCreatorId: String? = null,
    val createdAtMillis: Long = 0,
    /** The source this creator plays its copies of a video from (ADR 0040); null follows [SourceOrderPref]. */
    val preferredSource: String? = null,
)

/** A subscription's place in a [LinkedCreator]; the primary key keeps a subscription in at most one creator. */
@Entity(
    tableName = "linked_members",
    primaryKeys = ["source", "creatorId"],
    foreignKeys = [
        ForeignKey(LinkedCreator::class, ["id"], ["linkId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Subscription::class, ["source", "creatorId"], ["source", "creatorId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("linkId")],
)
public data class LinkedMember(val linkId: Long, val source: String, val creatorId: String, val position: Int)

@Dao
public interface CreatorDao {
    @Query("SELECT * FROM linked_creators ORDER BY createdAtMillis, id") public fun observe(): Flow<List<LinkedCreator>>
    @Query("SELECT * FROM linked_creators ORDER BY createdAtMillis, id") public suspend fun list(): List<LinkedCreator>
    @Query("SELECT * FROM linked_members ORDER BY linkId, position") public fun observeMembers(): Flow<List<LinkedMember>>
    @Query("SELECT * FROM linked_members ORDER BY linkId, position") public suspend fun listMembers(): List<LinkedMember>
    @Query("SELECT * FROM linked_creators WHERE id = :id") public suspend fun get(id: Long): LinkedCreator?
    @Insert public suspend fun insert(creator: LinkedCreator): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) public suspend fun putMembers(members: List<LinkedMember>)
    @Query("UPDATE linked_creators SET name = :name WHERE id = :id") public suspend fun rename(id: Long, name: String)
    @Query("UPDATE linked_creators SET preferredSource = :source WHERE id = :id") public suspend fun setPreferredSource(id: Long, source: String?)
    @Query("UPDATE linked_creators SET avatarSource = :source, avatarCreatorId = :creatorId WHERE id = :id") public suspend fun setAvatar(id: Long, source: String?, creatorId: String?)
    @Query("DELETE FROM linked_members WHERE source = :source AND creatorId = :creatorId") public suspend fun removeMember(source: String, creatorId: String)
    @Query("DELETE FROM linked_creators WHERE id = :id") public suspend fun delete(id: Long)
    @Query("DELETE FROM linked_creators") public suspend fun deleteAll()
    @Query(
        "SELECT f.* FROM feed_items f JOIN linked_members l ON l.source = f.source AND l.creatorId = f.creatorId WHERE l.linkId = :id " +
            "ORDER BY f.publishedAtMillis IS NULL, f.publishedAtMillis DESC, f.fetchedAtMillis DESC",
    )
    public fun observeUploads(id: Long): Flow<List<FeedItem>>
    @Query("SELECT f.* FROM feed_items f JOIN linked_members l ON l.source = f.source AND l.creatorId = f.creatorId WHERE l.linkId = :id")
    public suspend fun uploads(id: Long): List<FeedItem>
    /** A creator needs two members: drops the ones an unlink or an unsubscribe left with fewer. */
    @Query("DELETE FROM linked_creators WHERE id NOT IN (SELECT linkId FROM linked_members GROUP BY linkId HAVING COUNT(*) >= 2)") public suspend fun prune()
}

/** A [LinkedCreator] with its subscriptions, in the order they were linked. */
public data class CreatorView(val creator: LinkedCreator, val members: List<Subscription>) {
    val id: Long get() = creator.id
    val name: String get() = creator.name
    val keys: List<SubKey> get() = members.map { it.key }
    val sources: List<String> get() = members.map { it.source }
    /** The chosen member's avatar, else the first member's that has one. */
    val avatar: String? get() =
        members.firstOrNull { it.source == creator.avatarSource && it.creatorId == creator.avatarCreatorId }?.avatar ?: members.firstNotNullOfOrNull { it.avatar }
    /** The member whose avatar shows. */
    val avatarMember: SubKey? get() =
        members.firstOrNull { it.source == creator.avatarSource && it.creatorId == creator.avatarCreatorId }?.key ?: members.firstOrNull { it.avatar != null }?.key
}

/** Every creator and which one each linked subscription belongs to. */
public class CreatorLinks(public val creators: List<CreatorView>) {
    private val byKey: Map<SubKey, CreatorView> = creators.flatMap { c -> c.keys.map { it to c } }.toMap()
    private val byId: Map<Long, CreatorView> = creators.associateBy { it.id }

    public fun of(key: SubKey): CreatorView? = byKey[key]
    public fun byId(id: Long): CreatorView? = byId[id]
    /** [key] and the subscriptions linked with it. */
    public fun siblings(key: SubKey): Set<SubKey> = byKey[key]?.keys?.toSet() ?: setOf(key)
    public fun isEmpty(): Boolean = creators.isEmpty()

    public companion object {
        public val EMPTY: CreatorLinks = CreatorLinks(emptyList())
    }
}

/** Joins the rows; a creator left with fewer than two subscribed members reads as not there. */
public fun creatorLinks(creators: List<LinkedCreator>, members: List<LinkedMember>, subscriptions: List<Subscription>): CreatorLinks {
    val subs = subscriptions.associateBy { it.key }
    val grouped = members.groupBy { it.linkId }
    return CreatorLinks(creators.mapNotNull { c ->
        val ms = grouped[c.id].orEmpty().sortedBy { it.position }.mapNotNull { subs[SubKey(it.source, it.creatorId)] }
        if (ms.size >= 2) CreatorView(c, ms) else null
    })
}

internal fun Library.linkRows(): Flow<Pair<List<LinkedCreator>, List<LinkedMember>>> =
    combine(db.creators().observe(), db.creators().observeMembers()) { c, m -> c to m }

public fun Library.creatorLinks(): Flow<CreatorLinks> =
    combine(linkRows(), db.subscriptions().observe()) { (c, m), subs -> creatorLinks(c, m, subs) }

public fun Library.creator(id: Long): Flow<CreatorView?> = creatorLinks().map { it.byId(id) }.distinctUntilChanged()

/**
 * The subscriptions [key] can be linked with: not already with it, and whose creator (or itself) shares no source with
 * [key]'s, since a creator has at most one subscription per source. By name.
 */
public fun linkCandidates(key: SubKey, subscriptions: List<Subscription>, links: CreatorLinks): List<Subscription> {
    val mine = links.siblings(key)
    val mySources = subscriptions.filter { it.key in mine }.map { it.source }.toSet() + key.source
    val bySub = subscriptions.associateBy { it.key }
    return subscriptions.filter { s ->
        s.kind == SubscriptionKind.CHANNEL && s.key !in mine && links.siblings(s.key).mapNotNull { bySub[it]?.source }.none { it in mySources }
    }.sortedBy { it.name.lowercase() }
}

/**
 * Links [a] with [b] and returns the creator's id. A creator of either one takes the other in ([a]'s first); when both have
 * one, [b]'s members move into [a]'s. A new creator takes [a]'s name and avatar. Throws [IllegalArgumentException] for
 * a key that is not subscribed, the same key twice, or two subscriptions on one source.
 */
public suspend fun Library.linkCreators(a: SubKey, b: SubKey): Long = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        require(a != b) { "Cannot link a subscription with itself" }
        val subA = requireNotNull(db.subscriptions().get(a.source, a.creatorId)) { "Not subscribed: $a" }
        val subB = requireNotNull(db.subscriptions().get(b.source, b.creatorId)) { "Not subscribed: $b" }
        require(subA.kind == SubscriptionKind.CHANNEL && subB.kind == SubscriptionKind.CHANNEL) { "A series cannot be linked" }
        val rows = db.creators().listMembers()
        val linkOf = rows.associate { SubKey(it.source, it.creatorId) to it.linkId }
        val la = linkOf[a]
        val lb = linkOf[b]
        if (la != null && la == lb) return@immediateTransaction la
        val groupA = la?.let { id -> rows.filter { it.linkId == id }.sortedBy { it.position }.map { SubKey(it.source, it.creatorId) } } ?: listOf(a)
        val groupB = lb?.let { id -> rows.filter { it.linkId == id }.sortedBy { it.position }.map { SubKey(it.source, it.creatorId) } } ?: listOf(b)
        require(groupA.map { it.source }.intersect(groupB.map { it.source }.toSet()).isEmpty()) { "A creator has one subscription per source" }
        val target = la ?: lb ?: db.creators().insert(LinkedCreator(name = subA.name, avatarSource = a.source, avatarCreatorId = a.creatorId, createdAtMillis = clock()))
        val ordered = if (la == null && lb != null) groupB + groupA else groupA + groupB
        db.creators().putMembers(ordered.mapIndexed { i, k -> LinkedMember(target, k.source, k.creatorId, i) })
        if (la != null && lb != null) db.creators().delete(lb)
        rematchCreators(listOf(target))
        target
    }
}

/** Takes [key] out of its creator; a creator left with one subscription goes away. */
public suspend fun Library.unlinkCreator(key: SubKey) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val link = db.creators().listMembers().firstOrNull { it.source == key.source && it.creatorId == key.creatorId }?.linkId
            db.creators().removeMember(key.source, key.creatorId)
            db.creators().prune()
            link?.let { rematchCreators(listOf(it)) }
        }
    }
}

public suspend fun Library.renameCreator(id: Long, name: String) {
    val n = name.trim()
    require(n.isNotEmpty()) { "Name is blank" }
    db.creators().rename(id, n)
}

/** Shows [key]'s avatar for creator [id]. */
public suspend fun Library.setCreatorAvatar(id: Long, key: SubKey) {
    db.creators().setAvatar(id, key.source, key.creatorId)
}

/** One row of the Subscriptions list: a subscription on its own, or a creator standing for its members. */
public sealed interface SubscriptionRow {
    public val name: String
    public val key: String

    public data class Single(val subscription: Subscription) : SubscriptionRow {
        override val name: String get() = subscription.name
        override val key: String get() = subscription.source + "\u0000" + subscription.creatorId
    }

    public data class Linked(val creator: CreatorView) : SubscriptionRow {
        override val name: String get() = creator.name
        override val key: String get() = "creator\u0000" + creator.id
    }
}

/** [shown] as rows: a linked subscription becomes its creator's row, once, when any member is shown. By name. */
public fun subscriptionRows(shown: List<Subscription>, links: CreatorLinks): List<SubscriptionRow> {
    val seen = mutableSetOf<Long>()
    return shown.mapNotNull { s ->
        val c = links.of(s.key)
        when {
            c == null -> SubscriptionRow.Single(s)
            seen.add(c.id) -> SubscriptionRow.Linked(c)
            else -> null
        }
    }.sortedBy { it.name.lowercase() }
}

/** The subscriptions behind the [rows] whose key is in [onScreen]: a single row's subscription, a creator row's members, in row order. */
public fun subscriptionsOnScreen(rows: List<SubscriptionRow>, onScreen: Set<Any?>): List<Subscription> =
    rows.filter { it.key in onScreen }.flatMap { r ->
        when (r) {
            is SubscriptionRow.Single -> listOf(r.subscription)
            is SubscriptionRow.Linked -> r.creator.members
        }
    }

/** The known uploads of creator [id]'s subscriptions in one list, newest first, Distractions applied. */
public fun Library.creatorUploads(id: Long): Flow<List<FeedItem>> =
    combine(db.creators().observeUploads(id), distractions()) { items, d -> items.filterNot { d.hides(Surface.CREATOR_PAGE, it.candidate()) } }
