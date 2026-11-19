package io.gitlab.marcosfariasdev.tyba.core.player

import io.gitlab.marcosfariasdev.tyba.core.extension.callSourceOrNull
import io.gitlab.marcosfariasdev.tyba.core.extension.parsedManifest
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.Setting
import io.gitlab.marcosfariasdev.tyba.extensionapi.Capability
import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.core.integrations.sponsorBlockSegments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

public enum class SegmentAction { SKIP, ASK, IGNORE }

public fun segmentSettingKey(c: SegmentCategory): String = "segments.${c.name.lowercase()}"

public fun Library.segmentActions(): Flow<Map<SegmentCategory, SegmentAction>> {
    val cats = SegmentCategory.entries
    return combine(cats.map { db.settings().observe(segmentSettingKey(it)) }) { values ->
        cats.indices.associate { i ->
            cats[i] to (values[i]?.let { v -> SegmentAction.entries.firstOrNull { it.name == v } } ?: SegmentAction.SKIP)
        }
    }
}

public suspend fun Library.setSegmentAction(c: SegmentCategory, a: SegmentAction) {
    db.settings().put(Setting(segmentSettingKey(c), a.name))
}

public fun segmentColorKey(c: SegmentCategory): String = "segments.${c.name.lowercase()}.color"

/** The colours the user picked, as ARGB; a category without one uses the UI's default. */
public fun Library.segmentColors(): Flow<Map<SegmentCategory, Long>> {
    val cats = SegmentCategory.entries
    return combine(cats.map { db.settings().observe(segmentColorKey(it)) }) { values ->
        cats.indices.mapNotNull { i -> values[i]?.toLongOrNull(16)?.let { cats[i] to it } }.toMap()
    }
}

/** [argb] null resets the category to its default colour. */
public suspend fun Library.setSegmentColor(c: SegmentCategory, argb: Long?) {
    if (argb == null) db.settings().delete(segmentColorKey(c))
    else db.settings().put(Setting(segmentColorKey(c), argb.toString(16).padStart(8, '0').uppercase()))
}

/** Segments for [item] from SponsorBlock (when on) and every installed extension that declares SEGMENTS and lists item.source in segmentSources.
 *  A failing provider contributes nothing. Result sorted by start, exact duplicates removed. */
public suspend fun Library.fetchSegments(item: PlayItem): List<Segment> = coroutineScope {
    val sponsorBlock = async { sponsorBlockSegments(item) }
    extensionSegments(item) + sponsorBlock.await()
}.filter { it.endSeconds > it.startSeconds }.distinct().sortedBy { it.startSeconds }

private suspend fun Library.extensionSegments(item: PlayItem): List<Segment> =
    db.extensions().observeInstalled().first().filter {
        val m = it.parsedManifest()
        Capability.SEGMENTS in m.capabilities && item.source in m.segmentSources
    }.flatMap { ext ->
        try {
            withTimeoutOrNull(10_000) {
                callSourceOrNull(ext.id) { it.segments(item.source, item.itemId, item.url) }
            } ?: emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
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
    return if ((actions[s.category] ?: SegmentAction.SKIP) == SegmentAction.ASK) SkipDecision.Ask(s)
    else SkipDecision.Skip(s, (s.endSeconds * 1000).toLong())
}
