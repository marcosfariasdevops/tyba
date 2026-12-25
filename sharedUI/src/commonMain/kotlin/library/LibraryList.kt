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

private val mediaSections = LibrarySection.entries.filter { it == LibrarySection.WORKS || it == LibrarySection.TORRENTS || it.family != null }

private val listSections = LibrarySection.entries.filter { it !in mediaSections && it != LibrarySection.TRACKING }

/** The types of media to list: Torrents only where this build can open one, which is where [torrents] is a number. */
private fun mediaWith(torrents: Int?) = mediaSections.filter { it != LibrarySection.TORRENTS || torrents != null }

/** What Library's list calls this section: the types of media stand under one heading, so the one with every work is All. */
@Composable
private fun LibrarySection.name(): String = stringResource(if (this == LibrarySection.WORKS) CoreRes.string.feed_kind_all else label)

/** How many of the saved works [rows] this type of media holds, with the items [kept] of it, or how many [torrents] were added; null for none, since an empty type says so on its page. */
private fun LibrarySection.count(rows: List<TrackedWork>, kept: Map<FeedKind, Int>, torrents: Int?): Int? = (if (this == LibrarySection.TORRENTS) torrents ?: 0 else rows.count { family == null || it.family == family } + (kept[family] ?: 0)).takeIf { it > 0 }

/**
 * Library's sections beside the open one (docs/library.md): the types of media with how many of the saved works [rows] and of the items [kept] each has, the [torrents] added (null where
 * this build can open none), the lists, then the user's tags
 * (docs/backup.md). [selected] is the open section, and [tag] the tag whose list is open.
 */
@Composable
internal fun LibrarySideList(
    rows: List<TrackedWork>,
    kept: Map<FeedKind, Int>,
    torrents: Int?,
    selected: LibrarySection,
    tag: String?,
    padding: PaddingValues,
    onSelect: (LibrarySection) -> Unit,
    onTag: (String) -> Unit,
) {
    // why: the works in progress are a part of all of them, and have no row of their own
    val open = if (selected == LibrarySection.TRACKING && tag == null) LibrarySection.WORKS else selected
    LibraryColumn(padding, selectable = true) {
        SectionListHeading(stringResource(Res.string.library_media))
        SectionGroup(SectionTone.PRIMARY) { mediaWith(torrents).forEach { s -> SectionItem(s.name(), s.icon, s == open, { onSelect(s) }, count = s.count(rows, kept, torrents)) } }
        ListsAndTags(rows, open, tag, onSelect, onTag)
    }
}

/**
 * Library on a window with room for one pane (docs/library.md): the types of media as tiles with the same counts, what to continue ([continueRow]), the lists and the tags. No section
 * is open beside it, so none is marked.
 */
@Composable
internal fun LibraryHome(rows: List<TrackedWork>, kept: Map<FeedKind, Int>, torrents: Int?, onSelect: (LibrarySection) -> Unit, onTag: (String) -> Unit, continueRow: @Composable () -> Unit) {
    val margin = LocalGridMargin.current
    LibraryColumn(PaddingValues(vertical = Spacing.xs), selectable = false) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = margin)) {
            val columns = (maxWidth / (TileMin * fontGrowth())).toInt().coerceIn(1, 4)
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                mediaWith(torrents).chunked(columns).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        line.forEach { s -> SectionTile(s.name(), s.icon, { onSelect(s) }, Modifier.weight(1f).testTag("library-tile-${s.name}"), s.count(rows, kept, torrents)) }
                        repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(start = margin, end = margin, top = Spacing.md)) { continueRow() }
        Column(Modifier.padding(horizontal = margin)) { ListsAndTags(rows, null, null, onSelect, onTag) }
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
private fun ListsAndTags(rows: List<TrackedWork>, open: LibrarySection?, tag: String?, onSelect: (LibrarySection) -> Unit, onTag: (String) -> Unit) {
    SectionListHeading(stringResource(Res.string.library_lists), Modifier.padding(top = Spacing.lg))
    SectionGroup(SectionTone.TERTIARY) {
        listSections.forEach { s -> if (open == null) SectionButton(s.name(), s.icon, { onSelect(s) }) else SectionItem(s.name(), s.icon, s == open, { onSelect(s) }) }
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
