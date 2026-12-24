package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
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

/** Under this width of the supporting line, a text with no room beside the indicator goes under it. */
private val STACKED_LINE = 120.dp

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
 * With no [text] the indicator has the line to itself. On a very narrow card, or for a text to show [whole] on any, it has one over a text that would
 * be cut beside it.
 */
@Composable
fun ProgressLine(fraction: Float?, modifier: Modifier = Modifier, indeterminate: Boolean = false, whole: Boolean = false, text: (@Composable () -> Unit)? = null) {
    if (fraction == null && !indeterminate) {
        if (text != null) Box(modifier) { text() }
        return
    }
    val style = MaterialTheme.typography.bodySmall
    Layout({
        CardIndicator(fraction, indeterminate = indeterminate)
        if (text != null) Box { text() }
    }, modifier) { measurables, constraints ->
        val line = style.lineHeight.roundToPx()
        val height = 4.dp.roundToPx()
        val gap = Spacing.sm.roundToPx()
        val max = constraints.maxWidth
        val barWidth = (if (max >= WIDE_LINE.roundToPx()) WIDE_BAR else NARROW_BAR).roundToPx()
        val label = measurables.getOrNull(1)
        val beside = if (constraints.hasBoundedWidth) (max - barWidth - gap).coerceAtLeast(0) else max
        val stacked = label != null && (whole || max < STACKED_LINE.roundToPx()) && label.maxIntrinsicWidth(Constraints.Infinity) > beside
        val bar = measurables.first().measure(Constraints.fixed(if (stacked) max else barWidth, height))
        val words = label?.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = if (stacked) max else beside))
        if (stacked) {
            val space = Spacing.xs.roundToPx()
            val top = space + height + space
            layout(max, constraints.constrainHeight(top + (words?.height ?: 0))) {
                bar.placeRelative(0, space)
                words?.placeRelative(0, top)
            }
        } else {
            // why: the indicator stays by the first line of a text that takes two
            layout(constraints.constrainWidth(barWidth + (words?.let { gap + it.width } ?: 0)), constraints.constrainHeight(maxOf(line, words?.height ?: 0))) {
                bar.placeRelative(0, (line - height) / 2)
                words?.placeRelative(barWidth + gap, 0)
            }
        }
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
