---
id: 002.2
title: Groups API (CRUD, ordering, membership, also-in)
wave: 002
depends_on: [001.1]
---

## Goal
The core API for user groups: create, rename, edit filters and channels, delete, reorder, set a channel's groups, and the "also in" lookup (grill §1, §2).

## Scope
In: `Groups.kt`, edits to `GroupDao.kt` (this plan owns it in wave 2), `GroupsTest.kt`.
Not in: feed filtering by group (003.1), UI, schema changes (no entity changes).

## Files
- `core/src/commonMain/kotlin/library/Groups.kt`
- `core/src/commonMain/kotlin/library/GroupDao.kt`
- `core/src/commonTest/kotlin/library/GroupsTest.kt`

## Steps
Context: package `io.gitlab.marcosfariasdev.tyba.core.library`. From 001.1: `Group(id, name, position, types: Set<ContentType>, sources: Set<String>, allChannels: Boolean)` (empty types/sources = any; `allChannels = false` means only its members count, and no members matches nothing, grill §1), `GroupMember(groupId, source, creatorId)`, `SubKey`, `db.groups()` (`GroupDao`: `observe`, `list`, `get`, `byName`, `nextPosition`, `insert`, `update(List<Group>)`, `delete`, `observeMembers`, `listMembers`, `addMembers` (ignore conflicts), `clearMembers(groupId)`, `clearGroupsOf(source, creatorId)`), transactions via `db.useWriterConnection { it.immediateTransaction { ... } }` (imports `androidx.room.useWriterConnection`, `androidx.room.immediateTransaction`; see `Merge.kt`), tests via `testLibrary()`. Membership rows need an existing subscription (foreign key). Run gradle as `ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew ...`.

1. `GroupDao.kt`: add `@Query("SELECT * FROM user_groups WHERE name = :name COLLATE NOCASE AND id != :exceptId LIMIT 1") suspend fun nameTaken(name: String, exceptId: Long): Group?` and `@Query("SELECT * FROM group_members WHERE groupId = :groupId") suspend fun membersOf(groupId: Long): List<GroupMember>`. Keep existing methods unchanged.
2. `Groups.kt` (all public, suspend where they touch the DB, each multi-statement one in one transaction):
   - `createGroup(name: String, types: Set<ContentType> = emptySet(), sources: Set<String> = emptySet(), allChannels: Boolean = false, members: Collection<SubKey> = emptyList()): Long` (when `allChannels`, members are ignored and not stored) - name trimmed, blank or taken (case-insensitive) -> `IllegalArgumentException`; position = `nextPosition()`.
   - `updateGroup(group: Group, members: Collection<SubKey>)` - same name rules (excluding itself), saves name/types/sources/allChannels (keep its `position` from the DB row), replaces members (`clearMembers` + `addMembers`; when `group.allChannels`, just `clearMembers`).
   - `renameGroup(id: Long, name: String)`, `deleteGroup(id: Long)`.
   - `moveGroup(id: Long, toIndex: Int)` - remove from the ordered list, insert at `toIndex.coerceIn(0, size - 1)`, renumber all positions `0..n-1` and `update` them.
   - `setGroupsOf(key: SubKey, groupIds: Set<Long>)` - `clearGroupsOf` + `addMembers`.
   - `public fun alsoIn(key: SubKey, editingGroupId: Long?, groups: List<Group>, members: List<GroupMember>): List<String>` (pure) - names of the groups containing `key`, excluding `editingGroupId`, in `groups` order. The group editor shows these under each channel.
   - `public fun Library.groupsBySubscription(): Flow<Map<SubKey, List<Group>>>` - `combine(db.groups().observe(), db.groups().observeMembers())`, groups in position order per key.
3. `GroupsTest.kt`: create/rename with duplicate-name rejection; move to front/back renumbers positions; delete cascades members; `setGroupsOf` puts one channel in two groups (grill §2: no block); `alsoIn` excludes the edited group and keeps order; an `allChannels = true`, `types = {PODCAST}` group saves fine and stores no members even if some are passed (grill §1).
4. Commit per step.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest --tests 'io.gitlab.marcosfariasdev.tyba.core.library.GroupsTest'
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :core:jvmTest :core:compileAndroidMain
```

## Risks
- `mergeImport` (001.1) matches groups by exact name; imports could still create a name differing only in case. Acceptable; do not change `Merge.kt` (not owned here).
- Keep helpers `private`: sibling plans add files to the same package.
