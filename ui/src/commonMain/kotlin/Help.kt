package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * A small outlined ? that goes right after [title] and opens [text], the longer explanation the one-line hint has no room for:
 * a plain card under it on the desktop, a bottom sheet with [title] on Android.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HelpButton(title: String, text: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    val label = stringResource(Res.string.help_for, title)
    Box(modifier) {
        Icon(
            Icons.AutoMirrored.Outlined.HelpOutline, null,
            Modifier.clip(CircleShape).clickable(role = Role.Button) { open = !open }.semantics { contentDescription = label }.testTag("help").padding(2.dp).size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (open) {
            if (LocalDesktop.current) HelpPopover(text) { open = false }
            else ModalBottomSheet({ open = false }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.xxl).testTag("help-text"), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    Text(text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
private fun HelpPopover(text: String, onDismiss: () -> Unit) {
    val gap = with(LocalDensity.current) { Spacing.xs.roundToPx() }
    val below = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                // why: centred under the ?, but kept inside the window when the ? sits near an edge
                val x = (anchorBounds.center.x - popupContentSize.width / 2).coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap))
                return IntOffset(x, anchorBounds.bottom + gap)
            }
        }
    }
    Popup(below, onDismiss, properties = PopupProperties(focusable = true, dismissOnClickOutside = true)) {
        val shape = MaterialTheme.shapes.medium
        Surface(Modifier.widthIn(max = 320.dp).shadow(6.dp, shape).testTag("help-text"), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Text(text, Modifier.padding(Spacing.md), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
