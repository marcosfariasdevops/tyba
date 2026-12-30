package io.gitlab.marcosfariasdev.tyba.sharedui.extension

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.InstallResult
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.PuzzleIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_browser
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_browser_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_cookies
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_later
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_reach
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_reach_new
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_read
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_approve_update
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_install
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_manual_warning
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_no_addresses
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_update
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.ext_use_browser_about
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import org.jetbrains.compose.resources.stringResource

/**
 * Asks the person to approve what [asked] says an extension wants: the addresses it may reach and the hidden browser. An update from a repo
 * asks only for what is new and says so; an [unsigned] install warns first, names its version and lists everything each time.
 */
@Composable
internal fun ApproveInstallDialog(asked: InstallResult.NeedsApproval, unsigned: Boolean, onApprove: () -> Unit, onDismiss: () -> Unit) {
    val m = asked.manifest
    val name = if (unsigned) "${m.name} ${m.version}" else m.name
    val onlyNew = asked.isUpdate && !unsigned
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("ext-approve"),
        icon = { Icon(PuzzleIcon, null) },
        title = { Text(stringResource(if (asked.isUpdate) Res.string.ext_approve_update else Res.string.ext_approve_install, name), Modifier.semantics { heading() }, textAlign = TextAlign.Center) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (unsigned) Text(stringResource(Res.string.ext_manual_warning), Modifier.padding(bottom = Spacing.lg), color = MaterialTheme.colorScheme.error)
                if (asked.domains.isNotEmpty() || !onlyNew) {
                    DialogHeading(stringResource(if (onlyNew) Res.string.ext_approve_reach_new else Res.string.ext_approve_reach), top = Spacing.xs)
                    if (asked.domains.isEmpty()) Text(stringResource(Res.string.ext_no_addresses), color = muted)
                    asked.domains.sorted().forEach { Text(it, color = MaterialTheme.colorScheme.onSurface) }
                }
                if (asked.hiddenBrowser) {
                    DialogHeading(stringResource(if (onlyNew) Res.string.ext_approve_browser_new else Res.string.ext_approve_browser))
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Ability(Icons.Outlined.Public, stringResource(Res.string.ext_use_browser_about))
                        Ability(Icons.Outlined.Key, stringResource(Res.string.ext_approve_cookies))
                        Ability(Icons.AutoMirrored.Outlined.Article, stringResource(Res.string.ext_approve_read))
                    }
                    Text(stringResource(Res.string.ext_approve_later), Modifier.padding(top = Spacing.lg), color = muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(if (asked.isUpdate) Res.string.ext_update else Res.string.ext_install), Icons.Default.FileDownload, onApprove, Modifier.testTag("ext-approve-confirm")) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

/** One thing the hidden browser lets the extension do. */
@Composable
private fun Ability(icon: ImageVector, text: String) = Row(horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
}
