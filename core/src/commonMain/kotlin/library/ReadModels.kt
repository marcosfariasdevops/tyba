package io.gitlab.marcosfariasdev.tyba.core.library

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** What the groups screens, the group editor and the feed filter all combine. */
public data class GroupedSubscriptions(
    val groups: List<Group>,
    val members: List<GroupMember>,
    val subscriptions: List<Subscription>,
    val extensions: List<InstalledExtension>,
)

public fun Library.groupedSubscriptions(): Flow<GroupedSubscriptions> =
    combine(db.groups().observe(), db.groups().observeMembers(), db.subscriptions().observe(), db.extensions().observeInstalled(), ::GroupedSubscriptions)

public fun Library.installedExtensions(): Flow<List<InstalledExtension>> = db.extensions().observeInstalled()
public fun Library.groups(): Flow<List<Group>> = db.groups().observe()
public fun Library.extensionRepos(): Flow<List<Repo>> = db.extensions().observeRepos()
public fun Library.grants(): Flow<List<Grant>> = db.extensions().observeGrants()
