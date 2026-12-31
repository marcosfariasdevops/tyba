package io.gitlab.marcosfariasdev.tyba.sharedlogic.feed

import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.SubKey
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TybaDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

internal class RoomFeedShares(
    private val db: TybaDatabase,
    // why: a round rewrites every upload gap when it ends, so the shares wait for it instead of reading one mid-round
    private val refreshState: RefreshState,
) : FeedShares {
    override fun shares(): Flow<Map<SubKey, FeedShare>> = combine(
        db.subscriptions().observe(),
        refreshState.updates.map { it.running }.distinctUntilChanged(),
    ) { subs, running -> subs to running }
        .filter { (_, running) -> !running }
        .map { (subs, _) -> feedShares(subs) }
        .distinctUntilChanged()
}
