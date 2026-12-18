package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import io.gitlab.marcosfariasdev.tyba.extensionapi.EntryTerm
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.UploadWork
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.uploadRanges
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Terms
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_entries_chapter
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_entries_episode
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_entries_issue
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_entries_track
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_chapter_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_episode_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_issue_short
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_track_short
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/** Notification title of [work]: the channel on a single entry, else the work's own title (docs/library.md). */
suspend fun newUploadsTitle(work: UploadWork): String = if (work.grouped) work.title else work.entries.single().creatorName

/** Notification body of [work]: the entry's title alone, or "3 new chapters, Ch. 101–103" for a work's grouped entries. */
suspend fun newUploadsText(work: UploadWork): String {
    if (!work.grouped) return work.entries.single().title
    val count = work.entries.size
    val term = Terms.of(work.contentType).entry
    val summary = when (term) {
        EntryTerm.EPISODE -> getPluralString(Res.plurals.notify_entries_episode, count, count)
        EntryTerm.CHAPTER -> getPluralString(Res.plurals.notify_entries_chapter, count, count)
        EntryTerm.ISSUE -> getPluralString(Res.plurals.notify_entries_issue, count, count)
        EntryTerm.TRACK -> getPluralString(Res.plurals.notify_entries_track, count, count)
    }
    val ranges = uploadRanges(work.entries.map { it.entry?.number })
    if (ranges.isEmpty()) return summary
    val short = when (term) {
        EntryTerm.EPISODE -> CoreRes.string.entry_episode_short
        EntryTerm.CHAPTER -> CoreRes.string.entry_chapter_short
        EntryTerm.ISSUE -> CoreRes.string.entry_issue_short
        EntryTerm.TRACK -> CoreRes.string.entry_track_short
    }
    return summary + ", " + getString(short, ranges)
}
