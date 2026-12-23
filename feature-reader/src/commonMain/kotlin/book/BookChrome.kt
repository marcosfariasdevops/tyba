package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.book_time_left
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.BookReadingTime
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.WatchControls
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.BAR_SHADOW
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.BookmarkToggle
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderAction
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderActions
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderBottomBar
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderSettingsButton
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderSlider
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.ReaderTopBar
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.barsFloat
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.contentsAction
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.fullscreenAction
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.infoAction
import io.gitlab.marcosfariasdev.tyba.sharedui.reader.watchAction
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_row_percent
import io.gitlab.marcosfariasdev.tyba.uicore.resources.book_toc
import org.jetbrains.compose.resources.stringResource

private const val STATUS_ALPHA = 0.6f

/** The share of [length] that [offset] has read, 0 to 100. */
fun bookPercent(offset: Int, length: Int): Int = if (length <= 0) 0 else (offset.coerceIn(0, length).toLong() * 100 / length).toInt()

/**
 * The top bar over a book (docs/reader.md): the work over the [entryLabel] and the [chapterTitle] being read, of which a docked bar names the first there is. Find
 * and the bookmark are always buttons, and so is Jump back while there is somewhere to go back to. [beside] is what an open panel takes from the bar.
 */
@Composable
fun BookTopBar(
    workTitle: String,
    chapterTitle: String?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    entryLabel: String? = null,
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
    beside: Dp = 0.dp,
) {
    // why: a book whose chapters are named by their number would say it twice
    val places = listOfNotNull(entryLabel, chapterTitle).distinct()
    ReaderTopBar(workTitle, if (barsFloat()) places.joinToString(" · ").ifEmpty { null } else places.firstOrNull(), onClose, modifier.testTag("book-top-bar"), together) {
        if (onFind != null) IconAction(Icons.Default.Search, stringResource(ReaderRes.string.book_search_hint), onFind, Modifier.testTag("book-find"))
        if (bookmarked != null) BookmarkToggle(bookmarked, onBookmark, Modifier.testTag("book-bookmark"))
        if (canJumpBack) IconAction(Icons.AutoMirrored.Filled.Undo, stringResource(ReaderRes.string.book_jump_back), onJumpBack, Modifier.testTag("book-jump-back"))
        ReaderActions(
            often = listOfNotNull(onFullscreen?.let { fullscreenAction(fullscreen, it, "book-fullscreen") }, onInfo?.let { infoAction(it) }),
            rest = listOfNotNull(
                onReadAloud?.let { ReaderAction(stringResource(ReaderRes.string.book_speech_title), Icons.Default.RecordVoiceOver, it, "book-read-aloud") },
                onWatch?.let { watchAction(it) },
            ),
            beside,
        )
    }
}

/**
 * The bottom bar over a book: previous and next chapter, a slider over the whole entry, [offset] of [length] characters, and the percent read.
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
) = ReaderBottomBar(
    rtl,
    onPreviousChapter,
    onNextChapter,
    ReaderSettingsButton(Icons.Default.FormatSize, stringResource(ReaderRes.string.book_settings), onSettings),
    onToc?.let { contentsAction(stringResource(CoreRes.string.book_toc), it) },
    modifier.testTag("book-bottom-bar"),
) {
    ReaderSlider(
        offset,
        length,
        steps = 0,
        rtl,
        onSeek,
        label = { percentLabel(it, length) },
        Modifier.testTag("book-slider"),
        after = {
            Box {
                Text(stringResource(CoreRes.string.book_row_percent, 100), Modifier.alpha(0f).clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
                Text(percentLabel(it, length), Modifier.align(Alignment.CenterEnd), style = MaterialTheme.typography.labelLarge)
            }
        },
    )
}

@Composable
private fun percentLabel(offset: Int, length: Int): String = stringResource(CoreRes.string.book_row_percent, bookPercent(offset, length))

/** How long the chapter still takes, over the bottom bar and on the bar's own colour, so it reads over the text under it in every theme. */
@Composable
fun BookTimeLeft(minutes: Int, modifier: Modifier = Modifier) = Surface(modifier.testTag("book-time-left"), CircleShape, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurfaceVariant, shadowElevation = BAR_SHADOW) {
    Text(stringResource(ReaderRes.string.book_time_left, minutes), Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs), style = MaterialTheme.typography.bodySmall)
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
