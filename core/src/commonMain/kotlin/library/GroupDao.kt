package io.gitlab.marcosfariasdev.tyba.core.library

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
public interface GroupDao {
    @Query("SELECT * FROM user_groups ORDER BY position, id") public fun observe(): Flow<List<Group>>
    @Query("SELECT * FROM user_groups ORDER BY position, id") public suspend fun list(): List<Group>
    @Query("SELECT * FROM user_groups WHERE id = :id") public suspend fun get(id: Long): Group?
    @Query("SELECT * FROM user_groups WHERE name = :name LIMIT 1") public suspend fun byName(name: String): Group?
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM user_groups") public suspend fun nextPosition(): Int
    @Insert public suspend fun insert(group: Group): Long
    @Update public suspend fun update(groups: List<Group>)
    @Query("DELETE FROM user_groups WHERE id = :id") public suspend fun delete(id: Long)
    @Query("DELETE FROM user_groups") public suspend fun deleteAll()
    @Query("SELECT * FROM group_members") public fun observeMembers(): Flow<List<GroupMember>>
    @Query("SELECT * FROM group_members") public suspend fun listMembers(): List<GroupMember>
    @Insert(onConflict = OnConflictStrategy.IGNORE) public suspend fun addMembers(members: List<GroupMember>)
    @Query("DELETE FROM group_members WHERE groupId = :groupId") public suspend fun clearMembers(groupId: Long)
    @Query("DELETE FROM group_members WHERE source = :source AND creatorId = :creatorId") public suspend fun clearGroupsOf(source: String, creatorId: String)
    @Query("SELECT * FROM user_groups WHERE name = :name COLLATE NOCASE AND id != :exceptId LIMIT 1") public suspend fun nameTaken(name: String, exceptId: Long): Group?
    @Query("SELECT * FROM user_groups WHERE autoCategory = :category LIMIT 1") public suspend fun byAutoCategory(category: String): Group?
    @Query("SELECT * FROM group_members WHERE groupId = :groupId") public suspend fun membersOf(groupId: Long): List<GroupMember>
}
