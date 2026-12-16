package io.gitlab.marcosfariasdev.tyba.sharedlogic.player

import io.gitlab.marcosfariasdev.tyba.extensionapi.Segment
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.settings.enumPref
import kotlinx.coroutines.flow.first

public enum class SegmentAction { SKIP, ASK, IGNORE }

public fun segmentSettingKey(c: SegmentCategory): String = "segments.${c.name.lowercase()}"

public fun segmentActionPref(c: SegmentCategory): Pref<SegmentAction> = enumPref(segmentSettingKey(c), PrefScope.SYNCED, SegmentAction.SKIP)

public fun segmentColorKey(c: SegmentCategory): String = "segments.${c.name.lowercase()}.color"

/** null: the category keeps its default colour. */
public fun segmentColorPref(c: SegmentCategory): Pref<Long?> = Pref(segmentColorKey(c), PrefScope.SYNCED, null, { checkNotNull(it) { "the colour is set" }.toString(16).padStart(8, '0').uppercase() }) { it.toLongOrNull(16) }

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
