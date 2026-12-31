package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Immutable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.ArtworkRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.artwork.KeptImage
import io.gitlab.marcosfariasdev.tyba.sharedlogic.subscriptions.SubscriptionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The artwork one work can draw: its custom cover (device only) and its series poster, keyed by source and series id.
 * A group card shows the custom cover first ([covers]), then the poster ([posters]), then the newest entry's thumbnail.
 */
@Immutable
class WorkArt(
    val posters: Map<Pair<String, String>, String?> = emptyMap(),
    val covers: Map<Pair<String, String>, KeptImage> = emptyMap(),
) {
    fun poster(source: String, seriesId: String): String? = posters[source to seriesId]

    fun cover(source: String, seriesId: String): KeptImage? = covers[source to seriesId]

    companion object {
        val EMPTY: WorkArt = WorkArt()
    }
}

/** Reads the works' posters from subscriptions and custom covers from [ArtworkRepository] (docs/library.md). */
class WorkArtUseCase(
    private val subscriptions: SubscriptionRepository,
    private val artwork: ArtworkRepository,
) {
    fun observe(): Flow<WorkArt> = combine(subscriptions.all(), artwork.customCovers()) { subs, covers ->
        WorkArt(subs.associate { (it.source to it.creatorId) to it.avatar }, covers)
    }
}
