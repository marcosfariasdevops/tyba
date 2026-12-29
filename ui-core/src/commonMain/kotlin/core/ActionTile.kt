package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** The place of one tile in a row of them: what [modifier] sizes it with and the [shape] its position gives it. */
class TileSlot(val modifier: Modifier, val shape: Shape)

/** The slot a control that draws itself (a follow's bell) takes; null where it is a round button. */
val LocalTileSlot = staticCompositionLocalOf<TileSlot?> { null }

/** The corners of tile [index] of [count]: the row's ends are round and the corners between two tiles only softened. */
fun tileShape(index: Int, count: Int): Shape {
    val start = if (index == 0) TileEnd else TileBetween
    val end = if (index == count - 1) TileEnd else TileBetween
    return RoundedCornerShape(topStart = start, topEnd = end, bottomEnd = end, bottomStart = start)
}

private val TileEnd = 20.dp
private val TileBetween = 8.dp
private val TileHeight = 64.dp

/** The space between two tiles of a row. */
val TileGap = Spacing.xs

/** An [icon] over its [short] name, inside a button of a row of tiles. A screen reader and a test know it by [label], which holds the short name's words. */
@Composable
fun ColumnScope.TileContent(icon: ImageVector, short: String, label: String) {
    Icon(icon, null, Modifier.size(ButtonDefaults.IconSize))
    Text(
        short,
        Modifier.clearAndSetSemantics {
            text = AnnotatedString(label)
            contentDescription = label
        },
        style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A tile that runs one action; lit while what it stands for is [on]. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ActionTile(icon: ImageVector, short: String, label: String, slot: TileSlot, onClick: () -> Unit, modifier: Modifier = Modifier, on: Boolean = false, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    FilledTonalButton(
        onClick,
        slot.modifier.then(modifier).fillMaxWidth().heightIn(min = TileHeight),
        enabled,
        slot.shape,
        ButtonDefaults.filledTonalButtonColors(if (on) scheme.secondaryContainer else scheme.surfaceContainerHighest, if (on) scheme.onSecondaryContainer else scheme.onSurface),
        contentPadding = PaddingValues(Spacing.xs),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) { TileContent(icon, short, label) }
    }
}
