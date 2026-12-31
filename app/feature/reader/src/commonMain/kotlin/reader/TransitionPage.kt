package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.ReaderRes
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_close
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_end
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_end_hint
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_finished
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_missing
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_next
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_next_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_no_previous
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_previous
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_previous_failed
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_read_next
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_read_previous
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_retry
import io.gitlab.marcosfariasdev.tyba.featurereader.resources.reader_turn_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The chapter on one side of the open one, for a transition page: [label] null when there is none as far as [lookup] knows, [missing] the whole chapter numbers that lie
 * between the two.
 */
data class Edge(val label: String?, val missing: Int = 0, val lookup: Lookup = Lookup.KNOWN)

/**
 * The page between two chapters (docs/reader.md): after the last page ([end]) it names the chapter just finished and the next one, before the
 * first page the previous one. The page is a stop (docs/player.md): it always waits for [onGo], and after the last page one more
 * forward turn does the same, unless chapters are missing in between. Without a chapter there it says so and offers [onClose], and
 * when the lookup failed it says that instead and offers it again with [onLook].
 */
@Composable
fun TransitionPage(end: Boolean, current: String, edge: Edge, onGo: () -> Unit, onClose: () -> Unit, onLook: () -> Unit = {}) {
    val hint = LocalContentColor.current.copy(alpha = 0.8f)
    Column(
        Modifier.fillMaxSize().padding(Spacing.xl).testTag(if (end) "reader-end" else "reader-start"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
    ) {
        if (end) Text(stringResource(ReaderRes.string.reader_finished, current), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        val label = edge.label
        when {
            // why: a paused lookup goes on as soon as this page is in view
            edge.lookup == Lookup.LOOKING || edge.lookup == Lookup.PAUSED -> LoadingIndicator()

            edge.lookup == Lookup.FAILED -> {
                Text(stringResource(if (end) ReaderRes.string.reader_next_failed else ReaderRes.string.reader_previous_failed), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                Button(onLook) { Text(stringResource(ReaderRes.string.reader_retry)) }
            }

            label != null -> {
                Text(stringResource(if (end) ReaderRes.string.reader_next else ReaderRes.string.reader_previous), style = MaterialTheme.typography.labelLarge, color = hint)
                Text(label, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                if (edge.missing > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        // why: the reading surface can be black, white or grey, where the theme's error colour may not read; the icon marks it as a warning
                        Icon(Icons.Outlined.WarningAmber, null)
                        Text(pluralStringResource(ReaderRes.plurals.reader_missing, edge.missing, edge.missing), style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("reader-missing"))
                    }
                }
                Button(onGo) { Text(stringResource(if (end) ReaderRes.string.reader_read_next else ReaderRes.string.reader_read_previous)) }
                if (end && edge.missing == 0) Text(stringResource(ReaderRes.string.reader_turn_hint), color = hint, textAlign = TextAlign.Center)
            }

            end -> {
                Text(stringResource(ReaderRes.string.reader_end), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(stringResource(ReaderRes.string.reader_end_hint), color = hint, textAlign = TextAlign.Center)
                OutlinedButton(onClose) { Text(stringResource(ReaderRes.string.reader_close)) }
            }

            else -> {
                Text(stringResource(ReaderRes.string.reader_no_previous), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                OutlinedButton(onClose) { Text(stringResource(ReaderRes.string.reader_close)) }
            }
        }
    }
}
