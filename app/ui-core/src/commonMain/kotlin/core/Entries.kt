package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryRef
import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.ItemStats
import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.Series
import io.gitlab.marcosfariasdev.tyba.extensionapi.defaultEntryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.defaultSectionTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.entryTerm
import io.gitlab.marcosfariasdev.tyba.extensionapi.sectionTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.FeedItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.HistoryEntry
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Measure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.measure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.unreadFormatOf
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_row_percent
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_count_chapter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_count_episode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_count_issue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_count_track
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_title_chapter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_title_episode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_title_issue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entries_title_track
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_chapter_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_episode_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_issue_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_label_join
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_page_progress
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_play_chapter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_play_episode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_play_issue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_play_track
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_track_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_page_n
import io.gitlab.marcosfariasdev.tyba.uicore.resources.reader_page_progress
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_arc_n
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_arc_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_part_n
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_part_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_season_n
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_season_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_volume_n
import io.gitlab.marcosfariasdev.tyba.uicore.resources.section_volume_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_comments
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_empty_chapter
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_empty_episode
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_empty_issue
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_empty_track
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_likes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable_format
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_unavailable_reason
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_views
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What a series calls its sections and entries (ADR 0019). */
data class Terms(val section: SectionTerm, val entry: EntryTerm) {
    companion object {
        // why: an EntryRef does not carry the series' labels, so rows made from one fall back to what the content type calls them
        fun of(type: ContentType): Terms = Terms(type.defaultSectionTerm(), type.defaultEntryTerm())
        fun of(series: Series): Terms = Terms(series.sectionTerm(), series.entryTerm())
    }
}

/** An entry number as a source shows it: 3.0 is "3", 12.5 stays "12.5". */
fun entryNumberText(n: Double): String = if (n % 1.0 == 0.0 && n >= Long.MIN_VALUE && n <= Long.MAX_VALUE) n.toLong().toString() else n.toString()

/** Entry numbers joined into ranges: "1–5, 8"; unknown numbers are left out. */
public fun entryRanges(numbers: List<Double?>): String {
    val sorted = numbers.filterNotNull().distinct().sorted()
    if (sorted.isEmpty()) return ""
    val ranges = mutableListOf<Pair<Double, Double>>()
    var start = sorted.first()
    var end = start
    for (n in sorted.drop(1)) {
        if (n - end <= 1.0) {
            end = n
        } else {
            ranges += start to end
            start = n
            end = n
        }
    }
    ranges += start to end
    return ranges.joinToString(", ") { (a, b) -> if (a == b) entryNumberText(a) else "${entryNumberText(a)}–${entryNumberText(b)}" }
}

/** The entry numbers in the series' own term: "Ch. 1–5, 8"; empty without numbers. */
@Composable
public fun entryRangesText(terms: Terms, numbers: List<Double?>): String {
    val text = entryRanges(numbers)
    return if (text.isEmpty()) "" else stringResource(terms.entry.short(), text)
}

/** How many entries the work has, in its own term: "3 chapters", "2 episodes". */
@Composable
public fun entryCountText(term: EntryTerm, count: Int): String = when (term) {
    EntryTerm.EPISODE -> pluralStringResource(CoreRes.plurals.entries_count_episode, count, count)
    EntryTerm.CHAPTER -> pluralStringResource(CoreRes.plurals.entries_count_chapter, count, count)
    EntryTerm.ISSUE -> pluralStringResource(CoreRes.plurals.entries_count_issue, count, count)
    EntryTerm.TRACK -> pluralStringResource(CoreRes.plurals.entries_count_track, count, count)
}

/** Entry [numbers] that are text already ("1–10"), in the series' own term: "Ch. 1–10". */
@Composable
fun entryNumbers(terms: Terms, numbers: String): String = stringResource(terms.entry.short(), numbers)

private fun SectionTerm.numbered(): StringResource = when (this) {
    SectionTerm.SEASON -> CoreRes.string.section_season_n
    SectionTerm.VOLUME -> CoreRes.string.section_volume_n
    SectionTerm.ARC -> CoreRes.string.section_arc_n
    SectionTerm.PART -> CoreRes.string.section_part_n
}

private fun SectionTerm.short(): StringResource = when (this) {
    SectionTerm.SEASON -> CoreRes.string.section_season_short
    SectionTerm.VOLUME -> CoreRes.string.section_volume_short
    SectionTerm.ARC -> CoreRes.string.section_arc_short
    SectionTerm.PART -> CoreRes.string.section_part_short
}

private fun EntryTerm.short(): StringResource = when (this) {
    EntryTerm.EPISODE -> CoreRes.string.entry_episode_short
    EntryTerm.CHAPTER -> CoreRes.string.entry_chapter_short
    EntryTerm.ISSUE -> CoreRes.string.entry_issue_short
    EntryTerm.TRACK -> CoreRes.string.entry_track_short
}

/** "Season 2" / "Volume 2": a section's name when the source gave none. */
@Composable
fun sectionName(term: SectionTerm, number: Int): String = stringResource(term.numbered(), number)

/** The title of the panel listing entries: Episodes, Chapters, Issues or Tracks. */
fun EntryTerm.titleRes(): StringResource = when (this) {
    EntryTerm.EPISODE -> CoreRes.string.entries_title_episode
    EntryTerm.CHAPTER -> CoreRes.string.entries_title_chapter
    EntryTerm.ISSUE -> CoreRes.string.entries_title_issue
    EntryTerm.TRACK -> CoreRes.string.entries_title_track
}

/** What a series page says when it has no entries yet. */
fun EntryTerm.emptyRes(): StringResource = when (this) {
    EntryTerm.EPISODE -> CoreRes.string.series_empty_episode
    EntryTerm.CHAPTER -> CoreRes.string.series_empty_chapter
    EntryTerm.ISSUE -> CoreRes.string.series_empty_issue
    EntryTerm.TRACK -> CoreRes.string.series_empty_track
}

/** The accessibility label for opening one entry of a list. */
fun EntryTerm.playRes(): StringResource = when (this) {
    EntryTerm.EPISODE -> CoreRes.string.entry_play_episode
    EntryTerm.CHAPTER -> CoreRes.string.entry_play_chapter
    EntryTerm.ISSUE -> CoreRes.string.entry_play_issue
    EntryTerm.TRACK -> CoreRes.string.entry_play_track
}

/** "S2 E5", "Vol. 2 Ch. 5", "E5" or "S2" by what the source gave and what the series calls its parts; null when it gave neither. */
@Composable
fun entryLabel(terms: Terms, section: Int?, number: Double?): String? {
    val s = section?.let { stringResource(terms.section.short(), it) }
    val e = number?.let { stringResource(terms.entry.short(), entryNumberText(it)) }
    return when {
        s != null && e != null -> stringResource(CoreRes.string.entry_label_join, s, e)
        else -> s ?: e
    }
}

/** "Series title · S2 E5" for an entry of [ref]. */
@Composable
fun entryMeta(ref: EntryRef, terms: Terms): String = listOfNotNull(ref.seriesTitle, entryLabel(terms, ref.section, ref.number)).joinToString(" · ")

/** The line under an item's title: an entry names its series and place, anything else its creator(s). */
@Composable
fun creatorLine(item: PlayItem, copies: List<FeedItem> = emptyList()): String? = item.entry?.let { entryMeta(it, Terms.of(item.type)) } ?: item.channelTargets(copies).map { it.creator }.channelLabel().ifEmpty { null }

/** "p. 8/20" for a comic chapter read part way, from its history row (docs/reader.md); null for anything else. */
@Composable
fun pageProgress(e: HistoryEntry?): String? {
    val label = e?.progress?.pageLabel ?: return null
    return stringResource(CoreRes.string.reader_page_progress, label.page, label.count)
}

/** "12:30": where a timed entry stopped, without its length, for a row whose thumbnail shows it. */
fun timePosition(e: HistoryEntry?): String? = e?.progress?.resumeMillis?.takeIf { it > 0 }?.let { duration(it / 1000) }

/**
 * How far entry [e] of a list is read or watched: "Page 7 of 24", "42%" or "11 min left", with the length its source gives ([lengthSeconds]) while
 * history knows none. Null for one not begun or finished.
 */
@Composable
fun entryPlace(e: HistoryEntry?, lengthSeconds: Long? = null): String? {
    val progress = e?.progress?.takeUnless { it.finished } ?: return null
    progress.pageLabel?.let { return stringResource(CoreRes.string.entry_page_progress, it.page, it.count) }
    progress.percent?.let { return if (it > 0) stringResource(CoreRes.string.book_row_percent, it) else null }
    return when (e.type.measure) {
        Measure.TEXT -> null
        Measure.PAGES -> stringResource(CoreRes.string.reader_page_n, progress.resumePage + 1)
        Measure.TIME -> timeLeft(e, lengthSeconds)
    }
}

/** "25 min left": what is still to go of an entry begun, or where it is while its length is not known; null for one not begun, and for one that is not measured in time. */
@Composable
fun timeLeft(seen: HistoryEntry?, lengthSeconds: Long? = null): String? {
    // why: a position under a second reads as 0:00, an entry opened and not begun
    if (seen == null || seen.type.measure != Measure.TIME || seen.positionMillis < 1000) return null
    val length = seen.durationMillis?.takeIf { it > 0 } ?: lengthSeconds?.takeIf { it > 0 }?.let { it * 1000 } ?: return duration(seen.positionMillis / 1000)
    return timeLeftText(length - seen.positionMillis)
}

/** Where the entry a page continues with goes on, as its button says it, from its history row: "42%", "12:30". Null where it starts over, and for a comic, whose row says the page. */
@Composable
fun resumePosition(e: HistoryEntry?): String? = e?.progress?.percent?.let { stringResource(CoreRes.string.book_row_percent, it) } ?: timePosition(e)

/** The counts a source shows for an entry, as one line: "1.2K views · 34 likes · 12 comments"; null when it shows none (API 1.29.0). */
@Composable
fun entryStats(stats: ItemStats?): String? {
    if (stats == null) return null
    return listOfNotNull(
        stats.views?.let { stringResource(CoreRes.string.series_views, compactCount(it)) },
        stats.likes?.let { stringResource(CoreRes.string.series_likes, compactCount(it)) },
        stats.comments?.let { stringResource(CoreRes.string.series_comments, compactCount(it)) },
    ).joinToString(" · ").ifEmpty { null }
}

/** What the app says of an item its source lists and cannot open, for the [reason] it holds, and what that is about. */
fun unavailableWords(reason: String): Pair<StringResource, String> {
    val format = unreadFormatOf(reason)
    return when {
        format != null -> CoreRes.string.series_unavailable_format to format
        reason.isBlank() -> CoreRes.string.series_unavailable to ""
        else -> CoreRes.string.series_unavailable_reason to reason
    }
}

/**
 * The line under an entry's title: why the source cannot open it, then the counts it shows (API 1.29.0). Null when it has neither.
 * The item stays listed; the app tells the reason when a tap is refused.
 */
@Composable
fun entryStatus(item: PlayItem): String? = listOfNotNull(
    item.unavailable?.let { unavailableWords(it).let { (words, about) -> stringResource(words, about) } },
    entryStats(item.stats),
).joinToString(" · ").ifEmpty { null }
