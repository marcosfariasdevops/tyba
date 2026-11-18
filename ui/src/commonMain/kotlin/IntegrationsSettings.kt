package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationServer
import io.gitlab.marcosfariasdev.tyba.core.integrations.IntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.integrations.integrationServer
import io.gitlab.marcosfariasdev.tyba.core.integrations.integrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.integrations.setIntegrationServer
import io.gitlab.marcosfariasdev.tyba.core.integrations.setIntegrationSwitch
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.player.SegmentAction
import io.gitlab.marcosfariasdev.tyba.core.player.segmentActions
import io.gitlab.marcosfariasdev.tyba.core.player.segmentColors
import io.gitlab.marcosfariasdev.tyba.core.player.setSegmentAction
import io.gitlab.marcosfariasdev.tyba.core.player.setSegmentColor
import io.gitlab.marcosfariasdev.tyba.extensionapi.SegmentCategory
import io.gitlab.marcosfariasdev.tyba.ui.player.segmentColor
import io.gitlab.marcosfariasdev.tyba.ui.player.segmentLabel
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// SponsorBlock's own palette first, so every default is one tap away
private val SWATCHES = SegmentCategory.entries.map { segmentColor(it) } + listOf(
    Color(0xFFFF5252), Color(0xFFFF9800), Color(0xFFFFFFFF), Color(0xFF9E9E9E), Color(0xFFE91E63),
)

private fun actionLabel(a: SegmentAction): StringResource = when (a) {
    SegmentAction.SKIP -> Res.string.player_skip
    SegmentAction.ASK -> Res.string.playback_ask
    SegmentAction.IGNORE -> Res.string.playback_ignore
}

@Composable
internal fun IntegrationsSettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    @Composable fun switch(s: IntegrationSwitch) = remember(s) { library.integrationSwitch(s) }.collectAsState(s.default).value
    @Composable fun server(s: IntegrationServer) = remember(s) { library.integrationServer(s) }.collectAsState(s.default).value
    val sponsorBlock = switch(IntegrationSwitch.SPONSORBLOCK)
    val deArrow = switch(IntegrationSwitch.DEARROW)
    val ryd = switch(IntegrationSwitch.RYD)

    // why: the note applies to both services, so it heads whichever page shows them
    SettingNote(stringResource(Res.string.integrations_privacy))

    Section(SettingsSection.SPONSORBLOCK, shown) {
        SwitchRow(stringResource(Res.string.sponsorblock_enable), stringResource(Res.string.sponsorblock_enable_hint), sponsorBlock) {
            scope.launch { library.setIntegrationSwitch(IntegrationSwitch.SPONSORBLOCK, it) }
        }
        ServerField(stringResource(Res.string.integrations_server), server(IntegrationServer.SPONSORBLOCK), IntegrationServer.SPONSORBLOCK.default, sponsorBlock) {
            library.setIntegrationServer(IntegrationServer.SPONSORBLOCK, it)
        }
        SettingNote(stringResource(Res.string.segments_categories_hint))
        SegmentRows(library)
    }

    Section(SettingsSection.DEARROW, shown) {
        SwitchRow(stringResource(Res.string.dearrow_enable), stringResource(Res.string.dearrow_enable_hint), deArrow) {
            scope.launch { library.setIntegrationSwitch(IntegrationSwitch.DEARROW, it) }
        }
        SwitchRow(stringResource(Res.string.dearrow_titles), checked = switch(IntegrationSwitch.DEARROW_TITLES), enabled = deArrow) {
            scope.launch { library.setIntegrationSwitch(IntegrationSwitch.DEARROW_TITLES, it) }
        }
        SwitchRow(stringResource(Res.string.dearrow_thumbnails), checked = switch(IntegrationSwitch.DEARROW_THUMBNAILS), enabled = deArrow) {
            scope.launch { library.setIntegrationSwitch(IntegrationSwitch.DEARROW_THUMBNAILS, it) }
        }
        ServerField(stringResource(Res.string.integrations_server), server(IntegrationServer.DEARROW), IntegrationServer.DEARROW.default, deArrow) {
            library.setIntegrationServer(IntegrationServer.DEARROW, it)
        }
        ServerField(stringResource(Res.string.dearrow_thumbnail_server), server(IntegrationServer.DEARROW_THUMBNAILS), IntegrationServer.DEARROW_THUMBNAILS.default, deArrow) {
            library.setIntegrationServer(IntegrationServer.DEARROW_THUMBNAILS, it)
        }
    }

    Section(SettingsSection.RYD, shown) {
        SwitchRow(stringResource(Res.string.ryd_enable), stringResource(Res.string.ryd_enable_hint), ryd) {
            scope.launch { library.setIntegrationSwitch(IntegrationSwitch.RYD, it) }
        }
        SettingNote(stringResource(Res.string.ryd_privacy))
        ServerField(stringResource(Res.string.integrations_server), server(IntegrationServer.RYD), IntegrationServer.RYD.default, ryd) {
            library.setIntegrationServer(IntegrationServer.RYD, it)
        }
    }
}

@Composable
private fun SegmentRows(library: Library) {
    val scope = rememberCoroutineScope()
    val actions by remember { library.segmentActions() }.collectAsState(emptyMap())
    val colors by remember { library.segmentColors() }.collectAsState(emptyMap())
    SegmentCategory.entries.forEach { c ->
        val label = stringResource(segmentLabel(c))
        SettingRow(label) {
            ColorButton(label, colors[c]?.let { Color(it) } ?: segmentColor(c)) { picked ->
                scope.launch { library.setSegmentColor(c, picked?.toArgb()?.toLong()?.and(0xFFFFFFFFL)) }
            }
            ActionPicker(actions[c] ?: SegmentAction.SKIP) { scope.launch { library.setSegmentAction(c, it) } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorButton(category: String, color: Color, onPick: (Color?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val desc = stringResource(Res.string.segment_color, category)
    Box(Modifier.padding(end = Spacing.md)) {
        Swatch(color, Modifier.semantics { contentDescription = desc }) { open = true }
        DropdownMenu(open, { open = false }) {
            FlowRow(Modifier.width(200.dp).padding(Spacing.sm), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SWATCHES.forEachIndexed { i, s -> val d = stringResource(Res.string.a11y_sr_color_option, i + 1); Swatch(s, Modifier.semantics { contentDescription = d; selected = s == color }, selected = s == color) { open = false; onPick(s) } }
            }
            DropdownMenuItem({ Text(stringResource(Res.string.segment_color_default)) }, { open = false; onPick(null) })
        }
    }
}

@Composable
private fun Swatch(color: Color, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) = Box(
    modifier.size(28.dp).background(color, CircleShape)
        .border(if (selected) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
        .clickable(role = Role.Button, onClick = onClick),
)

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
                    { Text(stringResource(actionLabel(a))) }, { open = false; onPick(a) },
                    leadingIcon = { if (a == selected) Icon(Icons.Default.Check, null) else Box(Modifier.size(24.dp)) },
                )
            }
        }
    }
}

/** A server URL field: Save applies it, Reset goes back to [default]. [onSave] returns false for a URL it refused. */
@Composable
private fun ServerField(label: String, current: String, default: String, enabled: Boolean, onSave: suspend (String) -> Boolean) {
    val scope = rememberCoroutineScope()
    var text by remember(current) { mutableStateOf(current) }
    var bad by remember { mutableStateOf(false) }
    Column(Modifier.groupTile().padding(horizontal = Spacing.gutter, vertical = Spacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                text, { text = it; bad = false }, Modifier.weight(1f), enabled, label = { Text(label) }, singleLine = true, isError = bad,
                supportingText = if (bad) ({ Text(stringResource(Res.string.integrations_bad_url)) }) else null,
            )
            if (current != default) TextButton({ scope.launch { onSave("") } }, enabled = enabled) { Text(stringResource(Res.string.integrations_reset)) }
            FilledTonalButton({ scope.launch { bad = !onSave(text) } }, enabled = enabled && text.trim().trimEnd('/') != current) {
                Text(stringResource(Res.string.integrations_save))
            }
        }
    }
}
