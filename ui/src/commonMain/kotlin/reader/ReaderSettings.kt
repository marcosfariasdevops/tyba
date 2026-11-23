package io.gitlab.marcosfariasdev.tyba.ui.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import io.gitlab.marcosfariasdev.tyba.core.library.FirstPageAlonePref
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PageFit
import io.gitlab.marcosfariasdev.tyba.core.library.PageFitPref
import io.gitlab.marcosfariasdev.tyba.core.library.PageGap
import io.gitlab.marcosfariasdev.tyba.core.library.PageGapPref
import io.gitlab.marcosfariasdev.tyba.core.library.PagesPerScreen
import io.gitlab.marcosfariasdev.tyba.core.library.PagesPerScreenPref
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem
import io.gitlab.marcosfariasdev.tyba.core.library.ReadingModePref
import io.gitlab.marcosfariasdev.tyba.core.library.workReadingModePref
import io.gitlab.marcosfariasdev.tyba.extensionapi.ReadingMode
import io.gitlab.marcosfariasdev.tyba.ui.Spacing
import io.gitlab.marcosfariasdev.tyba.ui.rememberPref
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val ReadingMode.label: StringResource get() = when (this) {
    ReadingMode.VERTICAL -> Res.string.reader_mode_vertical
    ReadingMode.PAGED_LTR -> Res.string.reader_mode_ltr
    ReadingMode.PAGED_RTL -> Res.string.reader_mode_rtl
}

private val PageGap.label: StringResource get() = when (this) {
    PageGap.NONE -> Res.string.reader_gap_none
    PageGap.SMALL -> Res.string.reader_gap_small
    PageGap.LARGE -> Res.string.reader_gap_large
}

private val PagesPerScreen.label: StringResource get() = when (this) {
    PagesPerScreen.AUTO -> Res.string.reader_per_screen_auto
    PagesPerScreen.ONE -> Res.string.reader_per_screen_one
    PagesPerScreen.TWO -> Res.string.reader_per_screen_two
}

private val PageFit.label: StringResource get() = when (this) {
    PageFit.SCREEN -> Res.string.reader_fit_screen
    PageFit.WIDTH -> Res.string.reader_fit_width
    PageFit.HEIGHT -> Res.string.reader_fit_height
}

/**
 * The reader's settings sheet: the mode is saved for this work (a chapter outside a series sets the default instead); the rest apply to
 * every work. Only what the current mode uses is shown.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderSettings(library: Library, chapter: PlayItem, mode: ReadingMode, onDismiss: () -> Unit) {
    val seriesId = chapter.entry?.seriesId
    val workMode = seriesId?.let { rememberPref(library, workReadingModePref(chapter.source, it)) }
    val defaultMode = rememberPref(library, ReadingModePref)
    val gap = rememberPref(library, PageGapPref)
    val perScreen = rememberPref(library, PagesPerScreenPref)
    val fit = rememberPref(library, PageFitPref)
    val firstAlone = rememberPref(library, FirstPageAlonePref)
    ModalBottomSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.gutter).padding(bottom = Spacing.xxl)) {
            Text(stringResource(Res.string.reader_settings), Modifier.semantics { heading() }.padding(bottom = Spacing.sm), style = MaterialTheme.typography.titleLarge)
            Choice(stringResource(Res.string.reader_mode), if (seriesId != null) stringResource(Res.string.reader_mode_hint) else null, ReadingMode.entries, mode, { it.label }) { m -> if (workMode != null) workMode.set(m) else defaultMode.set(m) }
            if (mode == ReadingMode.VERTICAL) {
                Choice(stringResource(Res.string.reader_gap), null, PageGap.entries, gap.value, { it.label }, gap::set)
            } else {
                Choice(stringResource(Res.string.reader_per_screen), null, PagesPerScreen.entries, perScreen.value, { it.label }, perScreen::set)
                Choice(stringResource(Res.string.reader_fit), null, PageFit.entries, fit.value, { it.label }, fit::set)
                Row(Modifier.fillMaxWidth().padding(top = Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(Res.string.reader_first_alone), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(Res.string.reader_first_alone_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(firstAlone.value, firstAlone::set)
                }
            }
        }
    }
}

@Composable
private fun <T> Choice(title: String, hint: String?, options: List<T>, selected: T, label: (T) -> StringResource, onPick: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = Spacing.sm)) {
            options.forEachIndexed { i, o ->
                SegmentedButton(o == selected, { onPick(o) }, SegmentedButtonDefaults.itemShape(i, options.size)) {
                    Text(stringResource(label(o)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
