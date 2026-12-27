package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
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
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_for
import io.gitlab.marcosfariasdev.tyba.uicore.resources.help_learn_more
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * A small outlined ? that goes right after [title] and opens [text], the longer explanation the one-line hint has no room for:
 * Material's persistent rich tooltip under it (title, text, caret; hovering or clicking the ? opens it, Escape or a tap outside closes it), or a bottom sheet with [title] on a compact touch window.
 * [learnMore], when given, adds a Learn more action that opens the dedicated page.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpButton(title: String, text: String, modifier: Modifier = Modifier, learnMore: (() -> Unit)? = null) {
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
                        action = learnMore?.let { go ->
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
                        if (learnMore != null) {
                            TextButton({
                                sheet = false
                                learnMore()
                            }, Modifier.align(Alignment.End).testTag("help-learn-more")) { Text(stringResource(CoreRes.string.help_learn_more)) }
                        }
                    }
                }
            }
        }
    }
}
