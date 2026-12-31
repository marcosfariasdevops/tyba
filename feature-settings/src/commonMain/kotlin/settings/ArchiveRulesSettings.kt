package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_action_archive
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_action_audio
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_action_max
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_action_max_pick
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_action_never
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_any
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_any_length
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_delete
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_dialog
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_down
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_edit
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_everything
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_length
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_longer_h
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_longer_min
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_source
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_then
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_type
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.dlset_rules_up
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.InstalledExtension
import io.gitlab.marcosfariasdev.tyba.sharedlogic.database.RSS_SOURCE
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ARCHIVE_HEIGHTS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ARCHIVE_LENGTH_STOPS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRule
import io.gitlab.marcosfariasdev.tyba.sharedlogic.download.ArchiveRulesPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.archivable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ActionRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.ConfirmButton
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TrailingIcon
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberInstalledExtensions
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sliderAt
import io.gitlab.marcosfariasdev.tyba.sharedui.core.sourceLabel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.typeLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_save
import org.jetbrains.compose.resources.stringResource

private val RULE_TYPES = ContentType.entries.filter { it.archivable }

/** The archive rules of ADR 0010, in order, with their editor. */
@Composable
fun ArchiveRulesSettings(model: SettingsModel, enabled: Boolean) {
    val rules = rememberPref(model.prefs, ArchiveRulesPref)
    val extensions = rememberInstalledExtensions(model).orEmpty()
    var editing by remember { mutableStateOf<Pair<Int, ArchiveRule>?>(null) }
    val list = rules.value
    fun move(i: Int, by: Int) = rules.set(list.toMutableList().apply { add(i + by, removeAt(i)) })

    ActionRow(Setting.dlsetRules, stringResource(SettingsRes.string.dlset_rules_add), enabled = enabled) { editing = -1 to ArchiveRule() }
    list.forEachIndexed { i, r ->
        SettingRow(ruleSummary(r, extensions), enabled = enabled) {
            if (i > 0) IconAction(Icons.Default.ArrowUpward, stringResource(SettingsRes.string.dlset_rules_up), { move(i, -1) }, enabled = enabled)
            if (i < list.lastIndex) IconAction(Icons.Default.ArrowDownward, stringResource(SettingsRes.string.dlset_rules_down), { move(i, 1) }, enabled = enabled)
            IconAction(Icons.Default.Edit, stringResource(SettingsRes.string.dlset_rules_edit), { editing = i to r }, enabled = enabled)
            IconAction(Icons.Default.Close, stringResource(SettingsRes.string.dlset_rules_delete), { rules.set(list.filterIndexed { j, _ -> j != i }) }, TrailingIcon, enabled = enabled)
        }
    }
    editing?.let { (i, r) ->
        RuleDialog(r, extensions, onDismiss = { editing = null }) { saved ->
            rules.set(if (i < 0) list + saved else list.mapIndexed { j, old -> if (j == i) saved else old })
            editing = null
        }
    }
}

@Composable
private fun lengthLabel(seconds: Long?): String = when {
    seconds == null -> stringResource(SettingsRes.string.dlset_rules_any_length)
    seconds < 3600 -> stringResource(SettingsRes.string.dlset_rules_longer_min, seconds / 60)
    else -> stringResource(SettingsRes.string.dlset_rules_longer_h, seconds / 3600)
}

@Composable
private fun actionLabel(r: ArchiveRule): String = when (r.action) {
    ArchiveAction.ARCHIVE -> stringResource(SettingsRes.string.dlset_rules_action_archive)
    ArchiveAction.NEVER -> stringResource(SettingsRes.string.dlset_rules_action_never)
    ArchiveAction.AUDIO_ONLY -> stringResource(SettingsRes.string.dlset_rules_action_audio)
    ArchiveAction.MAX_QUALITY -> stringResource(SettingsRes.string.dlset_rules_action_max, r.maxHeight ?: ARCHIVE_HEIGHTS.first())
}

@Composable
private fun ruleSummary(r: ArchiveRule, extensions: List<InstalledExtension>): String {
    val parts = listOfNotNull(
        r.source?.let { sourceLabel(it, extensions) },
        r.type?.let { stringResource(typeLabel(it)) },
        r.longerThanSeconds?.let { lengthLabel(it) },
    ).ifEmpty { listOf(stringResource(SettingsRes.string.dlset_rules_everything)) }
    return parts.joinToString(" · ") + " → " + actionLabel(r)
}

@Composable
private fun RuleDialog(initial: ArchiveRule, extensions: List<InstalledExtension>, onDismiss: () -> Unit, onSave: (ArchiveRule) -> Unit) {
    var r by remember { mutableStateOf(initial) }
    val sources = extensions.map { it.id } + RSS_SOURCE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(SettingsRes.string.dlset_rules_dialog)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Label(stringResource(SettingsRes.string.dlset_rules_source))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(r.source == null, { r = r.copy(source = null) }, { Text(stringResource(SettingsRes.string.dlset_rules_any)) })
                    for (s in (sources + listOfNotNull(r.source)).distinct()) FilterChip(r.source == s, { r = r.copy(source = s) }, { Text(sourceLabel(s, extensions)) })
                }
                Label(stringResource(SettingsRes.string.dlset_rules_type))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    FilterChip(r.type == null, { r = r.copy(type = null) }, { Text(stringResource(SettingsRes.string.dlset_rules_any)) })
                    for (t in RULE_TYPES) FilterChip(r.type == t, { r = r.copy(type = t) }, { Text(stringResource(typeLabel(t))) })
                }
                Label(stringResource(SettingsRes.string.dlset_rules_length) + ": " + lengthLabel(r.longerThanSeconds))
                Slider(
                    sliderAt(ARCHIVE_LENGTH_STOPS.indexOf(r.longerThanSeconds).coerceAtLeast(0).toFloat(), 0f..ARCHIVE_LENGTH_STOPS.lastIndex.toFloat(), ARCHIVE_LENGTH_STOPS.size - 2),
                    { r = r.copy(longerThanSeconds = ARCHIVE_LENGTH_STOPS[it.toInt().coerceIn(ARCHIVE_LENGTH_STOPS.indices)]) },
                )
                Label(stringResource(SettingsRes.string.dlset_rules_then))
                for (a in ArchiveAction.entries) {
                    val shown = r.copy(action = a, maxHeight = if (a == ArchiveAction.MAX_QUALITY) r.maxHeight ?: ARCHIVE_HEIGHTS[1] else r.maxHeight)
                    Row(
                        Modifier.fillMaxWidth().selectable(r.action == a, role = Role.RadioButton) { r = shown },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(r.action == a, null)
                        Text(if (a == ArchiveAction.MAX_QUALITY) stringResource(SettingsRes.string.dlset_rules_action_max_pick) else actionLabel(shown), Modifier.padding(start = Spacing.sm))
                    }
                }
                if (r.action == ArchiveAction.MAX_QUALITY) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        for (h in ARCHIVE_HEIGHTS) FilterChip(r.maxHeight == h, { r = r.copy(maxHeight = h) }, { Text("${h}p") })
                    }
                }
            }
        },
        confirmButton = { ConfirmButton(stringResource(CoreRes.string.common_save), Icons.Default.Check, { onSave(r.copy(maxHeight = r.maxHeight.takeIf { r.action == ArchiveAction.MAX_QUALITY })) }) },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreRes.string.common_cancel)) } },
    )
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
