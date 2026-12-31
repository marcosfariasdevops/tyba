package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.extensionapi.SectionTerm
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_edit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_move
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_organize_ignores
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_organize_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_organize_own
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_organize_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_rename_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_restore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arc_restore_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_arcs
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_group_range_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_delete
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_download
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_edit
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_move
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_new
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_options
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_organize_ignores
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_organize_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_organize_own
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_organize_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_rename_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_restore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_part_restore_body
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_parts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_organize_ignores
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_organize_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_organize_own
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_season_organize_source
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_count
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_organize
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_organize_ignores
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_organize_none
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_organize_own
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_volume_organize_source
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource

/** What the Organize dialog calls the groups of a series. */
class OrganizeWords(
    val title: StringResource,
    val ofSource: StringResource,
    /** The source sets none. */
    val noneOfSource: StringResource,
    val ignoresSource: StringResource,
    val own: StringResource,
    val count: PluralStringResource,
) {
    companion object {
        val VOLUME = OrganizeWords(
            CoreRes.string.series_volume_organize,
            CoreRes.string.series_volume_organize_source,
            CoreRes.string.series_volume_organize_none,
            CoreRes.string.series_volume_organize_ignores,
            CoreRes.string.series_volume_organize_own,
            CoreRes.plurals.series_volume_count,
        )
        val SEASON = OrganizeWords(
            CoreRes.string.series_season_organize,
            CoreRes.string.series_season_organize_source,
            CoreRes.string.series_season_organize_none,
            CoreRes.string.series_season_organize_ignores,
            CoreRes.string.series_season_organize_own,
            CoreRes.plurals.series_season_count,
        )
        val ARC = OrganizeWords(
            CoreRes.string.series_arc_organize,
            CoreRes.string.series_arc_organize_source,
            CoreRes.string.series_arc_organize_none,
            CoreRes.string.series_arc_organize_ignores,
            CoreRes.string.series_arc_organize_own,
            CoreRes.plurals.series_arc_count,
        )
        val PART = OrganizeWords(
            CoreRes.string.series_part_organize,
            CoreRes.string.series_part_organize_source,
            CoreRes.string.series_part_organize_none,
            CoreRes.string.series_part_organize_ignores,
            CoreRes.string.series_part_organize_own,
            CoreRes.plurals.series_part_count,
        )
    }
}

/** What a group of entries is called: an arc, a part, or what [ShelfWords] calls it. */
private class GroupWords(
    val shelf: StringResource,
    val download: StringResource,
    val new: StringResource,
    val edit: StringResource,
    val renameTitle: StringResource,
    val delete: StringResource,
    val options: StringResource,
    val restore: StringResource,
    val restoreBody: StringResource,
    val move: StringResource,
    val organize: OrganizeWords,
)

private val ARC = GroupWords(
    CoreRes.string.series_arcs, CoreRes.string.series_arc_download, CoreRes.string.series_arc_new, CoreRes.string.series_arc_edit, CoreRes.string.series_arc_rename_title,
    CoreRes.string.series_arc_delete, CoreRes.string.series_arc_options, CoreRes.string.series_arc_restore, CoreRes.string.series_arc_restore_body, CoreRes.string.series_arc_move,
    OrganizeWords.ARC,
)

private val PART = GroupWords(
    CoreRes.string.series_parts, CoreRes.string.series_part_download, CoreRes.string.series_part_new, CoreRes.string.series_part_edit, CoreRes.string.series_part_rename_title,
    CoreRes.string.series_part_delete, CoreRes.string.series_part_options, CoreRes.string.series_part_restore, CoreRes.string.series_part_restore_body, CoreRes.string.series_part_move,
    OrganizeWords.PART,
)

private val ShelfWords.groups: GroupWords get() = GroupWords(shelf, download, new, edit, renameTitle, delete, options, restore, restoreBody, move, organize)

/** These words with the groups called [term], as the series calls them (docs/library.md): a show's seasons may be arcs, and a comic's volumes parts. */
internal fun ShelfWords.calling(term: SectionTerm): ShelfWords {
    val own = if (this === ShelfWords.COMIC) SectionTerm.VOLUME else SectionTerm.SEASON
    if (term == own) return this
    val group = when (term) {
        SectionTerm.SEASON -> ShelfWords.VIDEO.groups
        SectionTerm.VOLUME -> ShelfWords.COMIC.groups
        SectionTerm.ARC -> ARC
        SectionTerm.PART -> PART
    }
    return ShelfWords(
        shelf = group.shelf,
        done = done,
        finishedCount = finishedCount,
        finishedOf = finishedOf,
        download = group.download,
        new = group.new,
        edit = group.edit,
        renameTitle = group.renameTitle,
        changeEntries = changeEntries,
        delete = group.delete,
        options = group.options,
        other = other,
        from = from,
        to = to,
        rangeHint = CoreRes.string.series_group_range_hint,
        restore = group.restore,
        restoreBody = group.restoreBody,
        move = group.move,
        organize = group.organize,
        pickTitle = pickTitle,
        pickWhich = pickWhich,
        pickUnfinished = pickUnfinished,
        pickFinished = pickFinished,
        pickNone = pickNone,
        pickSkipped = pickSkipped,
        pickLoadFailed = pickLoadFailed,
        pickSummary = pickSummary,
        queueFailed = queueFailed,
        queued = queued,
        markFinished = markFinished,
        markUnfinished = markUnfinished,
    )
}
