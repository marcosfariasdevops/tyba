package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.bookmarks_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.history_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.tracking_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.updates_tab
import org.jetbrains.compose.resources.StringResource

internal enum class LibrarySection(val label: StringResource, val icon: ImageVector) {
    /** docs/library.md: the tracking lists; which status shows is the screen's own state. */
    TRACKING(Res.string.tracking_title, Icons.Outlined.CollectionsBookmark),
    UPDATES(Res.string.updates_tab, Icons.Default.Notifications),
    HISTORY(Res.string.history_title, Icons.Default.History),
    QUEUE(Res.string.queue_title, Icons.AutoMirrored.Filled.QueueMusic),
    BOOKMARKS(Res.string.bookmarks_title, Icons.Default.Flag),
    PLAYLISTS(Res.string.playlists_title, Icons.AutoMirrored.Filled.PlaylistPlay),
    DOWNLOADS(Res.string.downloads_title, Icons.Default.Download),
}
