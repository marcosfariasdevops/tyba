package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.library_all_works
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_current
import org.jetbrains.compose.resources.StringResource

/** Library's sections (docs/library.md). The start choice stores a section's name, so a name once shipped is not reused; one that is gone reads as the default. */
enum class LibrarySection(val label: StringResource, val icon: ImageVector) {
    /** The collection: every saved work. */
    WORKS(CoreRes.string.library_all_works, Icons.Outlined.VideoLibrary),

    /** One status or one tag of the collection, In progress at first; which one shows is the screen's own state. */
    TRACKING(CoreRes.string.tracking_current, Icons.Outlined.PlayArrow),
    HISTORY(CoreRes.string.history_title, Icons.Outlined.History),
    QUEUE(CoreRes.string.queue_title, Icons.AutoMirrored.Filled.QueueMusic),
    BOOKMARKS(CoreRes.string.bookmarks_title, Icons.Outlined.Flag),
    PLAYLISTS(CoreRes.string.playlists_title, Icons.AutoMirrored.Filled.PlaylistPlay),
    TORRENTS(CoreRes.string.torrents_title, MagnetIcon),
    DOWNLOADS(CoreRes.string.downloads_title, Icons.Outlined.Download),
}
