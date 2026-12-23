package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import io.gitlab.marcosfariasdev.tyba.sharedlogic.playlists.PREVIEW_COUNT

/**
 * One image fills the art; from three on, the first takes two thirds and the next two stack beside it. Empty: [emptyIcon] on a plain surface.
 * [onLoaded] tells that the first picture there is has loaded, the one that stands for the art.
 */
@Composable
fun Mosaic(thumbnails: List<String?>, emptyIcon: ImageVector, modifier: Modifier = Modifier, sources: List<String?> = emptyList(), onLoaded: (url: String) -> Unit = {}) {
    val p = thumbnails
    val gap = 2.dp
    val first = p.firstOrNull { it != null }
    val loaded = { url: String -> if (url == first) onLoaded(url) }
    Box(modifier) {
        when {
            p.isEmpty() -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
                Icon(emptyIcon, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
            }

            p.size < PREVIEW_COUNT -> MosaicTile(p[0], sources.getOrNull(0), loaded, Modifier.fillMaxSize())

            else -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                MosaicTile(p[0], sources.getOrNull(0), loaded, Modifier.weight(2f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                    MosaicTile(p[1], sources.getOrNull(1), loaded, Modifier.weight(1f).fillMaxWidth())
                    MosaicTile(p[2], sources.getOrNull(2), loaded, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun MosaicTile(thumbnail: String?, source: String?, onLoaded: (url: String) -> Unit, modifier: Modifier) = Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest), contentAlignment = Alignment.Center) {
    if (thumbnail != null) {
        AsyncImage(sourceImageModel(LocalPlatformContext.current, thumbnail, source), null, Modifier.fillMaxSize().mediaCorrection(), contentScale = ContentScale.Crop, onSuccess = { onLoaded(thumbnail) })
    } else {
        Icon(Icons.Default.PlayArrow, null, Modifier.fillMaxHeight(0.35f).aspectRatio(1f), tint = MaterialTheme.colorScheme.outline)
    }
}
