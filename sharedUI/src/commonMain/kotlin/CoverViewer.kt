package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.CoverRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.common_close
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_cover_change
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_cover_not_image
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_cover_reset
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.series_cover_too_large
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * A work's cover over the whole window (docs/library.md), fit to it under its bar; closed by Close, Back or Esc.
 * [onChange] (null: no action) picks an image of the user's own; [onReset] (only for such an image) goes back to the source's.
 */
@Composable
internal fun CoverViewer(model: Any?, title: String, onChange: (() -> Unit)?, onReset: (() -> Unit)?, onDismiss: () -> Unit) {
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("cover-viewer")) {
            // why: with no image there is nothing to load, and touching Coil would create its singleton loader before the App sets it
            if (model != null) AsyncImage(model, title, Modifier.fillMaxSize().padding(top = 56.dp), contentScale = ContentScale.Fit)
            // why: the bar stays light on the black backdrop whatever the app's theme, as an image viewer's does
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopStart).background(Color.Black.copy(alpha = 0.55f)).safeDrawingPadding().padding(horizontal = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onDismiss) { Icon(Icons.Default.Close, stringResource(Res.string.common_close), tint = Color.White) }
                Text(title, Modifier.weight(1f).padding(horizontal = Spacing.sm), color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (onReset != null) TextButton(onReset) { Text(stringResource(Res.string.series_cover_reset), color = Color.White) }
                if (onChange != null) TextButton(onChange) { Text(stringResource(Res.string.series_cover_change), color = Color.White) }
            }
        }
    }
}

/** Opens the system's image picker; the image chosen becomes the cover of work [refId] on [source], or a notice says why it cannot. */
@Composable
internal fun rememberCoverPicker(library: Library, source: String, refId: String, scope: CoroutineScope, notices: Notices): () -> Unit = rememberCoverPicker({ bytes -> library.artwork.setCustomCover(source, refId, bytes) }, scope, notices)

/**
 * Opens the system's image picker and hands the image chosen to [setCover] (a ViewModel's call to `ArtworkRepository.setCustomCover`), or a
 * notice says why it cannot be a cover, when [setCover] throws [CoverRejected].
 */
@Composable
internal fun rememberCoverPicker(setCover: suspend (ByteArray) -> Unit, scope: CoroutineScope, notices: Notices): () -> Unit {
    val launcher = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        if (file != null) {
            scope.launch {
                try {
                    setCover(file.readBytes())
                } catch (e: CoverRejected) {
                    notices.show(getString(if (e.reason == CoverRejected.Reason.TOO_LARGE) Res.string.series_cover_too_large else Res.string.series_cover_not_image))
                }
            }
        }
    }
    return { launcher.launch() }
}
