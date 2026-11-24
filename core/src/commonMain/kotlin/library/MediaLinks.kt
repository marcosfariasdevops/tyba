package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Which channel or series a media link member is (ADR 0071): its source, its kind and its id there. */
public data class MemberKey(val source: String, val kind: SubscriptionKind, val refId: String) {
    /** A reference member (ADR 0072): no source, keyed by an external id "scheme:id", shown as "not on your sources", never fetched. */
    val isReference: Boolean get() = source == REFERENCE_SOURCE

    /** The subscription key this member has when followed. */
    val subKey: SubKey get() = SubKey(source, refId)

    public companion object {
        public const val REFERENCE_SOURCE: String = ""

        /** A reference member of [kind] for [externalId] ("scheme:id"). */
        public fun reference(kind: SubscriptionKind, externalId: String): MemberKey = MemberKey(REFERENCE_SOURCE, kind, externalId)
    }
}

/** The member key a subscription has in a media link. */
public val Subscription.memberKey: MemberKey get() = MemberKey(source, kind, creatorId)

/**
 * Two or more channels or series joined by the user into one page and one row (ADR 0071). [avatarSource]/[avatarKind]/[avatarRefId] name the
 * member whose avatar it shows; null = the first member's that has one.
 */
@Entity(tableName = "media_links")
public data class MediaLink(
    @PrimaryKey(autoGenerate = true) val id: Long = newRowId(),
    val name: String,
    val avatarSource: String? = null,
    val avatarKind: SubscriptionKind? = null,
    val avatarRefId: String? = null,
    val createdAtMillis: Long = 0,
    /** The source this media link plays its copies from (ADR 0040); null follows [SourceOrderPref]. */
    val preferredSource: String? = null,
) {
    val avatarKey: MemberKey? get() =
        if (avatarSource != null && avatarKind != null && avatarRefId != null) MemberKey(avatarSource, avatarKind, avatarRefId) else null
}

/** One member of a [MediaLink], followed or not; its name, avatar, url and type are cached here, since it has no foreign key to subscriptions. */
@Entity(
    tableName = "media_link_members",
    primaryKeys = ["linkId", "source", "kind", "refId"],
    foreignKeys = [ForeignKey(MediaLink::class, ["id"], ["linkId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("source", "refId")],
)
public data class MediaLinkMember(
    val linkId: Long,
    val source: String,
    val kind: SubscriptionKind,
    val refId: String,
    val name: String,
    val avatar: String? = null,
    val url: String? = null,
    val type: ContentType? = null,
    val position: Int = 0,
) {
    val key: MemberKey get() = MemberKey(source, kind, refId)
}

/** A group's ticked media link (ADR 0071): all its followed members' items go in the group. */
@Entity(
    tableName = "group_media_links",
    primaryKeys = ["groupId", "linkId"],
    foreignKeys = [
        ForeignKey(Group::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(MediaLink::class, ["id"], ["linkId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("linkId")],
)
public data class GroupMediaLink(val groupId: Long, val linkId: Long)

/** What a caller hands in to add a member: its key and the cached details. */
public data class NewMember(val key: MemberKey, val name: String, val avatar: String? = null, val url: String? = null, val type: ContentType? = null)

/** This subscription as a member to add. */
public fun Subscription.asMember(type: ContentType? = null): NewMember = NewMember(memberKey, name, avatar, url, type)

/** A member and its subscription; null subscription = not followed. */
public data class MemberView(val member: MediaLinkMember, val subscription: Subscription?) {
    val key: MemberKey get() = member.key
    val followed: Boolean get() = subscription != null
    /** The subscription's name when followed, else the cached one. */
    val name: String get() = subscription?.name ?: member.name
    /** The subscription's avatar when followed, else the cached one. */
    val avatar: String? get() = if (subscription != null) subscription.avatar else member.avatar
}

/** A [MediaLink] with its members in position order. */
public data class MediaLinkView(val link: MediaLink, val members: List<MemberView>) {
    val id: Long get() = link.id
    val name: String get() = link.name
    val keys: List<MemberKey> get() = members.map { it.key }
    /** The members' sources, distinct, in member order. */
    val sources: List<String> get() = members.map { it.key.source }.distinct()
    /** The followed members' subscriptions, in member order. */
    val followed: List<Subscription> get() = members.mapNotNull { it.subscription }
    /** The chosen member's avatar, else the first member's that has one. */
    val avatar: String? get() = chosen()?.avatar ?: members.firstNotNullOfOrNull { it.avatar }
    /** The member whose avatar shows. */
    val avatarMember: MemberKey? get() = chosen()?.key ?: members.firstOrNull { it.avatar != null }?.key

    private fun chosen(): MemberView? = link.avatarKey?.let { k -> members.firstOrNull { it.key == k && it.avatar != null } }
}

/** Every media link, ordered by creation time then id, and which ones each member is in. */
public class MediaLinks(public val links: List<MediaLinkView>) {
    private val byKey: Map<MemberKey, List<MediaLinkView>> = links.flatMap { l -> l.keys.distinct().map { it to l } }.groupBy({ it.first }, { it.second })
    private val bySubKey: Map<SubKey, List<MediaLinkView>> = links.flatMap { l -> l.keys.map { it.subKey }.distinct().map { it to l } }.groupBy({ it.first }, { it.second })
    private val byId: Map<Long, MediaLinkView> = links.associateBy { it.id }

    /** Every media link [key] is in, in link order. */
    public fun of(key: MemberKey): List<MediaLinkView> = byKey[key].orEmpty()

    /** Every media link a member with [key]'s source and id is in, of any kind, in link order. */
    public fun of(key: SubKey): List<MediaLinkView> = bySubKey[key].orEmpty()

    public fun byId(id: Long): MediaLinkView? = byId[id]

    /** [key] and the followed members of every media link it is in; groups take them together until they hold media links (step 4 of #149). */
    public fun siblings(key: SubKey): Set<SubKey> = of(key).flatMap { l -> l.followed.map { it.key } }.toSet() + key

    public fun isEmpty(): Boolean = links.isEmpty()

    public companion object {
        public val EMPTY: MediaLinks = MediaLinks(emptyList())
    }
}

/** Pure join: members whose subscription does not exist are unfollowed members, not dropped. A link with fewer than two member rows reads as not there. */
public fun mediaLinks(links: List<MediaLink>, members: List<MediaLinkMember>, subscriptions: List<Subscription>): MediaLinks {
    val subs = subscriptions.associateBy { it.memberKey }
    val grouped = members.groupBy { it.linkId }
    return MediaLinks(links.sortedWith(compareBy<MediaLink>({ it.createdAtMillis }, { it.id })).mapNotNull { l ->
        val ms = grouped[l.id].orEmpty().sortedBy { it.position }
        if (ms.size >= 2) MediaLinkView(l, ms.map { MemberView(it, subs[it.key]) }) else null
    })
}

@Dao
public interface MediaLinkDao {
    @Query("SELECT * FROM media_links ORDER BY createdAtMillis, id") public fun observe(): Flow<List<MediaLink>>
    @Query("SELECT * FROM media_links ORDER BY createdAtMillis, id") public suspend fun list(): List<MediaLink>
    @Query("SELECT * FROM media_link_members ORDER BY linkId, position") public fun observeMembers(): Flow<List<MediaLinkMember>>
    @Query("SELECT * FROM media_link_members ORDER BY linkId, position") public suspend fun listMembers(): List<MediaLinkMember>
    @Query("SELECT * FROM media_link_members WHERE linkId = :id ORDER BY position") public suspend fun members(id: Long): List<MediaLinkMember>
    @Query("SELECT * FROM media_link_members WHERE source = :source AND refId = :refId") public suspend fun membersFor(source: String, refId: String): List<MediaLinkMember>
    @Query("SELECT * FROM media_links WHERE id = :id") public suspend fun get(id: Long): MediaLink?
    @Insert public suspend fun insert(link: MediaLink): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun addMembers(members: List<MediaLinkMember>)
    @Upsert public suspend fun putMembers(members: List<MediaLinkMember>)
    @Query("UPDATE media_links SET name = :name WHERE id = :id") public suspend fun rename(id: Long, name: String)
    @Query("UPDATE media_links SET preferredSource = :source WHERE id = :id") public suspend fun setPreferredSource(id: Long, source: String?)
    @Query("UPDATE media_links SET avatarSource = :source, avatarKind = :kind, avatarRefId = :refId WHERE id = :id")
    public suspend fun setAvatar(id: Long, source: String?, kind: SubscriptionKind?, refId: String?)
    @Query("DELETE FROM media_link_members WHERE linkId = :id AND source = :source AND kind = :kind AND refId = :refId")
    public suspend fun removeMember(id: Long, source: String, kind: SubscriptionKind, refId: String)
    @Query("UPDATE media_link_members SET name = :name, avatar = :avatar WHERE source = :source AND kind = :kind AND refId = :refId")
    public suspend fun setMemberDetails(source: String, kind: SubscriptionKind, refId: String, name: String, avatar: String?)
    @Query("DELETE FROM media_links WHERE id = :id") public suspend fun delete(id: Long)
    @Query("DELETE FROM media_links") public suspend fun deleteAll()
    @Query(
        "SELECT f.* FROM feed_items f JOIN media_link_members l ON l.source = f.source AND l.refId = f.creatorId " +
            "JOIN subscriptions s ON s.source = l.source AND s.creatorId = l.refId AND s.kind = l.kind WHERE l.linkId = :id " +
            "ORDER BY f.publishedAtMillis IS NULL, f.publishedAtMillis DESC, f.fetchedAtMillis DESC",
    )
    public fun observeUploads(id: Long): Flow<List<FeedItem>>
    /** The feed items of the link's followed channel members, the ones copies are matched among (ADR 0040). */
    @Query(
        "SELECT f.* FROM feed_items f JOIN media_link_members l ON l.source = f.source AND l.refId = f.creatorId " +
            "JOIN subscriptions s ON s.source = l.source AND s.creatorId = l.refId AND s.kind = l.kind WHERE l.linkId = :id AND l.kind = 'CHANNEL'",
    )
    public suspend fun channelUploads(id: Long): List<FeedItem>
    /** The feed items of the link's followed members of any kind, the ones copies are matched among (ADR 0071). */
    @Query(
        "SELECT f.* FROM feed_items f JOIN media_link_members l ON l.source = f.source AND l.refId = f.creatorId " +
            "JOIN subscriptions s ON s.source = l.source AND s.creatorId = l.refId AND s.kind = l.kind WHERE l.linkId = :id",
    )
    public suspend fun followedUploads(id: Long): List<FeedItem>
    /** A media link needs two members: drops the ones a removal left with fewer. */
    @Query("DELETE FROM media_links WHERE id NOT IN (SELECT linkId FROM media_link_members GROUP BY linkId HAVING COUNT(*) >= 2)") public suspend fun prune()
}

internal fun Library.linkRows(): Flow<Pair<List<MediaLink>, List<MediaLinkMember>>> =
    combine(db.mediaLinks().observe(), db.mediaLinks().observeMembers()) { l, m -> l to m }

/** Every media link with its members, kept up to date. */
public fun Library.mediaLinks(): Flow<MediaLinks> =
    combine(linkRows(), db.subscriptions().observe()) { (l, m), subs -> mediaLinks(l, m, subs) }

/** Media link [id]; null once it is gone. */
public fun Library.mediaLink(id: Long): Flow<MediaLinkView?> = mediaLinks().map { it.byId(id) }.distinctUntilChanged()

private fun NewMember.row(linkId: Long, position: Int) =
    MediaLinkMember(linkId, key.source, key.kind, key.refId, name, avatar, url, type, position)

/**
 * Makes a new media link of [a] and [b] and returns its id: named after [a], with [a]'s avatar. Never merges with an existing one, so
 * either may be in other links too. Throws [IllegalArgumentException] when both are the same member.
 */
public suspend fun Library.newMediaLink(a: NewMember, b: NewMember): Long = db.useWriterConnection { tx ->
    tx.immediateTransaction {
        require(a.key != b.key) { "Cannot link a member with itself" }
        val id = db.mediaLinks().insert(
            MediaLink(name = a.name, avatarSource = a.key.source, avatarKind = a.key.kind, avatarRefId = a.key.refId, createdAtMillis = clock()),
        )
        db.mediaLinks().addMembers(listOf(a.row(id, 0), b.row(id, 1)))
        rememberUrlId(a.key, a.url)
        rememberUrlId(b.key, b.url)
        rematchMediaLinks(listOf(id))
        id
    }
}

/** Appends [member] to media link [id]; a member already in it stays where it is. Throws [IllegalArgumentException] for an unknown id. */
public suspend fun Library.addToMediaLink(id: Long, member: NewMember) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            requireNotNull(db.mediaLinks().get(id)) { "No media link $id" }
            val members = db.mediaLinks().members(id)
            if (members.any { it.key == member.key }) return@immediateTransaction
            db.mediaLinks().addMembers(listOf(member.row(id, (members.maxOfOrNull { it.position } ?: -1) + 1)))
            rememberUrlId(member.key, member.url)
            rematchMediaLinks(listOf(id))
        }
    }
}

/** Takes [key] out of media link [id]; a link left with fewer than two members goes, with its matches and group ticks. */
public suspend fun Library.removeFromMediaLink(id: Long, key: MemberKey) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            db.mediaLinks().removeMember(id, key.source, key.kind, key.refId)
            db.mediaLinks().prune()
            rematchMediaLinks(listOf(id))
        }
    }
}

/** Moves [key] to index [to] (clamped) of media link [id]'s members. */
public suspend fun Library.moveMember(id: Long, key: MemberKey, to: Int) {
    db.useWriterConnection { tx ->
        tx.immediateTransaction {
            val members = db.mediaLinks().members(id).toMutableList()
            val from = members.indexOfFirst { it.key == key }
            if (from < 0) return@immediateTransaction
            val m = members.removeAt(from)
            members.add(to.coerceIn(0, members.size), m)
            db.mediaLinks().putMembers(members.mapIndexed { i, it -> it.copy(position = i) })
        }
    }
}

/** Renames media link [id] to [name], trimmed; throws [IllegalArgumentException] for a blank one. */
public suspend fun Library.renameMediaLink(id: Long, name: String) {
    val n = name.trim()
    require(n.isNotEmpty()) { "Name is blank" }
    db.mediaLinks().rename(id, n)
}

/** Shows [key]'s avatar for media link [id]. */
public suspend fun Library.setMediaLinkAvatar(id: Long, key: MemberKey) {
    db.mediaLinks().setAvatar(id, key.source, key.kind, key.refId)
}

/** One row of the Subscriptions list: a subscription on its own, or a media link standing for its members. */
public sealed interface SubscriptionRow {
    public val name: String
    public val key: String

    public data class Single(val subscription: Subscription) : SubscriptionRow {
        override val name: String get() = subscription.name
        override val key: String get() = subscription.source + "\u0000" + subscription.creatorId
    }

    public data class Linked(val link: MediaLinkView) : SubscriptionRow {
        override val name: String get() = link.name
        override val key: String get() = "link\u0000" + link.id
    }
}

/**
 * [shown] as rows: one row per media link with a followed member in [shown], and a row of its own for each subscription in no media link.
 * [unfiltered] also lists the media links with no followed member. By name.
 */
public fun subscriptionRows(shown: List<Subscription>, links: MediaLinks, unfiltered: Boolean = false): List<SubscriptionRow> {
    val linked = LinkedHashSet<MediaLinkView>()
    val singles = ArrayList<SubscriptionRow>()
    for (s in shown) {
        val of = links.of(s.memberKey)
        if (of.isEmpty()) singles += SubscriptionRow.Single(s) else linked += of
    }
    if (unfiltered) linked += links.links.filter { it.followed.isEmpty() }
    return (singles + linked.map { SubscriptionRow.Linked(it) }).sortedBy { it.name.lowercase() }
}

/** The subscriptions behind the [rows] whose key is in [onScreen]: a single row's subscription, a link row's followed members, in row order. */
public fun subscriptionsOnScreen(rows: List<SubscriptionRow>, onScreen: Set<Any?>): List<Subscription> =
    rows.filter { it.key in onScreen }.flatMap { r ->
        when (r) {
            is SubscriptionRow.Single -> listOf(r.subscription)
            is SubscriptionRow.Linked -> r.link.followed
        }
    }

/** The feed items of media link [id]'s followed members, of any kind, newest first, Distractions applied. */
public fun Library.mediaLinkUploads(id: Long): Flow<List<FeedItem>> =
    combine(db.mediaLinks().observeUploads(id), distractions()) { items, d -> items.filterNot { d.hides(Surface.CREATOR_PAGE, it.candidate()) } }
