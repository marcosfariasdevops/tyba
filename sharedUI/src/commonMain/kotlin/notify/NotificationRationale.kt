package io.gitlab.marcosfariasdev.tyba.sharedui.notify

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.updates.NotificationNeed
import io.gitlab.marcosfariasdev.tyba.sharedui.core.AdaptiveDialog
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.dialogFits
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_allow
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_download_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_download_with
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_download_without
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_sync_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_sync_with
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_sync_without
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_uploads_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_uploads_with
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_ask_uploads_without
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_refused_download
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_refused_sync
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.notify_refused_uploads
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What is said for each reason: its [icon], the question, what notifications add, what goes on without them, and what a refusal says. */
internal enum class Rationale(val icon: ImageVector, val title: StringResource, val with: StringResource, val without: StringResource, val refused: StringResource) {
    UPLOADS(Icons.Outlined.Notifications, Res.string.notify_ask_uploads_title, Res.string.notify_ask_uploads_with, Res.string.notify_ask_uploads_without, Res.string.notify_refused_uploads),
    DOWNLOAD(Icons.Outlined.Download, Res.string.notify_ask_download_title, Res.string.notify_ask_download_with, Res.string.notify_ask_download_without, Res.string.notify_refused_download),
    SYNC(Icons.Outlined.Sync, Res.string.notify_ask_sync_title, Res.string.notify_ask_sync_with, Res.string.notify_ask_sync_without, Res.string.notify_refused_sync),
}

internal val NotificationNeed.rationale: Rationale
    get() = when (this) {
        NotificationNeed.NEW_UPLOADS -> Rationale.UPLOADS
        NotificationNeed.DOWNLOAD -> Rationale.DOWNLOAD
        NotificationNeed.SYNC -> Rationale.SYNC
    }

/** The short reason before the system's own question (docs/ui.md): a sheet on a phone, a dialog where one fits. Dismissing it is "Not now". */
@Composable
internal fun NotificationRationale(rationale: Rationale, onAllow: () -> Unit, onLater: () -> Unit) {
    val wide = dialogFits()
    AdaptiveDialog(onLater, wide = wide, fullSheet = true, tag = "notification-rationale") { padding ->
        Column(
            padding.fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) { Icon(rationale.icon, null, Modifier.padding(Spacing.lg).size(28.dp)) }
            Text(stringResource(rationale.title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(stringResource(rationale.with), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Text(stringResource(rationale.without), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            if (wide) {
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    TextButton(onLater, Modifier.testTag("notify-ask-later")) { Text(stringResource(Res.string.notify_ask_later)) }
                    Button(onAllow, Modifier.testTag("notify-ask-allow")) { Text(stringResource(Res.string.notify_ask_allow)) }
                }
            } else {
                Button(onAllow, Modifier.fillMaxWidth().testTag("notify-ask-allow")) { Text(stringResource(Res.string.notify_ask_allow)) }
                TextButton(onLater, Modifier.fillMaxWidth().testTag("notify-ask-later")) { Text(stringResource(Res.string.notify_ask_later)) }
            }
        }
    }
}
