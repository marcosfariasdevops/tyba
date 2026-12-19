package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** [text]'s QR code as rows of true cells. */
internal expect fun qrMatrix(text: String): Array<BooleanArray>

/** [text] as a QR code, dark on white in every theme so a camera reads it (docs/sync.md). */
@Composable
fun QrCode(text: String, description: String, modifier: Modifier = Modifier) {
    val matrix = remember(text) { qrMatrix(text) }
    val width = matrix.firstOrNull()?.size ?: 0
    Canvas(modifier.aspectRatio(1f).background(Color.White).padding(12.dp).semantics { contentDescription = description }) {
        val cell = size.width / width
        for (y in matrix.indices) {
            for (x in 0 until width) {
                if (matrix[y][x]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
