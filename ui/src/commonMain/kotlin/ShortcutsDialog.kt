package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val AppKeys: List<Pair<String, StringResource>> = listOf(
    "Ctrl+Q" to Res.string.shortcuts_quit,
    "Ctrl+W" to Res.string.shortcuts_close_window,
    "Ctrl+," to Res.string.shortcuts_settings,
    "Ctrl+1" to Res.string.shortcuts_feed,
    "Ctrl+2" to Res.string.shortcuts_library,
    "Ctrl+3" to Res.string.shortcuts_browse,
    "Ctrl+K" to Res.string.shortcuts_search,
    "Ctrl+L" to Res.string.shortcuts_lock,
    "Ctrl+R, F5" to Res.string.shortcuts_refresh,
    "Ctrl+Shift+P" to Res.string.shortcuts_pip,
    "Ctrl+Shift+M" to Res.string.shortcuts_miniplayer,
    "?, Ctrl+/" to Res.string.shortcuts_help,
)

private val PlayerKeys: List<Pair<String, StringResource>> = listOf(
    "Space, K" to Res.string.shortcuts_play,
    "J, L" to Res.string.shortcuts_seek10,
    "←, →" to Res.string.shortcuts_seek5,
    "↑, ↓" to Res.string.shortcuts_volume,
    "F" to Res.string.shortcuts_fullscreen,
    "T" to Res.string.shortcuts_theater,
    "M" to Res.string.shortcuts_mute,
    "C" to Res.string.shortcuts_subtitles,
    ", ." to Res.string.shortcuts_frame,
    "Shift+, Shift+." to Res.string.shortcuts_speed,
    "Shift+N, Shift+P" to Res.string.shortcuts_skip,
    "I" to Res.string.shortcuts_stats,
    "B" to Res.string.shortcuts_bookmark,
    "0-9" to Res.string.shortcuts_fraction,
    "Ctrl+S" to Res.string.shortcuts_screenshot,
    "Esc" to Res.string.shortcuts_leave,
)

/** Every app and player shortcut, grouped; keep it in step with [io.gitlab.marcosfariasdev.tyba.core.player.appShortcutFor] and `shortcutFor`. */
@Composable
internal fun ShortcutsDialog(onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { ConfirmButton(stringResource(Res.string.shortcuts_close), Icons.Default.Close, onDismiss) },
    title = { Text(stringResource(Res.string.shortcuts_title)) },
    text = {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            ShortcutGroup(stringResource(Res.string.shortcuts_group_app), AppKeys)
            ShortcutGroup(stringResource(Res.string.shortcuts_group_player), PlayerKeys)
        }
    },
)

@Composable
private fun ShortcutGroup(title: String, entries: List<Pair<String, StringResource>>) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    for ((keys, label) in entries) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(keys, Modifier.width(150.dp), style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
    }
}
