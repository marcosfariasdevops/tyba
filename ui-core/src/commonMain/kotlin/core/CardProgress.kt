package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.extensionapi.ContentType
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.Measure
import io.gitlab.marcosfariasdev.tyba.sharedlogic.item.measure
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.entry_time_left
import org.jetbrains.compose.resources.stringResource

// why: docs/ui.md, a card says how far it is in the line under its title, never over its artwork

private val NARROW_BAR = 40.dp
private val WIDE_BAR = 64.dp

/** From this width of the supporting line on, the indicator is the wide one. */
private val WIDE_LINE = 200.dp

private const val LIT_TRACK = 0.24f
private const val MINUTE = 60_000L

/** The [fraction] a card draws a bar for: only what is begun and not finished, else null. */
fun begunFraction(fraction: Float?, watched: Boolean = false): Float? = fraction?.takeIf { !watched && it > 0f && it < 1f }

/** What is left of a timed item [fraction] into its [lengthSeconds], at least a minute; null where the item is not timed or its length is unknown. */
fun remainingMillis(type: ContentType, lengthSeconds: Long?, fraction: Float?): Long? {
    if (type.measure != Measure.TIME || fraction == null || lengthSeconds == null || lengthSeconds <= 0) return null
    return (lengthSeconds * 1000 * (1.0 - fraction)).toLong().coerceAtLeast(MINUTE)
}

/** "25 min left" for [millis] still to go. */
@Composable
fun timeLeftText(millis: Long): String = stringResource(CoreRes.string.entry_time_left, watchTime(millis.coerceAtLeast(MINUTE)))

/**
 * A card's supporting line: Material's linear indicator before [text] while something is [fraction] begun or [indeterminate], else [text] alone.
 * With no [text] the indicator has the line to itself.
 */
@Composable
fun ProgressLine(fraction: Float?, modifier: Modifier = Modifier, indeterminate: Boolean = false, text: (@Composable () -> Unit)? = null) {
    if (fraction == null && !indeterminate) {
        if (text != null) Box(modifier) { text() }
        return
    }
    // why: the indicator stays by the first line of a text that takes two
    val line = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Box(Modifier.height(line), contentAlignment = Alignment.Center) { CardIndicator(fraction, Modifier.lineWide(), indeterminate) }
        if (text != null) Box(Modifier.weight(1f, fill = false)) { text() }
    }
}

/** The indicator of a [ProgressLine], for a card whose text needs its line whole: [modifier] gives it a line of its own. */
@Composable
fun CardIndicator(fraction: Float?, modifier: Modifier = Modifier, indeterminate: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    // why: on a lit row the usual track is the row's own colour
    val lit = LocalContentColor.current == scheme.onSecondaryContainer
    val color = if (lit) litAccent() else ProgressIndicatorDefaults.linearColor
    val track = when {
        lit -> LocalContentColor.current.copy(alpha = LIT_TRACK)

        // why: in high contrast the usual track is the indicator's own colour, so the bar would read as full
        ProgressIndicatorDefaults.linearTrackColor == color -> scheme.surfaceContainerHighest

        else -> ProgressIndicatorDefaults.linearTrackColor
    }
    if (indeterminate || fraction == null) {
        // why: nothing else says that the wait goes on, so this one keeps its semantics
        LinearProgressIndicator(modifier.testTag("card-progress"), color = color, trackColor = track)
    } else {
        // why: the card says how far it is in its words and description, so the bar is not said again
        LinearProgressIndicator({ fraction }, modifier.clearAndSetSemantics { testTag = "card-progress" }, color = color, trackColor = track)
    }
}

/** 4 dp high, and as wide as the line it starts allows. */
private fun Modifier.lineWide(): Modifier = layout { measurable, constraints ->
    val width = (if (constraints.maxWidth >= WIDE_LINE.roundToPx()) WIDE_BAR else NARROW_BAR).roundToPx()
    val placeable = measurable.measure(Constraints.fixed(width, 4.dp.roundToPx()))
    layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
}
