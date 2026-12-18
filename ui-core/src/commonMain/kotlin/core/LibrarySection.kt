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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.updates_tab
import org.jetbrains.compose.resources.StringResource

enum class LibrarySection(val label: StringResource, val icon: ImageVector) {
    /** docs/library.md: the tracking lists; which status shows is the screen's own state. */
    TRACKING(CoreRes.string.tracking_title, Icons.Outlined.CollectionsBookmark),
    UPDATES(CoreRes.string.updates_tab, Icons.Default.Notifications),
    HISTORY(CoreRes.string.history_title, Icons.Default.History),
    QUEUE(CoreRes.string.queue_title, Icons.AutoMirrored.Filled.QueueMusic),
    BOOKMARKS(CoreRes.string.bookmarks_title, Icons.Default.Flag),
    PLAYLISTS(CoreRes.string.playlists_title, Icons.AutoMirrored.Filled.PlaylistPlay),
    DOWNLOADS(CoreRes.string.downloads_title, Icons.Default.Download),
}
