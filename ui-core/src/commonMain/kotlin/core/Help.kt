package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RichTooltip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.common_close
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_learn_more
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * A small outlined ? that goes right after [title] and opens [text], the longer explanation the one-line hint has no room for:
 * Material's persistent rich tooltip under it (title, text, caret; hovering or clicking the ? opens it, Escape or a tap outside closes it), or a bottom sheet with [title] on a compact touch window.
 * [learnMore], when given, adds a Learn more action that opens the dedicated page; [details], when given, is the long text that Learn more shows instead, so
 * the card stays a couple of lines.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpButton(title: String, text: String, modifier: Modifier = Modifier, details: String? = null, learnMore: (() -> Unit)? = null) {
    var reading by remember { mutableStateOf(false) }
    // why: [details] is a long text for this button alone, so Learn more opens it in a dialog; [learnMore] is a page of the app
    val more: (() -> Unit)? = if (details != null) ({ reading = true }) else learnMore
    val label = stringResource(CoreRes.string.help_for, title)
    // why: a rich tooltip is anchored beside a pointer or a long press; on a compact touch window a tap has to reach the text, so Material's bottom sheet carries it there. A desktop window narrower than medium still has a pointer, so it keeps the tooltip.
    val tooltip = LocalDesktop.current || LocalShell.current.window.atLeastMedium
    val tip = rememberTooltipState(isPersistent = true)
    val scope = rememberCoroutineScope()
    var sheet by remember { mutableStateOf(false) }
    val icon = Modifier.clip(CircleShape).semantics { contentDescription = label }.testTag("help").padding(2.dp).size(18.dp)
    Box(modifier) {
        if (tooltip) {
            TooltipBox(
                TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
                tooltip = {
                    RichTooltip(
                        Modifier.testTag("help-text"),
                        title = { Text(title) },
                        action = more?.let { go ->
                            {
                                TextButton({
                                    scope.launch { tip.dismiss() }
                                    go()
                                }, Modifier.testTag("help-learn-more")) { Text(stringResource(CoreRes.string.help_learn_more)) }
                            }
                        },
                        caretShape = TooltipDefaults.caretShape(),
                    ) { Text(text) }
                },
                state = tip,
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.HelpOutline,
                    null,
                    Modifier.clip(CircleShape).clickable(role = Role.Button) { scope.launch { tip.show() } }.then(icon),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Icon(
                Icons.AutoMirrored.Outlined.HelpOutline,
                null,
                Modifier.clip(CircleShape).clickable(role = Role.Button) { sheet = true }.then(icon),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sheet) {
                ModalBottomSheet({ sheet = false }) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.xl).padding(bottom = Spacing.xxl).testTag("help-text"), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        Text(text, style = MaterialTheme.typography.bodyLarge)
                        if (more != null) {
                            TextButton({
                                sheet = false
                                more()
                            }, Modifier.align(Alignment.End).testTag("help-learn-more")) { Text(stringResource(CoreRes.string.help_learn_more)) }
                        }
                    }
                }
            }
        }
        if (reading && details != null) HelpDetails(title, details) { reading = false }
    }
}

/** The long explanation behind a help card's Learn more: a dialog with its own scroll. */
@Composable
private fun HelpDetails(title: String, text: String, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onDismiss, Modifier.testTag("help-details-close")) { Text(stringResource(CoreRes.string.common_close)) } },
    modifier = Modifier.testTag("help-details"),
    title = { Text(title) },
    text = { Text(text, Modifier.verticalScroll(rememberScrollState())) },
)
