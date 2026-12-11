package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.InvalidFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.customFontFile
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.importCustomFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** Whether the file loads as a font on this platform. */
internal expect fun customFontLoads(file: File): Boolean

/** The family for a stored font file; the file passed [customFontLoads] when it was imported. */
internal expect fun customFontFamily(file: File): FontFamily

/** Whether this platform's text layout honours automatic hyphenation (Android; the desktop's Skia paragraph ignores it). */
internal expect val hyphenationSupported: Boolean

/** What an imported-font setting resolves to on this device. */
@Immutable
internal sealed interface CustomFont {
    /** No imported font is chosen. */
    data object None : CustomFont

    /** One is chosen but this device does not hold its file, so the reader shows the built-in font. */
    data object Missing : CustomFont

    data class Ready(val family: FontFamily) : CustomFont
}

@Composable
internal fun rememberCustomFont(library: Library, ref: String): CustomFont = remember(library, ref) {
    when {
        ref.isEmpty() -> CustomFont.None
        else -> library.customFontFile(ref)?.let { CustomFont.Ready(customFontFamily(it)) } ?: CustomFont.Missing
    }
}

/** Opens the system picker for a .ttf or .otf file and imports it; [onDone] gets the new ref, or null when the file is not a usable font. */
@Composable
internal fun rememberFontImporter(library: Library, onDone: (String?) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val picker = rememberFilePickerLauncher(type = FileKitType.File(setOf("ttf", "otf")), mode = FileKitMode.Single) { file ->
        if (file != null && !busy) {
            busy = true
            scope.launch {
                val ref = try {
                    library.importCustomFont(file.readBytes(), ::customFontLoads)
                } catch (ignored: InvalidFont) {
                    null
                } catch (ignored: IOException) {
                    null
                }
                busy = false
                onDone(ref)
            }
        }
    }
    return { picker.launch() }
}
