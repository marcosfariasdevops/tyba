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
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import io.gitlab.marcosfariasdev.tyba.sharedui.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.WindowButtonStrip
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_row_percent
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_settings
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.book_toc
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_close
import org.jetbrains.compose.resources.stringResource

/** The share of [length] that [offset] has read, 0 to 100. */
internal fun bookPercent(offset: Int, length: Int): Int = if (length <= 0) 0 else (offset.coerceIn(0, length).toLong() * 100 / length).toInt()

/** The top bar over a book (ADR 0050 overlays, ADR 0123): back, the work and the chapter. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookTopBar(workTitle: String, chapterTitle: String?, onClose: () -> Unit, modifier: Modifier = Modifier) {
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
            navigationIcon = { IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.reader_close), onClose) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        )
    }
}

/**
 * The bottom bar over a book: a slider over the whole entry, [offset] of [length] characters, and the percent read. Letting go of the slider calls
 * [onSeek] with the text offset it stopped at. [rtl] runs the slider right to left, as the pages turn. Contents shows when there is [onToc].
 */
@Composable
internal fun BookBottomBar(offset: Int, length: Int, rtl: Boolean, onSeek: (Int) -> Unit, onToc: (() -> Unit)?, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val bar = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
    Surface(color = bar, contentColor = MaterialTheme.colorScheme.onSurface, modifier = modifier.fillMaxWidth().testTag("book-bottom-bar")) {
        Row(
            Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)).padding(horizontal = Spacing.md).heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            var dragging by remember { mutableStateOf<Float?>(null) }
            val shown = dragging?.toInt() ?: offset
            val label = stringResource(Res.string.book_row_percent, bookPercent(shown, length))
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
                    modifier = Modifier.weight(1f).semantics { contentDescription = label }.testTag("book-slider"),
                )
            }
            Text(label, Modifier.padding(start = Spacing.sm).widthIn(min = 48.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End)
            if (onToc != null) IconAction(Icons.AutoMirrored.Filled.List, stringResource(Res.string.book_toc), onToc)
            IconAction(Icons.Default.Tune, stringResource(Res.string.book_settings), onSettings)
        }
    }
}
