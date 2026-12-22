package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.library_all_works
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_current
import org.jetbrains.compose.resources.StringResource

/** Library's sections (docs/library.md). The start choice stores a section's name, so a name once shipped is not reused; one that is gone reads as the default. */
enum class LibrarySection(val label: StringResource, val icon: ImageVector) {
    /** The collection: every saved work. */
    WORKS(CoreRes.string.library_all_works, Icons.Outlined.CollectionsBookmark),

    /** One status or one tag of the collection, In progress at first; which one shows is the screen's own state. */
    TRACKING(CoreRes.string.tracking_current, Icons.Outlined.PlayCircle),
    HISTORY(CoreRes.string.history_title, Icons.Default.History),
    QUEUE(CoreRes.string.queue_title, Icons.AutoMirrored.Filled.QueueMusic),
    BOOKMARKS(CoreRes.string.bookmarks_title, Icons.Default.Flag),
    PLAYLISTS(CoreRes.string.playlists_title, Icons.AutoMirrored.Filled.PlaylistPlay),
    DOWNLOADS(CoreRes.string.downloads_title, Icons.Default.Download),
}
