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
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelLabel
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.channelTargets
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.progress
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.NowPlaying
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entries_title_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entries_title_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entries_title_issue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entries_title_track
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_chapter_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_episode_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_issue_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_label_join
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_play_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_play_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_play_issue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_play_track
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.entry_track_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_page_progress
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_arc_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_arc_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_part_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_part_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_season_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_season_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_volume_n
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.section_volume_short
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_comments
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_empty_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_empty_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_empty_issue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_empty_track
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_likes
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unavailable
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_unavailable_reason
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_views
import io.gitlab.marcosfariasdev.tyba.sharedui.subscriptions.compactCount
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What a series calls its sections and entries (ADR 0019). */
internal data class Terms(val section: SectionTerm, val entry: EntryTerm) {
    companion object {
        // why: an EntryRef does not carry the series' labels, so rows made from one fall back to what the content type calls them
        fun of(type: ContentType): Terms = Terms(type.defaultSectionTerm(), type.defaultEntryTerm())
        fun of(series: Series): Terms = Terms(series.sectionTerm(), series.entryTerm())
    }
}

/** An entry number as a source shows it: 3.0 is "3", 12.5 stays "12.5". */
internal fun entryNumberText(n: Double): String = if (n % 1.0 == 0.0 && n >= Long.MIN_VALUE && n <= Long.MAX_VALUE) n.toLong().toString() else n.toString()

private fun SectionTerm.numbered(): StringResource = when (this) {
    SectionTerm.SEASON -> Res.string.section_season_n
    SectionTerm.VOLUME -> Res.string.section_volume_n
    SectionTerm.ARC -> Res.string.section_arc_n
    SectionTerm.PART -> Res.string.section_part_n
}

private fun SectionTerm.short(): StringResource = when (this) {
    SectionTerm.SEASON -> Res.string.section_season_short
    SectionTerm.VOLUME -> Res.string.section_volume_short
    SectionTerm.ARC -> Res.string.section_arc_short
    SectionTerm.PART -> Res.string.section_part_short
}

private fun EntryTerm.short(): StringResource = when (this) {
    EntryTerm.EPISODE -> Res.string.entry_episode_short
    EntryTerm.CHAPTER -> Res.string.entry_chapter_short
    EntryTerm.ISSUE -> Res.string.entry_issue_short
    EntryTerm.TRACK -> Res.string.entry_track_short
}

/** "Season 2" / "Volume 2": a section's name when the source gave none. */
@Composable
internal fun sectionName(term: SectionTerm, number: Int): String = stringResource(term.numbered(), number)

/** The title of the panel listing entries: Episodes, Chapters, Issues or Tracks. */
internal fun EntryTerm.titleRes(): StringResource = when (this) {
    EntryTerm.EPISODE -> Res.string.entries_title_episode
    EntryTerm.CHAPTER -> Res.string.entries_title_chapter
    EntryTerm.ISSUE -> Res.string.entries_title_issue
    EntryTerm.TRACK -> Res.string.entries_title_track
}

/** What a series page says when it has no entries yet. */
internal fun EntryTerm.emptyRes(): StringResource = when (this) {
    EntryTerm.EPISODE -> Res.string.series_empty_episode
    EntryTerm.CHAPTER -> Res.string.series_empty_chapter
    EntryTerm.ISSUE -> Res.string.series_empty_issue
    EntryTerm.TRACK -> Res.string.series_empty_track
}

/** The accessibility label for opening one entry of a list. */
internal fun EntryTerm.playRes(): StringResource = when (this) {
    EntryTerm.EPISODE -> Res.string.entry_play_episode
    EntryTerm.CHAPTER -> Res.string.entry_play_chapter
    EntryTerm.ISSUE -> Res.string.entry_play_issue
    EntryTerm.TRACK -> Res.string.entry_play_track
}

/** "S2 E5", "Vol. 2 Ch. 5", "E5" or "S2" by what the source gave and what the series calls its parts; null when it gave neither. */
@Composable
internal fun entryLabel(terms: Terms, section: Int?, number: Double?): String? {
    val s = section?.let { stringResource(terms.section.short(), it) }
    val e = number?.let { stringResource(terms.entry.short(), entryNumberText(it)) }
    return when {
        s != null && e != null -> stringResource(Res.string.entry_label_join, s, e)
        else -> s ?: e
    }
}

/** "Series title · S2 E5" for an entry of [ref]. */
@Composable
internal fun entryMeta(ref: EntryRef, terms: Terms): String = listOfNotNull(ref.seriesTitle, entryLabel(terms, ref.section, ref.number)).joinToString(" · ")

/** "Series title · S2 E5" for a playing entry, else null. */
@Composable
internal fun nowPlayingEntryLine(n: NowPlaying): String? = n.entryRef?.let { entryMeta(it, Terms.of(n.item.type)) }?.ifEmpty { null }

/** The line under an item's title: an entry names its series and place, anything else its creator(s). */
@Composable
internal fun creatorLine(item: PlayItem, copies: List<FeedItem> = emptyList()): String? = item.entry?.let { entryMeta(it, Terms.of(item.type)) } ?: item.channelTargets(copies).map { it.creator }.channelLabel().ifEmpty { null }

/** "p. 8/20" for a comic chapter read part way, from its history row (docs/reader.md); null for anything else. */
@Composable
internal fun pageProgress(e: HistoryEntry?): String? {
    val label = e?.progress?.pageLabel ?: return null
    return stringResource(Res.string.reader_page_progress, label.page, label.count)
}

/** The counts a source shows for an entry, as one line: "1.2K views · 34 likes · 12 comments"; null when it shows none (API 1.29.0). */
@Composable
internal fun entryStats(stats: ItemStats?): String? {
    if (stats == null) return null
    return listOfNotNull(
        stats.views?.let { stringResource(Res.string.series_views, compactCount(it)) },
        stats.likes?.let { stringResource(Res.string.series_likes, compactCount(it)) },
        stats.comments?.let { stringResource(Res.string.series_comments, compactCount(it)) },
    ).joinToString(" · ").ifEmpty { null }
}

/**
 * The line under an entry's title: why the source cannot open it, then the counts it shows (API 1.29.0). Null when it has neither.
 * The item stays listed; the app tells the reason when a tap is refused.
 */
@Composable
internal fun entryStatus(item: PlayItem): String? = listOfNotNull(
    item.unavailable?.let { reason ->
        if (reason.isBlank()) stringResource(Res.string.series_unavailable) else stringResource(Res.string.series_unavailable_reason, reason)
    },
    entryStats(item.stats),
).joinToString(" · ").ifEmpty { null }
