package io.gitlab.marcosfariasdev.tyba.sharedlogic.work

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.Subscription
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.UpdateEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.feedShares
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localDateOf
import kotlinx.datetime.TimeZone

/** One work on a source: the series id an entry names (docs/library.md). Items without an entry are works of their own. */
public data class WorkKey(val source: String, val seriesId: String) {
    public companion object {
        public fun of(source: String, entry: EntryRef?): WorkKey? = entry?.let { WorkKey(source, it.seriesId) }
    }
}

/** How many items the feed receives a day, bucketed for the grouping window (#738). */
public enum class FeedFlow { LOW, MEDIUM, HIGH }

/** Which unseen entries of one work collapse into one card. */
public enum class WorkWindow {
    /** Every unseen entry of the work. */
    ALL,

    /** Entries published on the same local calendar day. */
    DAY,

    /** Entries seen in the same refresh round. */
    ROUND,
}

/**
 * One position of a list after grouping: a single item, or two or more entries of one work in the current window.
 * [entries] are newest first, as the caller passed them, and the bucket sits where its newest entry was.
 */
public sealed interface WorkBucket<out T> {
    public val entries: List<T>

    public data class Single<T>(val item: T) : WorkBucket<T> {
        override val entries: List<T> get() = listOf(item)
    }

    public data class Group<T>(val key: WorkKey, override val entries: List<T>) : WorkBucket<T>
}

public fun FeedItem.workKey(): WorkKey? = WorkKey.of(source, entry)

public fun UpdateEntry.workKey(): WorkKey? = WorkKey.of(source, entry)

public fun HistoryEntry.workKey(): WorkKey? = WorkKey.of(source, entry)

// why: below five items a day a work's unseen entries are rare enough to read together; from twenty a day a refresh brings several works, so only what arrived in one window stays together
internal const val FEED_FLOW_LOW_MAX_ITEMS_PER_DAY: Double = 5.0
internal const val FEED_FLOW_HIGH_MIN_ITEMS_PER_DAY: Double = 20.0

/** The feed's expected items a day, summed over [subscriptions] from each stored upload gap ([feedShares]). */
public fun feedFlow(subscriptions: List<Subscription>): FeedFlow {
    val perDay = feedShares(subscriptions).values.sumOf { it.itemsPerDay }
    return when {
        perDay < FEED_FLOW_LOW_MAX_ITEMS_PER_DAY -> FeedFlow.LOW
        perDay >= FEED_FLOW_HIGH_MIN_ITEMS_PER_DAY -> FeedFlow.HIGH
        else -> FeedFlow.MEDIUM
    }
}

/** The grouping window [flow] calls for. */
public fun windowFor(flow: FeedFlow): WorkWindow = when (flow) {
    FeedFlow.LOW -> WorkWindow.ALL
    FeedFlow.MEDIUM -> WorkWindow.DAY
    FeedFlow.HIGH -> WorkWindow.ROUND
}

/**
 * Groups [items] (newest first) by their work in [flow]'s window (docs/library.md):
 * low flow keeps every unseen entry of one work, medium flow one group a local day, high flow one group a refresh round.
 * Items without a [WorkKey] and buckets with one entry stay [WorkBucket.Single]; groups sit at their newest entry's position.
 */
public fun <T> groupWorks(
    items: List<T>,
    flow: FeedFlow,
    zone: TimeZone,
    keyOf: (T) -> WorkKey?,
    publishedAt: (T) -> Long?,
    roundAt: (T) -> Long,
): List<WorkBucket<T>> {
    val window = windowFor(flow)
    val slots = ArrayList<Slot<T>>()
    val groups = HashMap<GroupKey, MutableList<T>>()
    for (item in items) {
        val key = keyOf(item)
        if (key == null) {
            slots += Slot.Single(item)
            continue
        }
        val bucket: Any? = when (window) {
            WorkWindow.ALL -> null
            WorkWindow.DAY -> localDateOf(publishedAt(item) ?: roundAt(item), zone)
            WorkWindow.ROUND -> roundAt(item)
        }
        val groupKey = GroupKey(key, bucket)
        val entries = groups.getOrPut(groupKey) {
            val list = mutableListOf<T>()
            slots += Slot.GroupSlot(key, list)
            list
        }
        entries += item
    }
    return slots.map { slot ->
        when (slot) {
            is Slot.Single -> WorkBucket.Single(slot.item)

            is Slot.GroupSlot -> if (slot.entries.size == 1) {
                WorkBucket.Single(slot.entries.single())
            } else {
                WorkBucket.Group(slot.key, slot.entries.toList())
            }
        }
    }
}

private data class GroupKey(val key: WorkKey, val bucket: Any?)

private sealed interface Slot<T> {
    class Single<T>(val item: T) : Slot<T>
    class GroupSlot<T>(val key: WorkKey, val entries: MutableList<T>) : Slot<T>
}
