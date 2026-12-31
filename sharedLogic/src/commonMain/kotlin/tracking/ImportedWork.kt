package io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking

import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.ExternalId
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.PendingProgress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackStatus
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackerRecord
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.readable
import kotlin.math.roundToLong

/**
 * What another app's file says of a work, before or after a source here has it. [ids]: its ids in other catalogues, by scheme. The key of
 * [marks] and [records] is not read: [saveImported] writes them under the series it is given.
 */
internal data class ImportedWork(
    val type: ContentType,
    val title: String,
    val url: String,
    val poster: String?,
    val status: TrackStatus,
    val score: Int?,
    val tags: List<String>,
    val startedOn: String?,
    val finishedOn: String?,
    val addedAtMillis: Long,
    val total: Int? = null,
    val repeats: Int = 0,
    val notes: String = "",
    /** The entries finished, for a file that only counts them; one with [marks] is counted by those. */
    val progress: Int = 0,
    val marks: List<PendingProgress> = emptyList(),
    val ids: Map<String, String> = emptyMap(),
    val records: List<TrackerRecord> = emptyList(),
)

/** What [saveImported] wrote: the [row], the one it took the place of, and what is new beside it; [oldIds] had the places of some of the [ids]. */
internal class SavedImport(val row: TrackedWork, val old: TrackedWork?, val marks: List<PendingProgress>, val ids: List<ExternalId>, val oldIds: List<ExternalId>, val oldRecords: List<TrackerRecord>, val records: List<TrackerRecord>)

// why: Mihon keeps a chapter number as a Float, whose 10.1 is not the 10.1 of a source
private const val NUMBER_STEPS = 10_000

internal fun numberKey(number: Double?): Long? = number?.takeIf { it.isFinite() }?.let { (it * NUMBER_STEPS).roundToLong() }

/** The sections in which the marks finish an entry, by the key of its number. */
internal fun List<PendingProgress>.finishedPlaces(): Map<Long, List<Int?>> = filter { it.finished }.mapNotNull { mark -> numberKey(mark.number)?.let { it to mark.section } }.groupBy({ it.first }, { it.second })

/** The marks whose entry is not one of [finished] ([finishedPlaces]). A mark with no number always stays, since only its link names its entry. */
internal fun List<PendingProgress>.notAmong(finished: Map<Long, List<Int?>>, readable: Boolean): List<PendingProgress> = filter { mark ->
    numberKey(mark.number)?.let(finished::get).orEmpty().none { section ->
        // why: as matchPending: an episode with no season is of the first, and chapters count on through the volumes, so one with no volume is the one of its number
        if (readable) section == null || mark.section == null || section == mark.section else (section ?: 1) == (mark.section ?: 1)
    }
}

// why: no chapter has such a link, so the mark finds its chapter by number only

/** The key of a mark that knows only the [number] of its entry, counted from 1. */
internal fun placeLink(number: Int): String = "place|$number"
