package io.gitlab.marcosfariasdev.tyba.sharedui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.isFilm
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionListHeading
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SideListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_lists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_media
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.fontGrowth
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import org.jetbrains.compose.resources.stringResource

private val mediaSections = LibrarySection.entries.filter { it == LibrarySection.WORKS || it == LibrarySection.TORRENTS || it == LibrarySection.TELEGRAM || it.family != null }

private val listSections = LibrarySection.entries.filter { it !in mediaSections && it != LibrarySection.TRACKING }

/** What Library's list calls this section: the types of media stand under one heading, so the one with every work is All. */
@Composable
private fun LibrarySection.name(): String = stringResource(if (this == LibrarySection.WORKS) CoreRes.string.feed_kind_all else label)

/**
 * What is kept outside the saved works: the items [kept] of each type, how many [torrents] were added and how many [channels] are chosen in Telegram; the last two are null where
 * this version has none. [suggestions] and [toLink] are how many works wait for an answer in those two lists.
 */
@Immutable
internal data class LibraryCounts(val kept: Map<FeedKind, Int> = emptyMap(), val torrents: Int? = null, val channels: Int? = null, val suggestions: Int = 0, val toLink: Int = 0, val untouched: Boolean = false) {
    val media: List<LibrarySection> get() = mediaSections.filter { (it != LibrarySection.TORRENTS || torrents != null) && (it != LibrarySection.TELEGRAM || channels != null) }

    /** How many of the saved works [rows] [section] holds, with what is kept of it; null for none, since an empty one says so on its page. A film counts among all the works alone, as no other page lists it. */
    fun of(section: LibrarySection, rows: List<TrackedWork>): Int? = when (section) {
        LibrarySection.TORRENTS -> torrents ?: 0
        LibrarySection.TELEGRAM -> channels ?: 0
        else -> rows.count { section.family == null || (it.family == section.family && !it.isFilm) } + (kept[section.family] ?: 0)
    }.takeIf { it > 0 }
}

/**
 * Library's sections beside the open one (docs/library.md): the types of media with how many each has ([counts], and the saved works [rows]), then the lists, among them My lists
 * with how many the user made ([lists]). [selected] is the open section.
 */
@Composable
internal fun LibrarySideList(rows: List<TrackedWork>, counts: LibraryCounts, lists: Int, selected: LibrarySection, padding: PaddingValues, onSelect: (LibrarySection) -> Unit) {
    // why: the works in progress are a part of all of them, and have no row of their own
    val open = if (selected == LibrarySection.TRACKING) LibrarySection.WORKS else selected
    LibraryColumn(padding, selectable = true) {
        SectionListHeading(stringResource(Res.string.library_media))
        SectionGroup(SectionTone.PRIMARY) { counts.media.forEach { s -> SectionItem(s.name(), s.icon, s == open, { onSelect(s) }, count = counts.of(s, rows)) } }
        Lists(counts, lists, open, onSelect)
    }
}

/**
 * Library on a window with room for one pane (docs/library.md): the types of media as tiles with the same counts, what to continue ([continueRow]) and the lists, among them the [lists]
 * the user made. No section is open beside it, so none is marked.
 */
@Composable
internal fun LibraryHome(rows: List<TrackedWork>, counts: LibraryCounts, lists: Int, onSelect: (LibrarySection) -> Unit, firstRun: Boolean, continueRow: @Composable () -> Unit) {
    val margin = LocalGridMargin.current
    LibraryColumn(PaddingValues(vertical = Spacing.xs), selectable = false) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            val columns = (maxWidth / (TileMin * fontGrowth())).toInt().coerceIn(1, 4)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                counts.media.chunked(columns).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        line.forEach { s -> SectionTile(s.name(), s.icon, { onSelect(s) }, Modifier.weight(1f).testTag("library-tile-${s.name}"), counts.of(s, rows)) }
                        repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        if (firstRun) LibraryFirstRunCard(Modifier.padding(start = margin, end = margin, top = Spacing.md))
        Box(Modifier.fillMaxWidth().padding(start = margin, end = margin, top = Spacing.md)) { continueRow() }
        Column(Modifier.padding(horizontal = margin)) { Lists(counts, lists, null, onSelect) }
    }
}

/** The narrowest a tile gets: its icon, the longest name of a type and a count. */
private val TileMin = 150.dp

@Composable
private fun LibraryColumn(padding: PaddingValues, selectable: Boolean, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        val column = Modifier.fillMaxSize().verticalScroll(scroll).padding(padding)
        Column(if (selectable) column.selectableGroup() else column, content = content)
        SideListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/**
 * The lists under the types of media, Suggestions and To link with how many wait in [counts] and My lists with how many the user [made]; [open] is the section beside them, null
 * where the list has the window to itself. To link stands there only while a work waits, or while it is open.
 */
@Composable
private fun Lists(counts: LibraryCounts, made: Int, open: LibrarySection?, onSelect: (LibrarySection) -> Unit) {
    SectionListHeading(stringResource(Res.string.library_lists), Modifier.padding(top = Spacing.lg))
    SectionGroup(SectionTone.TERTIARY) {
        listSections.filter { it != LibrarySection.TO_LINK || counts.toLink > 0 || open == it }.forEach { s ->
            // why: of the lists only these two wait for an answer, so only their counts are badges
            val asks = s == LibrarySection.SUGGESTIONS || s == LibrarySection.TO_LINK
            val count = when (s) {
                LibrarySection.SUGGESTIONS -> counts.suggestions
                LibrarySection.TO_LINK -> counts.toLink
                LibrarySection.LISTS -> made
                else -> 0
            }.takeIf { it > 0 }
            val tagged = when (s) {
                LibrarySection.SUGGESTIONS -> Modifier.testTag("library-suggestions")
                LibrarySection.TO_LINK -> Modifier.testTag("library-to-link")
                else -> Modifier
            }
            if (open == null) {
                SectionButton(s.name(), s.icon, { onSelect(s) }, count = count, badge = asks, modifier = tagged)
            } else {
                SectionItem(s.name(), s.icon, s == open, { onSelect(s) }, count = count, modifier = tagged)
            }
        }
    }
}
