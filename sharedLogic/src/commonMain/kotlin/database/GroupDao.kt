package io.gitlab.marcosfariasdev.tyba.sharedlogic.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
public interface GroupDao {
    @Query("SELECT * FROM user_groups ORDER BY position, id")
    public fun observe(): Flow<List<Group>>

    @Query("SELECT * FROM user_groups ORDER BY position, id")
    public suspend fun list(): List<Group>

    @Query("SELECT * FROM user_groups WHERE autoCategory IS NULL ORDER BY position, id")
    public fun observeUserGroups(): Flow<List<Group>>

    @Query("SELECT * FROM user_groups WHERE autoCategory IS NULL ORDER BY position, id")
    public suspend fun listUserGroups(): List<Group>

    @Query("SELECT * FROM user_groups WHERE id = :id")
    public suspend fun get(id: Long): Group?

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM user_groups")
    public suspend fun nextPosition(): Int

    @Insert public suspend fun insert(group: Group): Long

    @Update public suspend fun update(groups: List<Group>)

    @Query("DELETE FROM user_groups WHERE id = :id")
    public suspend fun delete(id: Long)

    @Query("DELETE FROM user_groups")
    public suspend fun deleteAll()

    @Query("SELECT * FROM group_members")
    public fun observeMembers(): Flow<List<GroupMember>>

    @Query("SELECT * FROM group_members")
    public suspend fun listMembers(): List<GroupMember>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun addMembers(members: List<GroupMember>)

    @Query("DELETE FROM group_members WHERE groupId = :groupId")
    public suspend fun clearMembers(groupId: Long)

    /** A user group (not a category) named [name] in any case, other than [exceptId]. */
    @Query("SELECT * FROM user_groups WHERE name = :name COLLATE NOCASE AND id != :exceptId AND autoCategory IS NULL LIMIT 1")
    public suspend fun nameTaken(name: String, exceptId: Long): Group?

    @Query("DELETE FROM group_members WHERE source = :source AND creatorId = :creatorId AND groupId IN (SELECT id FROM user_groups WHERE autoCategory IS NULL)")
    public suspend fun clearUserGroupsOf(source: String, creatorId: String)

    @Query("DELETE FROM group_members WHERE groupId = :groupId AND source = :source AND creatorId = :creatorId")
    public suspend fun removeMember(groupId: Long, source: String, creatorId: String)

    @Query("DELETE FROM user_groups WHERE autoCategory IS NOT NULL")
    public suspend fun deleteCategories()

    @Query("SELECT * FROM user_groups WHERE autoCategory = :category LIMIT 1")
    public suspend fun byAutoCategory(category: String): Group?

    @Query("SELECT * FROM group_members WHERE groupId = :groupId")
    public suspend fun membersOf(groupId: Long): List<GroupMember>

    @Query("SELECT * FROM group_bans")
    public fun observeBans(): Flow<List<GroupBan>>

    @Query("SELECT * FROM group_bans")
    public suspend fun listBans(): List<GroupBan>

    @Query("SELECT * FROM group_bans WHERE groupId = :groupId")
    public suspend fun bansOf(groupId: Long): List<GroupBan>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun addBans(bans: List<GroupBan>)

    @Query("DELETE FROM group_bans WHERE groupId = :groupId")
    public suspend fun clearBans(groupId: Long)

    @Query("DELETE FROM group_bans WHERE groupId = :groupId AND source = :source AND creatorId = :creatorId")
    public suspend fun removeBan(groupId: Long, source: String, creatorId: String)

    @Query("SELECT * FROM group_exclusions")
    public fun observeExclusions(): Flow<List<GroupExclusion>>

    @Query("SELECT * FROM group_exclusions")
    public suspend fun listExclusions(): List<GroupExclusion>

    @Query("SELECT * FROM group_exclusions WHERE groupId = :groupId")
    public suspend fun exclusionsOf(groupId: Long): List<GroupExclusion>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun addExclusions(exclusions: List<GroupExclusion>)

    @Query("DELETE FROM group_exclusions WHERE groupId = :groupId")
    public suspend fun clearExclusions(groupId: Long)

    @Query("SELECT * FROM group_media_links")
    public fun observeMediaLinks(): Flow<List<GroupMediaLink>>

    @Query("SELECT * FROM group_media_links")
    public suspend fun listMediaLinks(): List<GroupMediaLink>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public suspend fun addMediaLinks(links: List<GroupMediaLink>)

    @Query("DELETE FROM group_media_links WHERE groupId = :groupId")
    public suspend fun clearMediaLinks(groupId: Long)

    @Query("DELETE FROM group_media_links WHERE groupId = :groupId AND linkId = :linkId")
    public suspend fun removeMediaLink(groupId: Long, linkId: Long)
}
