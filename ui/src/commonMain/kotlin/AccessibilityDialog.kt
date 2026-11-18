package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.core.library.Animations
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.animations
import io.gitlab.marcosfariasdev.tyba.core.library.highContrast
import io.gitlab.marcosfariasdev.tyba.core.library.setAnimations
import io.gitlab.marcosfariasdev.tyba.core.library.setHighContrast
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AccessibilityAction(tint: Color = LocalContentColor.current) {
    val shell = LocalShell.current
    IconAction(Icons.Default.AccessibilityNew, stringResource(Res.string.a11y_open), { shell.accessibilityOpen = true }, tint = tint)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AccessibilityDialog(library: Library, onDismiss: () -> Unit) = BasicAlertDialog(onDismiss) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh, tonalElevation = 6.dp) {
        Column(Modifier.width(Sizes.layoutDialog).padding(Spacing.xl)) {
            Text(
                stringResource(Res.string.a11y_title), Modifier.padding(bottom = Spacing.lg).semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            AccessibilityControls(library)
            Box(Modifier.fillMaxWidth().padding(top = Spacing.lg), contentAlignment = Alignment.CenterEnd) {
                TextButton(onDismiss) { Text(stringResource(Res.string.common_done)) }
            }
        }
    }
}

@Composable
private fun animationLabels() = listOf(
    Animations.SYSTEM to stringResource(Res.string.a11y_animations_system),
    Animations.ON to stringResource(Res.string.a11y_animations_on),
    Animations.OFF to stringResource(Res.string.a11y_animations_off),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AccessibilityControls(library: Library) = Column(Modifier.fillMaxWidth()) {
    val scope = rememberCoroutineScope()
    val contrast by remember { library.highContrast() }.collectAsState(false)
    val animations by remember { library.animations() }.collectAsState(Animations.SYSTEM)
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .toggleable(contrast, role = Role.Switch) { on -> scope.launch { library.setHighContrast(on) } }
            .padding(vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.a11y_high_contrast), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(Res.string.a11y_high_contrast_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(contrast, null)
    }
    Text(stringResource(Res.string.a11y_animations), Modifier.padding(top = Spacing.xl, bottom = Spacing.sm), style = MaterialTheme.typography.titleSmall)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        val options = animationLabels()
        options.forEachIndexed { i, (a, label) ->
            ToggleButton(
                animations == a, { scope.launch { library.setAnimations(a) } }, Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) { Text(label, maxLines = 1) }
        }
    }
    Text(
        stringResource(Res.string.a11y_animations_hint), Modifier.padding(top = Spacing.sm),
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun AccessibilitySettings(library: Library, shown: SettingsSection?) {
    val scope = rememberCoroutineScope()
    val contrast by remember { library.highContrast() }.collectAsState(false)
    val animations by remember { library.animations() }.collectAsState(Animations.SYSTEM)
    Section(SettingsSection.ACCESSIBILITY, shown) {
        SwitchRow(stringResource(Res.string.a11y_high_contrast), stringResource(Res.string.a11y_high_contrast_hint), contrast) {
            scope.launch { library.setHighContrast(it) }
        }
        ChoiceRow(stringResource(Res.string.a11y_animations), stringResource(Res.string.a11y_animations_hint), animationLabels(), animations) {
            scope.launch { library.setAnimations(it) }
        }
    }
}
