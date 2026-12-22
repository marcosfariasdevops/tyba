package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_jump_back
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_search_hint
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_settings
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_speech_title
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_status_chapter_time
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_status_page
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_status_spread
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_status_total_time
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_toc
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bookmark_add
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_bookmark_remove
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fullscreen_enter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_fullscreen_exit
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_next_chapter
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_previous_chapter
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookReadingTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Tip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchSessionChip
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderMore
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_row_percent
import org.jetbrains.compose.resources.stringResource

private const val STATUS_ALPHA = 0.6f

/** The share of [length] that [offset] has read, 0 to 100. */
fun bookPercent(offset: Int, length: Int): Int = if (length <= 0) 0 else (offset.coerceIn(0, length).toLong() * 100 / length).toInt()

/** The top bar over a book (docs/ui.md overlays, docs/reader.md, docs/reader.md): back, the work and the chapter, jump-back, fullscreen and Info. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookTopBar(
    workTitle: String,
    chapterTitle: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    canJumpBack: Boolean = false,
    onJumpBack: () -> Unit = {},
    fullscreen: Boolean = false,
    onFullscreen: (() -> Unit)? = null,
    onReadAloud: (() -> Unit)? = null,
    onFind: (() -> Unit)? = null,
    bookmarked: Boolean? = null,
    onBookmark: () -> Unit = {},
    onInfo: (() -> Unit)? = null,
    onWatch: (() -> Unit)? = null,
    together: WatchControls = WatchControls.None,
) {
    val bar = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
    Column(modifier.fillMaxWidth().background(bar).testTag("book-top-bar")) {
        WindowButtonStrip()
        TopAppBar(
            title = {
                Column {
                    Text(workTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    if (chapterTitle != null) {
                        Text(chapterTitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            navigationIcon = { IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(ReaderRes.string.reader_close), onClose) },
            actions = {
                if (onReadAloud != null) {
                    IconAction(Icons.Default.RecordVoiceOver, stringResource(ReaderRes.string.book_speech_title), onReadAloud, Modifier.testTag("book-read-aloud"))
                }
                if (onFind != null) {
                    IconAction(Icons.Default.Search, stringResource(ReaderRes.string.book_search_hint), onFind, Modifier.testTag("book-find"))
                }
                if (bookmarked != null) {
                    val label = stringResource(if (bookmarked) ReaderRes.string.reader_bookmark_remove else ReaderRes.string.reader_bookmark_add)
                    Tip(label, TooltipAnchorPosition.Below) {
                        IconToggleButton(bookmarked, { onBookmark() }, Modifier.testTag("book-bookmark")) {
                            Icon(if (bookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, label)
                        }
                    }
                }
                if (canJumpBack) {
                    IconAction(Icons.AutoMirrored.Filled.Undo, stringResource(ReaderRes.string.book_jump_back), onJumpBack, Modifier.testTag("book-jump-back"))
                }
                if (onFullscreen != null) {
                    IconAction(
                        if (fullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                        stringResource(if (fullscreen) ReaderRes.string.reader_fullscreen_exit else ReaderRes.string.reader_fullscreen_enter),
                        onFullscreen,
                        Modifier.testTag("book-fullscreen"),
                    )
                }
                ReaderMore(onInfo, onWatch)
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )
        WatchSessionChip(together, Modifier.align(Alignment.CenterHorizontally))
    }
}

/**
 * The bottom bar over a book: previous/next chapter, a slider over the whole entry, [offset] of [length] characters, and the percent read.
 * Letting go of the slider calls [onSeek] with the text offset it stopped at. [rtl] runs the slider and chapter buttons right to left, as the pages turn.
 * Contents shows when there is [onToc].
 */
@Composable
fun BookBottomBar(
    offset: Int,
    length: Int,
    rtl: Boolean,
    onSeek: (Int) -> Unit,
    onToc: (() -> Unit)?,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    onPreviousChapter: (() -> Unit)? = null,
    onNextChapter: (() -> Unit)? = null,
) {
    val bar = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
    Surface(color = bar, contentColor = MaterialTheme.colorScheme.onSurface, modifier = modifier.fillMaxWidth().testTag("book-bottom-bar")) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = Spacing.sm).heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // why: right to left, the next chapter lies to the left, matching the slider and tap zones
            val left = if (rtl) onNextChapter else onPreviousChapter
            val right = if (rtl) onPreviousChapter else onNextChapter
            IconAction(
                Icons.Default.SkipPrevious,
                stringResource(if (rtl) ReaderRes.string.reader_next_chapter else ReaderRes.string.reader_previous_chapter),
                { left?.invoke() },
                enabled = left != null,
            )
            var dragging by remember { mutableStateOf<Float?>(null) }
            val shown = dragging?.toInt() ?: offset
            val label = stringResource(CoreRes.string.book_row_percent, bookPercent(shown, length))
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Slider(
                    value = dragging ?: offset.toFloat(),
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { onSeek(it.toInt()) }
                        dragging = null
                    },
                    valueRange = 0f..length.coerceAtLeast(1).toFloat(),
                    enabled = length > 0,
                    modifier = Modifier.weight(1f).padding(horizontal = Spacing.xs).semantics { contentDescription = label }.testTag("book-slider"),
                )
            }
            Text(label, Modifier.padding(horizontal = Spacing.xs).widthIn(min = 44.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
            IconAction(
                Icons.Default.SkipNext,
                stringResource(if (rtl) ReaderRes.string.reader_previous_chapter else ReaderRes.string.reader_next_chapter),
                { right?.invoke() },
                enabled = right != null,
            )
            if (onToc != null) IconAction(Icons.AutoMirrored.Filled.List, stringResource(ReaderRes.string.book_toc), onToc)
            IconAction(Icons.Default.Tune, stringResource(ReaderRes.string.book_settings), onSettings)
        }
    }
}

/** Subtle status footer drawn while the reader bars are hidden (docs/reader.md). */
@Composable
fun BookStatusBar(
    chapterTitle: String?,
    pageRange: Pair<Int, Int>?,
    totalPages: Int,
    percent: Int,
    contentColor: Color,
    remaining: BookReadingTime?,
    modifier: Modifier = Modifier,
) {
    val progress = when {
        pageRange != null && totalPages > 0 && pageRange.first == pageRange.second ->
            stringResource(ReaderRes.string.book_status_page, pageRange.first, totalPages, percent)

        pageRange != null && totalPages > 0 ->
            stringResource(ReaderRes.string.book_status_spread, pageRange.first, pageRange.second, totalPages, percent)

        else -> stringResource(CoreRes.string.book_row_percent, percent)
    }
    Column(
        modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .heightIn(min = BookStatusBarHeight)
            .padding(horizontal = Spacing.md)
            .testTag("book-status-bar"),
    ) {
        BookStatusLine(chapterTitle.orEmpty(), progress, contentColor)
        if (remaining != null) {
            BookStatusLine(
                stringResource(ReaderRes.string.book_status_chapter_time, remaining.chapterMinutes),
                stringResource(ReaderRes.string.book_status_total_time, remaining.bookMinutes),
                contentColor,
            )
        }
    }
}

@Composable
private fun BookStatusLine(start: String, end: String, contentColor: Color) {
    val color = contentColor.copy(alpha = STATUS_ALPHA)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            start,
            Modifier.weight(1f).padding(end = Spacing.sm),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
        Text(end, maxLines = 1, style = MaterialTheme.typography.labelSmall, color = color)
    }
}
