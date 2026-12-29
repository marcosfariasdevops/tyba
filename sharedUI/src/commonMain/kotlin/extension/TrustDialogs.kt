package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.OFFICIAL_REPO_URL
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.host
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_named
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_fingerprint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_from_origin
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust_warning
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

// why: longer than the gap of a double tap or click, so its second press never answers a question that has just appeared
private const val SETTLE_MILLIS = 600L

/** Asks for the new [domains] the extension [name] of [repoUrl] would reach before it is installed or updated (ADR 0004). It takes an answer only [SETTLE_MILLIS] after it appears. */
@Composable
internal fun ApproveDomainsDialog(name: String, repoUrl: String, domains: Set<String>, onApprove: () -> Unit, onDismiss: () -> Unit) {
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SETTLE_MILLIS)
        settled = true
    }
    val dismiss = { if (settled) onDismiss() }
    AlertDialog(
        onDismissRequest = dismiss,
        modifier = Modifier.testTag("approve-domains"),
        title = { Text(stringResource(Res.string.ext_approve_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(stringResource(Res.string.ext_approve_named, name))
                Column { domains.sorted().forEach { Text(it, fontFamily = FontFamily.Monospace) } }
                Text(stringResource(Res.string.ext_from_origin, if (repoUrl == OFFICIAL_REPO_URL) repoTitle(repoUrl) else host(repoUrl)), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            ConfirmButton(
                stringResource(Res.string.ext_approve),
                Icons.Default.Check,
                {
                    onDismiss()
                    onApprove()
                },
                enabled = settled,
            )
        },
        dismissButton = { TextButton(dismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** Shows the fingerprint of the key a repo presents the first time, for the person to trust (ADR 0004); nothing for a repo already trusted. */
@Composable
internal fun TrustRepoDialog(preview: RepoPreview, onTrust: () -> Unit, onDismiss: () -> Unit) {
    val key = preview.key as? KeyCheck.FirstUse ?: return
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("trust-repo"),
        title = { Text(stringResource(Res.string.ext_trust_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Text(preview.url)
                Text(stringResource(Res.string.ext_fingerprint, key.fingerprint), fontFamily = FontFamily.Monospace)
                Text(stringResource(Res.string.ext_trust_warning))
            }
        },
        confirmButton = {
            ConfirmButton(stringResource(Res.string.ext_trust), Icons.Default.Check, {
                onDismiss()
                onTrust()
            })
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}
