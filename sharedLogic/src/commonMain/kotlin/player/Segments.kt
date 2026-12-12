package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.manifestOrNull
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.aniSkipSegments
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.sponsorBlockSegments
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.enumPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.pref
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

public enum class SegmentAction { SKIP, ASK, IGNORE }

public fun segmentSettingKey(c: SegmentCategory): String = "segments.${c.name.lowercase()}"

public fun segmentActionPref(c: SegmentCategory): Pref<SegmentAction> = enumPref(segmentSettingKey(c), PrefScope.SYNCED, SegmentAction.SKIP)

public fun Library.segmentActions(): Flow<Map<SegmentCategory, SegmentAction>> {
    val cats = SegmentCategory.entries
    return combine(cats.map { pref(segmentActionPref(it)) }) { values -> cats.zip(values).toMap() }
}

public fun segmentColorKey(c: SegmentCategory): String = "segments.${c.name.lowercase()}.color"

/** null: the category keeps its default colour. */
public fun segmentColorPref(c: SegmentCategory): Pref<Long?> = Pref(segmentColorKey(c), PrefScope.SYNCED, null, { checkNotNull(it) { "the colour is set" }.toString(16).padStart(8, '0').uppercase() }) { it.toLongOrNull(16) }

/** The colours the user picked, as ARGB; a category without one uses the UI's default. */
public fun Library.segmentColors(): Flow<Map<SegmentCategory, Long>> {
    val cats = SegmentCategory.entries
    return combine(cats.map { pref(segmentColorPref(it)) }) { values -> cats.zip(values).mapNotNull { (c, v) -> v?.let { c to it } }.toMap() }
}

/** Segments for [item] from SponsorBlock and AniSkip (each when on) and every installed extension that declares SEGMENTS and lists item.source in segmentSources.
 *  A failing provider contributes nothing. Result sorted by start, exact duplicates removed. */
public suspend fun Library.fetchSegments(item: PlayItem): List<Segment> = coroutineScope {
    val sponsorBlock = async { sponsorBlockSegments(item) }
    val aniSkip = async { aniSkipSegments(item) }
    extensionSegments(item) + sponsorBlock.await() + aniSkip.await()
}.filter { it.endSeconds > it.startSeconds }.distinct().sortedBy { it.startSeconds }

private suspend fun Library.extensionSegments(item: PlayItem): List<Segment> {
    val matching = db.extensions().observeInstalled().first().filter {
        val m = it.manifestOrNull()
        m != null && Capability.SEGMENTS in m.capabilities && item.source in m.segmentSources
    }
    return coroutineScope {
        matching.map { ext ->
            async {
                try {
                    withTimeoutOrNull(10_000) {
                        callSourceOrNull(ext.id) { it.segments(item.source, item.itemId, item.url) }
                    } ?: emptyList()
                } catch (e: CancellationException) {
                    throw e
                } catch (ignored: Exception) {
                    emptyList()
                }
            }
        }.awaitAll().flatten()
    }
}

public sealed interface SkipDecision {
    public data object None : SkipDecision
    public data class Skip(val segment: Segment, val toMillis: Long) : SkipDecision
    public data class Ask(val segment: Segment) : SkipDecision
}

/** The first segment containing [positionMillis] (start <= pos < end - 500 ms) that is not in [handled] and whose action is not IGNORE. */
public fun decideSkip(
    positionMillis: Long,
    segments: List<Segment>,
    actions: Map<SegmentCategory, SegmentAction>,
    handled: Set<Segment>,
): SkipDecision {
    val s = segments.sortedBy { it.startSeconds }.firstOrNull {
        it !in handled && positionMillis >= it.startSeconds * 1000 && positionMillis < it.endSeconds * 1000 - 500 &&
            (actions[it.category] ?: SegmentAction.SKIP) != SegmentAction.IGNORE
    } ?: return SkipDecision.None
    return if ((actions[s.category] ?: SegmentAction.SKIP) == SegmentAction.ASK) {
        SkipDecision.Ask(s)
    } else {
        SkipDecision.Skip(s, (s.endSeconds * 1000).toLong())
    }
}
