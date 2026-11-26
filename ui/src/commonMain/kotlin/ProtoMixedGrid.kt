package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// PROTOTYPE (proto/mixed-grid): how a grid that mixes 2:3 comics with 16:9 videos keeps its rows even. Not for merge.
public object ProtoMixed {
    public var variant: Int by mutableIntStateOf(0)
    public val names: List<String> = listOf(
        "Original", "A · break by type", "B · same height", "C · break + half width", "D · comic strip", "E · 16:9 frame", "F · cover beside, frame height", "G · cover beside, card height",
    )
}

/** Cells per column of the grid: B splits a column into 8 (video 8, comic 3), C into 2 (video 2, comic 1). */
internal fun protoFactor(layout: GridLayout): Int = if (layout.list) 1 else when (ProtoMixed.variant) { 2 -> 8; 3 -> 2; else -> 1 }

private fun narrow(layout: GridLayout, f: Float) = GridLayout(layout.density, layout.width * f, fixedColumns = layout.columns)

private fun <T> runs(rows: List<T>, comic: (T) -> Boolean): List<Pair<Boolean, List<T>>> {
    val out = mutableListOf<Pair<Boolean, MutableList<T>>>()
    rows.forEach { r -> val c = comic(r); if (out.lastOrNull()?.first == c) out.last().second.add(r) else out.add(c to mutableListOf(r)) }
    return out
}

/** [entry] draws one item with the layout, portrait and framed flags the variant picks. */
internal fun <T> LazyGridScope.protoMixedItems(
    rows: List<T>, layout: GridLayout, keyOf: (T) -> String, comic: (T) -> Boolean,
    entry: @Composable (T, GridLayout, Boolean, Boolean, Int) -> Unit,
) {
    when (if (layout.list) 0 else ProtoMixed.variant) {
        1, 3 -> {
            val half = ProtoMixed.variant == 3
            val small = if (half) narrow(layout, 0.5f) else layout
            runs(rows, comic).forEachIndexed { i, (isComic, run) ->
                if (i > 0) item(key = "break/" + keyOf(run.first()), span = { GridItemSpan(maxCurrentLineSpan) }, contentType = "break") {}
                items(run, key = keyOf, span = { GridItemSpan(if (half && !isComic) 2 else 1) }, contentType = { "item" }) {
                    entry(it, if (isComic) small else layout, isComic, false, 0)
                }
            }
        }
        2 -> {
            val small = narrow(layout, 3f / 8f)
            items(rows, key = keyOf, span = { GridItemSpan(if (comic(it)) 3 else 8) }, contentType = { "item" }) {
                if (comic(it)) entry(it, small, true, false, 0) else entry(it, layout, false, false, 0)
            }
        }
        4 -> runs(rows, comic).forEach { (isComic, run) ->
            if (!isComic) items(run, key = keyOf, contentType = { "item" }) { entry(it, layout, false, false, 0) }
            else item(key = "strip/" + keyOf(run.first()), span = { GridItemSpan(maxLineSpan) }, contentType = "strip") {
                // why: the covers are as tall as a video's frame, so the strip is a row like the others
                val cell = layout.width / layout.columns
                val cardW = (cell - Spacing.sm * 2) * (9f / 16f * PORTRAIT_ASPECT) + Spacing.sm * 2
                val one = GridLayout(layout.density, cardW, fixedColumns = 1)
                LazyRow { items(run, key = keyOf) { Box(Modifier.width(cardW)) { entry(it, one, true, false, 0) } } }
            }
        }
        5 -> items(rows, key = keyOf, contentType = { "item" }) { entry(it, layout, false, comic(it), 0) }
        6, 7 -> items(rows, key = keyOf, contentType = { "item" }) { entry(it, layout, comic(it), false, if (comic(it)) ProtoMixed.variant - 5 else 0) }
        else -> items(rows, key = keyOf, contentType = { "item" }) { entry(it, layout, comic(it), false, 0) }
    }
}

@Composable
internal fun ProtoMixedSwitcher(modifier: Modifier) {
    Surface(modifier.padding(Spacing.lg).shadow(8.dp, CircleShape), shape = CircleShape, color = Color(0xFFFFD54F), contentColor = Color.Black) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val n = ProtoMixed.names.size
            IconButton({ ProtoMixed.variant = (ProtoMixed.variant + n - 1) % n }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous variant") }
            Text("PROTO " + ProtoMixed.names[ProtoMixed.variant], style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            IconButton({ ProtoMixed.variant = (ProtoMixed.variant + 1) % n }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next variant") }
        }
    }
}
