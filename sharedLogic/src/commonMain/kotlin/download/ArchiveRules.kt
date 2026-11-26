package io.gitlab.marcosfariasdev.tyba.sharedlogic.download

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PrefScope
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.archivable
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.prefValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

public enum class ArchiveAction { ARCHIVE, NEVER, AUDIO_ONLY, MAX_QUALITY }

/** Stops of the length slider, in seconds; null = any length. */
public val ARCHIVE_LENGTH_STOPS: List<Long?> = listOf(null, 15 * 60L, 30 * 60L, 60 * 60L, 2 * 60 * 60L)
public val ARCHIVE_HEIGHTS: List<Int> = listOf(360, 480, 720, 1080)

/** One archive rule (ADR 0036): unset conditions match anything; [maxHeight] is read only for [ArchiveAction.MAX_QUALITY]. */
@Serializable
public data class ArchiveRule(
    val source: String? = null,
    val type: ContentType? = null,
    val longerThanSeconds: Long? = null,
    val action: ArchiveAction = ArchiveAction.NEVER,
    val maxHeight: Int? = null,
) {
    public fun matches(item: PlayItem): Boolean =
        (source == null || source == item.source) &&
            (type == null || type == item.type) &&
            (longerThanSeconds == null || (item.durationSeconds ?: return false) > longerThanSeconds)
}

/** What the first matching rule makes of an archive request; null = do not archive. */
public data class ArchivePlan(val height: Int?, val audioOnly: Boolean)

public fun List<ArchiveRule>.plan(item: PlayItem, height: Int?, audioOnly: Boolean): ArchivePlan? {
    val rule = firstOrNull { it.matches(item) } ?: return ArchivePlan(height, audioOnly)
    return when (rule.action) {
        ArchiveAction.ARCHIVE -> ArchivePlan(height, audioOnly)
        ArchiveAction.NEVER -> null
        ArchiveAction.AUDIO_ONLY -> ArchivePlan(height, true)
        ArchiveAction.MAX_QUALITY -> ArchivePlan(rule.maxHeight?.let { cap -> minOf(height ?: cap, cap) } ?: height, audioOnly)
    }
}

private val rulesCodec = ListSerializer(ArchiveRule.serializer())

/** In order: the first match wins. */
public val ArchiveRulesPref: Pref<List<ArchiveRule>> = Pref(
    "downloads.archiveRules",
    PrefScope.SYNCED,
    emptyList(),
    { Json.encodeToString(rulesCodec, it) },
) { runCatching { Json.decodeFromString(rulesCodec, it) }.getOrNull() }

internal suspend fun Library.archivePlan(item: PlayItem, height: Int?, audioOnly: Boolean): ArchivePlan? =
    if (!item.type.archivable || item.kind == ItemKind.SERIES) null else prefValue(ArchiveRulesPref).plan(item, height, audioOnly)
