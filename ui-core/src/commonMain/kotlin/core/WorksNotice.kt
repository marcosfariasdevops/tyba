package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.CreatorWorks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.channels.WorksState
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.TextLength
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.localizedDate
import io.gitlab.marcosfariasdev.tyba.sharedlogic.time.systemTimeZone
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.channel_failed
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_read_back
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_read_back_chapters
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_read_older
import io.gitlab.marcosfariasdev.tyba.uicore.resources.series_reading_older
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Something was read and there is more, so an entry may be missing. */
val CreatorWorks.incomplete: Boolean get() = readBackToMillis != null && !complete

/** Whether a page this wide has room for the notice's button beside its words. */
val Dp.wideNotice: Boolean get() = this >= 600.dp

/** How far back a channel was read for its series, with the button that reads on ([onOlder]); [type] is what the series are, null for both kinds. */
@Composable
fun WorksNotice(state: WorksState, onOlder: () -> Unit, type: ContentType?, wide: Boolean, modifier: Modifier = Modifier) {
    val millis = state.works?.readBackToMillis ?: return
    val date = remember(millis) { Instant.fromEpochMilliseconds(millis).toLocalDateTime(systemTimeZone()).date }
    val words = stringResource(if (type == ContentType.COMIC) CoreRes.string.series_read_back_chapters else CoreRes.string.series_read_back, localizedDate(date, TextLength.MEDIUM))
    val button: @Composable () -> Unit = {
        TextButton(onOlder, Modifier.testTag("works-older"), enabled = !state.loadingOlder) { Text(stringResource(if (state.loadingOlder) CoreRes.string.series_reading_older else CoreRes.string.series_read_older)) }
    }
    Surface(modifier.fillMaxWidth().testTag("works-notice"), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xs), Arrangement.spacedBy(Spacing.md), if (wide) Alignment.CenterVertically else Alignment.Top) {
            Icon(Icons.Default.Schedule, null, Modifier.padding(vertical = Spacing.md), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f).padding(top = Spacing.md, bottom = if (wide) Spacing.md else 0.dp)) {
                Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(words, style = MaterialTheme.typography.bodyMedium)
                    state.error?.let { Text(stringResource(CoreRes.string.channel_failed, errorSummary(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                }
                if (!wide) button()
            }
            if (wide) button()
        }
    }
}
