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
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mal_exported_anime
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mal_exported_manga
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mal_not_exported_anilist_only
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mal_not_exported_no_id
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mal_not_exported_same_id
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mal_not_exported_title
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_exported
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_exported_not
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_not_exported_no_link
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_not_exported_no_source
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.mihon_not_exported_title
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MalExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.MihonExport
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExported
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.NotExportedReason
import io.gitlab.marcosfariasdev.tyba.sharedlogic.backup.SubscriptionsExport
import io.gitlab.marcosfariasdev.tyba.sharedui.core.MaskedText
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import org.jetbrains.compose.resources.StringResource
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

/** What the export tells once its file is written; [MalNotExportedDialog] lists the works that are not in it. */
suspend fun MalExport.words(): String = listOfNotNull(
    getPluralString(if (comics) SettingsRes.plurals.mal_exported_manga else SettingsRes.plurals.mal_exported_anime, works, works),
    notExported.size.takeIf { it > 0 }?.let { getString(SettingsRes.string.mihon_exported_not, it) },
).joinToString(". ")

/** The comics a Mihon export left out, with why. */
@Composable
fun MihonNotExportedDialog(notExported: List<NotExported>, onDismiss: () -> Unit) = NotExportedDialog(SettingsRes.string.mihon_not_exported_title, "mihon-export-list", notExported, onDismiss)

/** The works a MyAnimeList export left out, with why. */
@Composable
fun MalNotExportedDialog(notExported: List<NotExported>, onDismiss: () -> Unit) = NotExportedDialog(SettingsRes.string.mal_not_exported_title, "mal-export-list", notExported, onDismiss)

// why: the title of a work the content gate blurs is masked
@Composable
private fun NotExportedDialog(title: StringResource, tag: String, notExported: List<NotExported>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            LazyColumn(Modifier.testTag(tag)) {
                items(notExported) { n ->
                    ListItem(
                        { MaskedText(n.title, n.blurred) },
                        supportingContent = { Text(n.source + " · " + stringResource(n.reason.words)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_close)) } },
    )
}

private val NotExportedReason.words: StringResource get() = when (this) {
    NotExportedReason.NO_SOURCE -> SettingsRes.string.mihon_not_exported_no_source
    NotExportedReason.NO_LINK -> SettingsRes.string.mihon_not_exported_no_link
    NotExportedReason.NO_MAL_ID -> SettingsRes.string.mal_not_exported_no_id
    NotExportedReason.ANILIST_ONLY -> SettingsRes.string.mal_not_exported_anilist_only
    NotExportedReason.SAME_MAL_ID -> SettingsRes.string.mal_not_exported_same_id
}
