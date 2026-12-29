package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.KeyCheck
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.RepoPreview
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_text
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_fingerprint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust_title
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_trust_warning
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

/** Asks for the new [domains] an extension would reach before it is installed or updated (ADR 0004). */
@Composable
internal fun ApproveDomainsDialog(domains: Set<String>, onApprove: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("approve-domains"),
    title = { Text(stringResource(Res.string.ext_approve_title)) },
    text = {
        Column {
            Text(stringResource(Res.string.ext_approve_text))
            domains.sorted().forEach { Text(it, fontFamily = FontFamily.Monospace) }
        }
    },
    confirmButton = {
        ConfirmButton(stringResource(Res.string.ext_approve), Icons.Default.Check, {
            onDismiss()
            onApprove()
        })
    },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
)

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
