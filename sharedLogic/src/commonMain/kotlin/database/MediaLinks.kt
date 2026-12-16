package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import kotlinx.coroutines.flow.Flow

/** Which channel or series a media link member is (ADR 0006): its source, its kind and its id there. */
public data class MemberKey(val source: String, val kind: SubscriptionKind, val refId: String) {
    /** A reference member (ADR 0006): no source, keyed by an external id "scheme:id", shown as "not on your sources", never fetched. */
    val isReference: Boolean get() = source == REFERENCE_SOURCE

    /** The subscription key this member has when followed. */
    val subKey: SubKey get() = SubKey(source, refId)

    public companion object {
        public const val REFERENCE_SOURCE: String = ""

        /** A reference member of [kind] for [externalId] ("scheme:id"). */
        public fun reference(kind: SubscriptionKind, externalId: String): MemberKey = MemberKey(REFERENCE_SOURCE, kind, externalId)
    }
}

/**
 * Two or more channels or series joined by the user into one page and one row (ADR 0006). [avatarSource]/[avatarKind]/[avatarRefId] name the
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
    /** The source this media link plays its copies from (docs/library.md); null follows [io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink.SourceOrderPref]. */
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

/** A group's ticked media link (ADR 0006): all its followed members' items go in the group. */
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

@Dao
public interface MediaLinkDao {
    @Query("SELECT * FROM media_links ORDER BY createdAtMillis, id")
    public fun observe(): Flow<List<MediaLink>>

    @Query("SELECT * FROM media_links ORDER BY createdAtMillis, id")
    public suspend fun list(): List<MediaLink>

    @Query("SELECT * FROM media_link_members ORDER BY linkId, position")
    public fun observeMembers(): Flow<List<MediaLinkMember>>

    @Query("SELECT * FROM media_link_members ORDER BY linkId, position")
    public suspend fun listMembers(): List<MediaLinkMember>

    @Query("SELECT * FROM media_link_members WHERE linkId = :id ORDER BY position")
    public suspend fun members(id: Long): List<MediaLinkMember>

    @Query("SELECT * FROM media_link_members WHERE source = :source AND refId = :refId")
    public suspend fun membersFor(source: String, refId: String): List<MediaLinkMember>

    @Query("SELECT * FROM media_links WHERE id = :id")
    public suspend fun get(id: Long): MediaLink?

    @Insert public suspend fun insert(link: MediaLink): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun addMembers(members: List<MediaLinkMember>)

    @Upsert public suspend fun putMembers(members: List<MediaLinkMember>)

    @Query("UPDATE media_links SET name = :name WHERE id = :id")
    public suspend fun rename(id: Long, name: String)

    @Query("UPDATE media_links SET preferredSource = :source WHERE id = :id")
    public suspend fun setPreferredSource(id: Long, source: String?)

    @Query("UPDATE media_links SET avatarSource = :source, avatarKind = :kind, avatarRefId = :refId WHERE id = :id")
    public suspend fun setAvatar(id: Long, source: String?, kind: SubscriptionKind?, refId: String?)

    @Query("DELETE FROM media_link_members WHERE linkId = :id AND source = :source AND kind = :kind AND refId = :refId")
    public suspend fun removeMember(id: Long, source: String, kind: SubscriptionKind, refId: String)

    @Query("UPDATE media_link_members SET name = :name, avatar = :avatar WHERE source = :source AND kind = :kind AND refId = :refId")
    public suspend fun setMemberDetails(source: String, kind: SubscriptionKind, refId: String, name: String, avatar: String?)

    @Query("DELETE FROM media_links WHERE id = :id")
    public suspend fun delete(id: Long)

    @Query("DELETE FROM media_links")
    public suspend fun deleteAll()

    @Query(
        "SELECT f.* FROM feed_items f JOIN media_link_members l ON l.source = f.source AND l.refId = f.creatorId " +
            "JOIN subscriptions s ON s.source = l.source AND s.creatorId = l.refId AND s.kind = l.kind WHERE l.linkId = :id " +
            "ORDER BY f.publishedAtMillis IS NULL, f.publishedAtMillis DESC, f.fetchedAtMillis DESC",
    )
    public fun observeUploads(id: Long): Flow<List<FeedItem>>

    /** The feed items of the link's followed channel members, the ones copies are matched among (docs/library.md). */
    @Query(
        "SELECT f.* FROM feed_items f JOIN media_link_members l ON l.source = f.source AND l.refId = f.creatorId " +
            "JOIN subscriptions s ON s.source = l.source AND s.creatorId = l.refId AND s.kind = l.kind WHERE l.linkId = :id AND l.kind = 'CHANNEL'",
    )
    public suspend fun channelUploads(id: Long): List<FeedItem>

    /** The feed items of the link's followed members of any kind, the ones copies are matched among (ADR 0006). */
    @Query(
        "SELECT f.* FROM feed_items f JOIN media_link_members l ON l.source = f.source AND l.refId = f.creatorId " +
            "JOIN subscriptions s ON s.source = l.source AND s.creatorId = l.refId AND s.kind = l.kind WHERE l.linkId = :id",
    )
    public suspend fun followedUploads(id: Long): List<FeedItem>

    /** A media link needs two members: drops the ones a removal left with fewer. */
    @Query("DELETE FROM media_links WHERE id NOT IN (SELECT linkId FROM media_link_members GROUP BY linkId HAVING COUNT(*) >= 2)")
    public suspend fun prune()
}

internal fun NewMember.row(linkId: Long, position: Int) = MediaLinkMember(linkId, key.source, key.kind, key.refId, name, avatar, url, type, position)
