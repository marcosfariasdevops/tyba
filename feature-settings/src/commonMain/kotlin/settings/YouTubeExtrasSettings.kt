package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.a11y_sr_color_option
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_bad_url
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_privacy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_reset
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_save
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.integrations_server
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.playback_ask
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.playback_ignore
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.ryd_privacy
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.segment_color
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.segment_color_default
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.segments_categories_hint
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.SponsorBlockCategories
import io.gitlab.marcosfariasdev.tyba.sharedlogic.integrations.pref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.SegmentAction
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentActionPref
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.segmentColorPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Section
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SwitchRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.landsOn
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentColor
import io.gitlab.marcosfariasdev.tyba.sharedui.core.segmentLabel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.player_skip
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// SponsorBlock's own palette first, so every default is one tap away
private val SWATCHES = SegmentCategory.entries.map { segmentColor(it) } + listOf(
    Color(0xFFFF5252),
    Color(0xFFFF9800),
    Color(0xFFFFFFFF),
    Color(0xFF9E9E9E),
    Color(0xFFE91E63),
)

private fun actionLabel(a: SegmentAction): StringResource = when (a) {
    SegmentAction.SKIP -> CoreRes.string.player_skip
    SegmentAction.ASK -> SettingsRes.string.playback_ask
    SegmentAction.IGNORE -> SettingsRes.string.playback_ignore
}

@Composable
private fun server(model: SettingsModel, s: IntegrationServer): String = remember(s) { model.integrationServer(s) }.collectAsStateWithLifecycle(s.default).value

/** Integrations & trackers › SponsorBlock, a page of its own. */
@Composable
fun SponsorBlockSection(model: SettingsModel, shown: SettingsSection?) {
    val sponsorBlock = rememberPref(model.prefs, IntegrationSwitch.SPONSORBLOCK.pref)
    // why: each service sends what it is asked about to its server, so its page says so first
    SettingNote(stringResource(SettingsRes.string.integrations_privacy))
    Section(SettingsSection.SPONSORBLOCK, shown) {
        SwitchRow(Setting.sponsorblockEnable, model.prefs)
        ServerField(stringResource(SettingsRes.string.integrations_server), server(model, IntegrationServer.SPONSORBLOCK), IntegrationServer.SPONSORBLOCK.default, sponsorBlock.value) {
            model.setIntegrationServer(IntegrationServer.SPONSORBLOCK, it)
        }
        SettingNote(stringResource(SettingsRes.string.segments_categories_hint))
        SegmentRows(model, SponsorBlockCategories)
    }
}

/** Integrations & trackers › DeArrow, a page of its own. */
@Composable
fun DeArrowSection(model: SettingsModel, shown: SettingsSection?) {
    val deArrow = rememberPref(model.prefs, IntegrationSwitch.DEARROW.pref)
    val deArrowThumbs = rememberPref(model.prefs, IntegrationSwitch.DEARROW_THUMBNAILS.pref)
    SettingNote(stringResource(SettingsRes.string.integrations_privacy))
    Section(SettingsSection.DEARROW, shown) {
        SwitchRow(Setting.dearrowEnable, model.prefs)
        SwitchRow(Setting.dearrowTitles, model.prefs, enabled = deArrow.value)
        SwitchRow(Setting.dearrowThumbnails, model.prefs, enabled = deArrow.value)
        SwitchRow(Setting.dearrowRandomFrame, model.prefs, enabled = deArrow.value && deArrowThumbs.value)
        ServerField(stringResource(SettingsRes.string.integrations_server), server(model, IntegrationServer.DEARROW), IntegrationServer.DEARROW.default, deArrow.value) {
            model.setIntegrationServer(IntegrationServer.DEARROW, it)
        }
        ServerField(stringResource(Setting.dearrowThumbnailServer.title), server(model, IntegrationServer.DEARROW_THUMBNAILS), IntegrationServer.DEARROW_THUMBNAILS.default, deArrow.value, Modifier.landsOn(Setting.dearrowThumbnailServer)) {
            model.setIntegrationServer(IntegrationServer.DEARROW_THUMBNAILS, it)
        }
    }
}

/** Integrations & trackers › Return YouTube Dislike, a page of its own. */
@Composable
fun RydSection(model: SettingsModel, shown: SettingsSection?) {
    val ryd = rememberPref(model.prefs, IntegrationSwitch.RYD.pref)
    SettingNote(stringResource(SettingsRes.string.integrations_privacy))
    Section(SettingsSection.RYD, shown) {
        SwitchRow(Setting.rydEnable, model.prefs)
        SettingNote(stringResource(SettingsRes.string.ryd_privacy))
        ServerField(stringResource(SettingsRes.string.integrations_server), server(model, IntegrationServer.RYD), IntegrationServer.RYD.default, ryd.value) {
            model.setIntegrationServer(IntegrationServer.RYD, it)
        }
    }
}

@Composable
fun SegmentRows(model: SettingsModel, categories: List<SegmentCategory>) {
    categories.forEach { c ->
        val label = stringResource(segmentLabel(c))
        val action = rememberPref(model.prefs, segmentActionPref(c))
        val color = rememberPref(model.prefs, segmentColorPref(c))
        SettingRow(label) {
            ColorButton(label, color.value?.let { Color(it) } ?: segmentColor(c)) { picked ->
                color.set(picked?.toArgb()?.toLong()?.and(0xFFFFFFFFL))
            }
            ActionPicker(action.value) { action.set(it) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorButton(category: String, color: Color, onPick: (Color?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val desc = stringResource(SettingsRes.string.segment_color, category)
    Box(Modifier.padding(end = Spacing.md)) {
        Swatch(color, Modifier.semantics { contentDescription = desc }) { open = true }
        DropdownMenu(open, { open = false }) {
            FlowRow(Modifier.width(224.dp).padding(Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SWATCHES.forEachIndexed { i, s ->
                    val d = stringResource(SettingsRes.string.a11y_sr_color_option, i + 1)
                    Swatch(
                        s,
                        Modifier.semantics {
                            contentDescription = d
                            selected = s == color
                        },
                        selected = s == color,
                    ) {
                        open = false
                        onPick(s)
                    }
                }
            }
            DropdownMenuItem({ Text(stringResource(SettingsRes.string.segment_color_default)) }, {
                open = false
                onPick(null)
            })
        }
    }
}

@Composable
// why: the colour dot is 28dp, the target around it Material's 48dp minimum
private fun Swatch(color: Color, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) = Box(
    modifier.minimumInteractiveComponentSize().clip(CircleShape).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
) {
    Box(Modifier.size(28.dp).background(color, CircleShape).border(if (selected) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

@Composable
private fun ActionPicker(selected: SegmentAction, onPick: (SegmentAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clickable(role = Role.DropdownList) { open = true }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(actionLabel(selected)), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.Default.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(open, { open = false }) {
            SegmentAction.entries.forEach { a ->
                DropdownMenuItem(
                    { Text(stringResource(actionLabel(a))) },
                    {
                        open = false
                        onPick(a)
                    },
                    leadingIcon = { if (a == selected) Icon(Icons.Default.Check, null) else Box(Modifier.size(24.dp)) },
                )
            }
        }
    }
}

/** A server URL field: Save applies it, Reset goes back to [default]. [onSave] returns false for a URL it refused. */
@Composable
fun ServerField(label: String, current: String, default: String, enabled: Boolean, modifier: Modifier = Modifier, onSave: suspend (String) -> Boolean) {
    val scope = rememberCoroutineScope()
    var text by remember(current) { mutableStateOf(current) }
    var bad by remember { mutableStateOf(false) }
    Column(modifier.groupTile().padding(horizontal = TileInset, vertical = Spacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                text,
                {
                    text = it
                    bad = false
                },
                Modifier.weight(1f),
                enabled,
                label = { Text(label) },
                singleLine = true,
                isError = bad,
                supportingText = if (bad) ({ Text(stringResource(SettingsRes.string.integrations_bad_url)) }) else null,
            )
            if (current != default) TextButton({ scope.launch { onSave("") } }, enabled = enabled) { Text(stringResource(SettingsRes.string.integrations_reset)) }
            FilledTonalButton({ scope.launch { bad = !onSave(text) } }, enabled = enabled && text.trim().trimEnd('/') != current) {
                Text(stringResource(SettingsRes.string.integrations_save))
            }
        }
    }
}
