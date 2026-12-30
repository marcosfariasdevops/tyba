package io.gitlab.marcosfariasdev.tyba.sharedui.downloads

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.Subtitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GatedTitle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LanguageFlag
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalNotices
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.languageName
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_auto
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_failed
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_fetch
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_kept
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_none
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_nothing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_offered
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_original
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_saved
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.downloads_subtitles_searching
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.stringResource

/** Fetches more subtitles for a finished download (docs/downloads.md): those kept, fixed, and those the source has besides, to pick from. */
@Composable
internal fun SubtitlesDialog(viewModel: DownloadsViewModel) {
    val saved by viewModel.subtitlesSaved.collectAsStateWithLifecycle()
    val notices = LocalNotices.current
    LaunchedEffect(saved) {
        saved?.let {
            notices.show(getPluralString(Res.plurals.downloads_subtitles_saved, it, it))
            viewModel.subtitlesSavedShown()
        }
    }
    val pick by viewModel.subtitlePick.collectAsStateWithLifecycle()
    val p = pick ?: return
    AdaptiveDialog(
        stringResource(Res.string.downloads_subtitles),
        viewModel::dismissSubtitles,
        confirmButton = {
            Button(viewModel::fetchSubtitles, enabled = p.picked.isNotEmpty() && !p.saving) { Text(stringResource(Res.string.downloads_subtitles_fetch, p.picked.size)) }
        },
        dismissButton = { TextButton(viewModel::dismissSubtitles) { Text(stringResource(CoreRes.string.common_cancel)) } },
        tag = "download-subtitles",
        header = { GatedTitle(p.entry.title, p.blurred, MaterialTheme.typography.bodyMedium, Modifier.padding(bottom = Spacing.md)) },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            p.error?.let {
                val message = if (it.isEmpty()) stringResource(Res.string.downloads_subtitles_nothing) else stringResource(Res.string.downloads_subtitles_failed, it)
                Text(message, color = MaterialTheme.colorScheme.error)
            }
            val found = p.found
            if (found == null) {
                if (p.error == null) Waiting(stringResource(Res.string.downloads_subtitles_searching))
                return@Column
            }
            if (p.saving) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            if (found.kept.isNotEmpty()) {
                Heading(stringResource(Res.string.downloads_subtitles_kept))
                found.kept.forEach { SubtitleRow(it, found.original, checked = true, onToggle = null) }
            }
            if (found.offered.isEmpty()) {
                Text(stringResource(Res.string.downloads_subtitles_none), Modifier.padding(vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium)
            } else {
                Heading(stringResource(Res.string.downloads_subtitles_offered))
                found.offered.forEachIndexed { i, s -> SubtitleRow(s, found.original, i in p.picked, { viewModel.pickSubtitle(i) }.takeUnless { p.saving }) }
            }
        }
    }
}

@Composable
private fun Waiting(text: String) {
    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
    Text(text, Modifier.padding(vertical = Spacing.md), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(top = Spacing.md), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)

/** One subtitle: its language, what sets it apart and its box, fixed for a null [onToggle]. */
@Composable
private fun SubtitleRow(s: Subtitle, original: String?, checked: Boolean, onToggle: (() -> Unit)?) {
    val language = languageName(s.language)
    val note = listOfNotNull(
        stringResource(Res.string.downloads_subtitles_original).takeIf { original != null && s.language.substringBefore('-').equals(original.substringBefore('-'), ignoreCase = true) },
        // why: a label that only repeats the language says nothing
        s.label?.takeUnless { it.isBlank() || it.equals(language, ignoreCase = true) },
        stringResource(Res.string.downloads_subtitles_auto).takeIf { s.auto },
    ).joinToString(" · ")
    ListItem(
        headlineContent = { Text(language) },
        supportingContent = if (note.isEmpty()) null else ({ Text(note) }),
        leadingContent = { LanguageFlag(s.language, height = 16.dp) },
        trailingContent = { Checkbox(checked, null, enabled = onToggle != null) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = if (onToggle == null) Modifier else Modifier.toggleable(checked, role = Role.Checkbox) { onToggle() },
    )
}
