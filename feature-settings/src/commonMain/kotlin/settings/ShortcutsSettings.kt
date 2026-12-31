package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.SettingsRes
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_add
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_default
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_edit_help
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_fixed
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_needs_modifier
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_press
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_replace
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_reset
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_taken
import io.gitlab.marcosfariasdev.tyba.featuresettings.resources.shortcuts_taken_fixed
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Bind
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.FixedShortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeyCombo
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.KeyOwner
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Keymap
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.Shortcut
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutGroup
import io.gitlab.marcosfariasdev.tyba.sharedlogic.player.ShortcutsPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.GroupInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.IconAction
import io.gitlab.marcosfariasdev.tyba.sharedui.core.KeyRecording
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionHeader
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SectionScopeLine
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Setting
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingNote
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingRow
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsGroup
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsModel
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SettingsSection
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.TileInset
import io.gitlab.marcosfariasdev.tyba.sharedui.core.caps
import io.gitlab.marcosfariasdev.tyba.sharedui.core.group
import io.gitlab.marcosfariasdev.tyba.sharedui.core.groupTile
import io.gitlab.marcosfariasdev.tyba.sharedui.core.keyName
import io.gitlab.marcosfariasdev.tyba.sharedui.core.label
import io.gitlab.marcosfariasdev.tyba.sharedui.core.rememberPref
import io.gitlab.marcosfariasdev.tyba.sharedui.core.text
import io.gitlab.marcosfariasdev.tyba.sharedui.core.title
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_cancel
import io.gitlab.marcosfariasdev.tyba.uicore.resources.shortcuts_none
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The key being recorded: [index] in [shortcut]'s keys, or null for one to add. */
private data class Recording(val shortcut: Shortcut, val index: Int?)

/** A key that could not be given to [recording]'s action, and why. */
private data class Refusal(val recording: Recording, val combo: KeyCombo, val why: Bind)

private class Editor {
    var recording by mutableStateOf<Recording?>(null)
    var refusal by mutableStateOf<Refusal?>(null)
}

/** Settings › Appearance & accessibility › Keyboard shortcuts (desktop): every action with its keys; a key is recorded over, added, removed or reset in place. */
@Composable
fun ShortcutsSettings(model: SettingsModel, shown: SettingsSection?) {
    if (shown != null && shown != SettingsSection.SHORTCUTS) return
    val keymap = rememberPref(model.prefs, ShortcutsPref).value
    val scope = rememberCoroutineScope()
    val editor = remember { Editor() }
    val save: (Keymap) -> Unit = { scope.launch { model.prefs.set(ShortcutsPref, it) } }
    val recording = editor.recording != null
    DisposableEffect(recording) {
        KeyRecording.active = recording
        onDispose { KeyRecording.active = false }
    }

    SectionScopeLine(SettingsSection.SHORTCUTS)
    SettingNote(stringResource(SettingsRes.string.shortcuts_edit_help))
    SettingsGroup {
        SettingRow(
            Setting.shortcutsResetAll,
            modifier = Modifier.testTag("shortcuts-reset-all"),
            onClick = {
                editor.recording = null
                editor.refusal = null
                save(Keymap.Default)
            },
            enabled = !keymap.isUnchanged,
            leading = { Icon(Icons.Default.RestartAlt, null) },
        )
    }
    ShortcutGroup.entries.forEach { group ->
        SectionHeader(stringResource(group.title), inset = GroupInset)
        SettingsGroup {
            Shortcut.entries.filter { it.group == group }.forEach { s ->
                val defaults = s.defaults.joinToString(", ") { it.text() }
                SettingRow(
                    Setting.shortcuts.getValue(s),
                    hint = if (keymap.isDefault(s)) null else stringResource(SettingsRes.string.shortcuts_default, defaults.ifEmpty { stringResource(CoreRes.string.shortcuts_none) }),
                ) {
                    KeyChips(keymap, s, editor, save)
                    if (keymap.isDefault(s)) {
                        Spacer(Modifier.size(48.dp))
                    } else {
                        IconAction(Icons.Default.RestartAlt, stringResource(SettingsRes.string.shortcuts_reset, defaults), {
                            editor.refusal = null
                            save(keymap.reset(s))
                        }, tint = MaterialTheme.colorScheme.primary)
                    }
                }
                editor.refusal?.takeIf { it.recording.shortcut == s }?.let { RefusalBar(it, keymap, editor, save) }
            }
            FixedShortcutRows(group)
        }
    }
}

@Composable
private fun FixedShortcutRows(group: ShortcutGroup) {
    FixedShortcut.entries.filter { it.group == group }.forEach { f ->
        SettingRow(stringResource(f.label), stringResource(SettingsRes.string.shortcuts_fixed)) {
            if (f == FixedShortcut.JumpTo) {
                Text("0-9", style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace)
            } else {
                f.keys.forEach { KeyCap(it, null) }
            }
        }
    }
}

/** The keys of [shortcut], one cap each (the recorder in place of the one being recorded), then +. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyChips(keymap: Keymap, shortcut: Shortcut, editor: Editor, save: (Keymap) -> Unit) {
    FlowRow(
        Modifier.widthIn(max = 300.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.End),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        keymap.keys(shortcut).forEachIndexed { i, key ->
            if (editor.recording == Recording(shortcut, i)) {
                Recorder(keymap, editor, save)
            } else {
                KeyCap(key, {
                    editor.refusal = null
                    editor.recording = Recording(shortcut, i)
                }, Modifier.testTag("key-${shortcut.name}-$i"))
            }
        }
        if (editor.recording == Recording(shortcut, null)) {
            Recorder(keymap, editor, save)
        } else {
            val add = stringResource(SettingsRes.string.shortcuts_add)
            // why: the drawn box stays 28 dp; the touch target around it is the 48 dp minimum
            Box(
                Modifier.testTag("key-add-${shortcut.name}").sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(MaterialTheme.shapes.small)
                    .clickable(role = Role.Button, onClickLabel = add) {
                        editor.refusal = null
                        editor.recording = Recording(shortcut, null)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(28.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Add, add, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A key combination drawn as keycaps: Ctrl + K. */
@Composable
private fun KeyCap(combo: KeyCombo, onClick: (() -> Unit)?, modifier: Modifier = Modifier) = Row(
    modifier.clip(MaterialTheme.shapes.small).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(2.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(2.dp),
) {
    combo.caps().forEachIndexed { i, cap ->
        if (i > 0) Text("+", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            cap,
            Modifier.heightIn(min = 24.dp).clip(MaterialTheme.shapes.extraSmall).background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall).padding(horizontal = 7.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Takes the next key press: Esc cancels, Backspace removes the key being replaced, any other key (with its modifiers) is bound; leaving the field cancels. */
@Composable
private fun Recorder(keymap: Keymap, editor: Editor, save: (Keymap) -> Unit) {
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { val _ = runCatching { focus.requestFocus() } }
    Text(
        stringResource(SettingsRes.string.shortcuts_press),
        Modifier.testTag("key-recorder").semantics(mergeDescendants = true) {}.focusRequester(focus).onFocusChanged {
            if (it.isFocused) {
                focused = true
            } else if (focused) {
                editor.recording = null
            }
        }.focusable()
            .onPreviewKeyEvent { e ->
                // why: every key press is the recorder's while it waits, so none reaches a shortcut or the focused row
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent true
                val target = editor.recording ?: return@onPreviewKeyEvent true
                when (e.key) {
                    Key.Escape -> editor.recording = null

                    Key.Backspace -> {
                        editor.recording = null
                        if (target.index != null) save(keymap.remove(target.shortcut, target.index))
                    }

                    else -> {
                        val name = keyName(e) ?: return@onPreviewKeyEvent true
                        val combo = KeyCombo.of(name, e.isShiftPressed, e.isCtrlPressed, e.isAltPressed)
                        editor.recording = null
                        when (val r = keymap.bind(target.shortcut, target.index, combo)) {
                            is Bind.Bound -> save(r.keymap)
                            else -> editor.refusal = Refusal(target, combo, r)
                        }
                    }
                }
                true
            }
            .clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary).padding(horizontal = Spacing.sm, vertical = 4.dp),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onPrimary,
    )
}

@Composable
private fun RefusalBar(refusal: Refusal, keymap: Keymap, editor: Editor, save: (Keymap) -> Unit) {
    val owner = (refusal.why as? Bind.Taken)?.owner
    val text = when (owner) {
        is KeyOwner.Action -> stringResource(SettingsRes.string.shortcuts_taken, refusal.combo.text(), stringResource(owner.shortcut.label))
        is KeyOwner.Fixed -> stringResource(SettingsRes.string.shortcuts_taken_fixed, refusal.combo.text(), stringResource(owner.fixed.label))
        null -> stringResource(SettingsRes.string.shortcuts_needs_modifier)
    }
    Row(
        Modifier.groupTile().padding(start = TileInset, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs).testTag("shortcut-refusal"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Default.Warning, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
        Text(text, Modifier.weight(1f).padding(horizontal = Spacing.sm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        TextButton({ editor.refusal = null }) { Text(stringResource(CoreRes.string.common_cancel)) }
        if (owner is KeyOwner.Action) {
            FilledTonalButton({
                editor.refusal = null
                save(keymap.replace(refusal.recording.shortcut, refusal.recording.index, refusal.combo))
            }) { Text(stringResource(SettingsRes.string.shortcuts_replace)) }
        }
    }
}
