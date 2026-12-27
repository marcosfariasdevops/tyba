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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.TrackedWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.tagList
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.family
import io.gitlab.marcosfariasdev.tyba.sharedlogic.tracking.trackTags
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LibrarySection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ListScrollbar
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalGridMargin
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionItem
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionListHeading
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionTone
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_lists
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.library_media
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_tags
import io.gitlab.marcosfariasdev.tyba.sharedui.tracking.fontGrowth
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_all
import org.jetbrains.compose.resources.stringResource

private val mediaSections = LibrarySection.entries.filter { it == LibrarySection.WORKS || it == LibrarySection.TORRENTS || it == LibrarySection.TELEGRAM || it.family != null }

private val listSections = LibrarySection.entries.filter { it !in mediaSections && it != LibrarySection.TRACKING }

/** What Library's list calls this section: the types of media stand under one heading, so the one with every work is All. */
@Composable
private fun LibrarySection.name(): String = stringResource(if (this == LibrarySection.WORKS) CoreRes.string.feed_kind_all else label)

/** What is kept outside the saved works: the items [kept] of each type, how many [torrents] were added and how many [channels] are chosen in Telegram; the last two are null where this version has none. */
@Immutable
internal data class LibraryCounts(val kept: Map<FeedKind, Int> = emptyMap(), val torrents: Int? = null, val channels: Int? = null, val suggestions: Int = 0) {
    val media: List<LibrarySection> get() = mediaSections.filter { (it != LibrarySection.TORRENTS || torrents != null) && (it != LibrarySection.TELEGRAM || channels != null) }

    /** How many of the saved works [rows] [section] holds, with what is kept of it; null for none, since an empty one says so on its page. */
    fun of(section: LibrarySection, rows: List<TrackedWork>): Int? = when (section) {
        LibrarySection.TORRENTS -> torrents ?: 0
        LibrarySection.TELEGRAM -> channels ?: 0
        else -> rows.count { section.family == null || it.family == section.family } + (kept[section.family] ?: 0)
    }.takeIf { it > 0 }
}

/**
 * Library's sections beside the open one (docs/library.md): the types of media with how many each has ([counts], and the saved works [rows]), the lists, then the user's tags
 * (docs/backup.md). [selected] is the open section, and [tag] the tag whose list is open.
 */
@Composable
internal fun LibrarySideList(rows: List<TrackedWork>, counts: LibraryCounts, selected: LibrarySection, tag: String?, padding: PaddingValues, onSelect: (LibrarySection) -> Unit, onTag: (String) -> Unit) {
    // why: the works in progress are a part of all of them, and have no row of their own
    val open = if (selected == LibrarySection.TRACKING && tag == null) LibrarySection.WORKS else selected
    LibraryColumn(padding, selectable = true) {
        SectionListHeading(stringResource(Res.string.library_media))
        SectionGroup(SectionTone.PRIMARY) { counts.media.forEach { s -> SectionItem(s.name(), s.icon, s == open, { onSelect(s) }, count = counts.of(s, rows)) } }
        ListsAndTags(rows, counts, open, tag, onSelect, onTag)
    }
}

/**
 * Library on a window with room for one pane (docs/library.md): the types of media as tiles with the same counts, what to continue ([continueRow]), the lists and the tags. No section
 * is open beside it, so none is marked.
 */
@Composable
internal fun LibraryHome(rows: List<TrackedWork>, counts: LibraryCounts, onSelect: (LibrarySection) -> Unit, onTag: (String) -> Unit, continueRow: @Composable () -> Unit) {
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
        Box(Modifier.fillMaxWidth().padding(start = margin, end = margin, top = Spacing.md)) { continueRow() }
        Column(Modifier.padding(horizontal = margin)) { ListsAndTags(rows, counts, null, null, onSelect, onTag) }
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
        ListScrollbar(scroll, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
    }
}

/** The lists and the user's tags, under the types of media; [open] is the section beside them, null where the list has the window to itself. */
@Composable
private fun ListsAndTags(rows: List<TrackedWork>, counts: LibraryCounts, open: LibrarySection?, tag: String?, onSelect: (LibrarySection) -> Unit, onTag: (String) -> Unit) {
    SectionListHeading(stringResource(Res.string.library_lists), Modifier.padding(top = Spacing.lg))
    SectionGroup(SectionTone.TERTIARY) {
        listSections.forEach { s ->
            // why: of the lists only Suggestions waits for an answer, so only it says how much there is
            val waiting = counts.suggestions.takeIf { s == LibrarySection.SUGGESTIONS && it > 0 }
            val tagged = if (s == LibrarySection.SUGGESTIONS) Modifier.testTag("library-suggestions") else Modifier
            if (open == null) {
                SectionButton(s.name(), s.icon, { onSelect(s) }, count = waiting, badge = true, modifier = tagged)
            } else {
                SectionItem(s.name(), s.icon, s == open, { onSelect(s) }, count = waiting, modifier = tagged)
            }
        }
    }
    val tags = trackTags(rows)
    if (tags.isEmpty()) return
    SectionListHeading(stringResource(Res.string.tracking_tags), Modifier.padding(top = Spacing.lg))
    SectionGroup(SectionTone.SECONDARY) {
        tags.forEach { t ->
            val count = rows.count { t in it.tagList }
            val icon = Icons.AutoMirrored.Outlined.Label
            if (open == null) SectionButton(t, icon, { onTag(t) }, count = count) else SectionItem(t, icon, open == LibrarySection.TRACKING && t == tag, { onTag(t) }, count = count)
        }
    }
}
