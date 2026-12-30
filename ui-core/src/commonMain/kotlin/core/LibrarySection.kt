package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.ui.graphics.vector.ImageVector
import io.gitlab.marcosfariasdev.tyba.sharedlogic.feed.FeedKind
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.bookmarks_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.downloads_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_audiobooks
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_books
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_comics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_films
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_music
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_podcasts
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_series
import io.gitlab.marcosfariasdev.tyba.uicore.resources.feed_kind_videos
import io.gitlab.marcosfariasdev.tyba.uicore.resources.history_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.library_all_works
import io.gitlab.marcosfariasdev.tyba.uicore.resources.library_my_lists
import io.gitlab.marcosfariasdev.tyba.uicore.resources.playlists_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.queue_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.settings_section_telegram
import io.gitlab.marcosfariasdev.tyba.uicore.resources.suggestions_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.to_link_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.torrents_title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.tracking_current
import org.jetbrains.compose.resources.StringResource

/**
 * Library's sections (docs/library.md). The start choice stores a section's name, so a name once shipped is not reused; one that is gone reads as the default.
 * One with a [family] is the page of that type of media.
 */
enum class LibrarySection(val label: StringResource, val icon: ImageVector, val family: FeedKind? = null) {
    /** The collection: every saved work. */
    WORKS(CoreRes.string.library_all_works, Icons.Outlined.VideoLibrary),

    VIDEOS(CoreRes.string.feed_kind_videos, Icons.Outlined.Videocam, FeedKind.VIDEOS),
    FILMS(CoreRes.string.feed_kind_films, Icons.Outlined.Movie, FeedKind.FILMS),
    SERIES(CoreRes.string.feed_kind_series, Icons.Outlined.Tv, FeedKind.SERIES),
    COMICS(CoreRes.string.feed_kind_comics, Icons.Outlined.AutoAwesomeMosaic, FeedKind.COMICS),
    MUSIC(CoreRes.string.feed_kind_music, Icons.Outlined.MusicNote, FeedKind.MUSIC),
    PODCASTS(CoreRes.string.feed_kind_podcasts, Icons.Outlined.Mic, FeedKind.PODCASTS),
    BOOKS(CoreRes.string.feed_kind_books, Icons.AutoMirrored.Outlined.MenuBook, FeedKind.BOOKS),
    AUDIOBOOKS(CoreRes.string.feed_kind_audiobooks, Icons.Outlined.Headphones, FeedKind.AUDIOBOOKS),
    TORRENTS(CoreRes.string.torrents_title, MagnetIcon),

    /** The channels chosen in Telegram and what is kept from them (docs/telegram.md); it stands with the types of media, where this version has Telegram. */
    TELEGRAM(CoreRes.string.settings_section_telegram, Icons.AutoMirrored.Outlined.Send),

    /** The works in progress, which Library offers as a start choice alone. */
    TRACKING(CoreRes.string.tracking_current, Icons.Outlined.PlayArrow),

    /** The works that look like one, to join or keep separate (docs/library.md). */
    SUGGESTIONS(CoreRes.string.suggestions_title, Icons.Outlined.Link),

    /** The imported works that no source here has yet (docs/library.md); it stands with the lists while one waits. */
    TO_LINK(CoreRes.string.to_link_title, Icons.Outlined.AddLink),

    /** The user's own lists of works, or one of them; which one shows is the screen's own state. */
    LISTS(CoreRes.string.library_my_lists, Icons.Outlined.FavoriteBorder),
    HISTORY(CoreRes.string.history_title, Icons.Outlined.History),
    QUEUE(CoreRes.string.queue_title, Icons.AutoMirrored.Filled.QueueMusic),
    BOOKMARKS(CoreRes.string.bookmarks_title, Icons.Outlined.Flag),
    PLAYLISTS(CoreRes.string.playlists_title, Icons.AutoMirrored.Filled.PlaylistPlay),
    DOWNLOADS(CoreRes.string.downloads_title, Icons.Outlined.Download),
}
