package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.core.LocalShell
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.core.windowMargin

/**
 * One step of connecting an account. When [wide], [aside] sits beside a card with the [fields] and the [actions]; else all in one column, with
 * the [actions] at its end and at the window's when there is room. It scrolls whole.
 */
@Composable
internal fun StepLayout(wide: Boolean, actions: @Composable ColumnScope.() -> Unit, aside: @Composable ColumnScope.() -> Unit, fields: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val height = maxHeight
    val margin = LocalShell.current.window.windowMargin
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = margin), Alignment.TopCenter) {
        if (wide) {
            Row(Modifier.heightIn(min = height).padding(vertical = Spacing.xl), Arrangement.spacedBy(Spacing.xxl * 2), Alignment.CenterVertically) {
                Column(Modifier.weight(1f, fill = false).widthIn(max = AsideWidth), Arrangement.spacedBy(Spacing.xl), content = aside)
                Surface(Modifier.width(CardWidth), MaterialTheme.shapes.extraLarge, MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(CardInset), Arrangement.spacedBy(Spacing.xl)) {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg), content = fields)
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm), content = actions)
                    }
                }
            }
        } else {
            Column(Modifier.widthIn(max = CardWidth).heightIn(min = height).padding(vertical = Spacing.lg), Arrangement.SpaceBetween) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xl)) {
                    aside()
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg), content = fields)
                }
                Column(Modifier.padding(top = Spacing.xl), Arrangement.spacedBy(Spacing.sm), content = actions)
            }
        }
    }
}

private val AsideWidth = 440.dp
private val CardWidth = 448.dp
private val CardInset = 40.dp
private val NumberSize = 32.dp

/** The step's own title and text. */
@Composable
internal fun StepHeading(title: String, text: String) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A short text under the fields, read out when it appears. */
@Composable
internal fun StepNote(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) = Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodySmall, color = color)

/** Something to do outside the app, the [number]th in its list, with what it needs in [content]. */
@Composable
internal fun NumberedStep(number: Int, title: String, hint: String, content: @Composable ColumnScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Spacing.lg)) {
    Surface(Modifier.size(NumberSize).clearAndSetSemantics {}, CircleShape, MaterialTheme.colorScheme.secondaryContainer) {
        Box(contentAlignment = Alignment.Center) { Text(number.toString(), style = MaterialTheme.typography.labelLarge) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}
