package io.gitlab.marcosfariasdev.tyba.sharedui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.sharedui.core.Spacing
import io.gitlab.marcosfariasdev.tyba.sharedui.player.Levels
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_brightness
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_brightness_dim_hint
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.reader_brightness_screen_hint
import org.jetbrains.compose.resources.stringResource

/** Holds the brightness this session set while the reader shows and gives the screen's own back when it goes (docs/reader.md, [Levels.playerShown]). */
@Composable
internal fun ReaderBrightness(levels: Levels, system: Boolean) {
    DisposableEffect(levels, system) {
        levels.playerShown(true, system)
        onDispose { levels.playerShown(false, system) }
    }
}

/** The black layer over the pages where the platform cannot set the screen's brightness (the desktop, [Levels.videoDim]); none elsewhere. */
@Composable
internal fun BrightnessDim(levels: Levels) {
    val alpha = levels.videoDim
    if (alpha > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = alpha)).testTag("reader-brightness-dim"))
}

// why: the level is the session's, not a setting of the work, so the slider reads it from Levels once and is not saved (docs/reader.md)
@Composable
internal fun BrightnessRow(levels: Levels, system: Boolean) {
    var level by remember(levels, system) { mutableFloatStateOf(levels.brightness(system)) }
    val title = stringResource(Res.string.reader_brightness)
    Column(Modifier.fillMaxWidth().padding(top = Spacing.lg)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(if (levels.offersSystem) Res.string.reader_brightness_screen_hint else Res.string.reader_brightness_dim_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Slider(
            value = level,
            onValueChange = {
                level = it
                levels.setBrightness(it, system)
            },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = title }.testTag("reader-brightness"),
        )
    }
}
