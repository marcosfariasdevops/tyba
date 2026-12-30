package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_exported_channels
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.data_exported_left_out
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_exported
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_exported_not
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_not_exported_no_link
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_not_exported_no_source
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_not_exported_title
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExportedReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SubscriptionsExport
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MaskedText
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** What the export tells once its file is written: how many channels are in it, and how many subscriptions are not and why. */
suspend fun SubscriptionsExport.words(): String = listOfNotNull(
    getPluralString(SettingsRes.plurals.data_exported_channels, channels, channels),
    leftOut.takeIf { it > 0 }?.let { getString(SettingsRes.string.data_exported_left_out, it) },
).joinToString(". ")

/** What the export tells once its file is written; [MihonNotExportedDialog] lists the comics that are not in it. */
suspend fun MihonExport.words(): String = listOfNotNull(
    getPluralString(SettingsRes.plurals.mihon_exported, works, works),
    notExported.size.takeIf { it > 0 }?.let { getString(SettingsRes.string.mihon_exported_not, it) },
).joinToString(". ")

/** The comics a Mihon export left out, with why; the title of a blurred one is masked. */
@Composable
fun MihonNotExportedDialog(notExported: List<NotExported>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SettingsRes.string.mihon_not_exported_title)) },
        text = {
            LazyColumn(Modifier.testTag("mihon-export-list")) {
                items(notExported) { n ->
                    val reason = when (n.reason) {
                        NotExportedReason.NO_SOURCE -> SettingsRes.string.mihon_not_exported_no_source
                        NotExportedReason.NO_LINK -> SettingsRes.string.mihon_not_exported_no_link
                    }
                    ListItem(
                        { MaskedText(n.title, n.blurred) },
                        supportingContent = { Text(n.source + " · " + stringResource(reason)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
    )
}
