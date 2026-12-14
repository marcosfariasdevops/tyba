package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontFamily
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.InvalidFont
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.LocalBookRepository
import io.gitlab.marcosfariasdev.tyba.sharedlogic.book.MAX_FONT_BYTES
import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okio.Path

/** Whether the file loads as a font on this platform. */
internal expect fun customFontLoads(file: Path): Boolean

/** The family for a stored font file; the file passed [customFontLoads] when it was imported. */
internal expect fun customFontFamily(file: Path): FontFamily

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

// why: a synced ref can name a font this device lacks; importing it writes the same pref value, so the resolution must be redone by a tick, not by the pref
private val fontsVersion = mutableIntStateOf(0)

/** Tells every [rememberCustomFont] that the stored fonts changed, so a Missing one is looked up again. */
internal fun notifyFontsChanged() {
    fontsVersion.intValue++
}

/** [rememberCustomFont] over [library]'s books, for Settings › Reading › Books, which still takes the Library. */
@Composable
internal fun rememberCustomFont(library: Library, ref: String): CustomFont = rememberCustomFont(library.localBooks, ref)

/** What the imported-font setting [ref] resolves to among the fonts [books] holds. */
@Composable
internal fun rememberCustomFont(books: LocalBookRepository, ref: String): CustomFont = rememberCustomFont(ref, books::fontFile)

/** What the imported-font setting [ref] resolves to, with [fontFile] (a ViewModel's `LocalBookRepository.fontFile`) finding a stored font's file. */
@Composable
internal fun rememberCustomFont(ref: String, fontFile: (String) -> Path?): CustomFont = remember(fontFile, ref, fontsVersion.intValue) {
    when {
        ref.isEmpty() -> CustomFont.None
        else -> fontFile(ref)?.let { CustomFont.Ready(customFontFamily(it)) } ?: CustomFont.Missing
    }
}

/** [rememberFontImporter] over [library]'s books, for Settings › Reading › Books, which still takes the Library. */
@Composable
internal fun rememberFontImporter(library: Library, onDone: (String?) -> Unit): () -> Unit = rememberFontImporter(library.localBooks, onDone)

/** Opens the system picker for a .ttf or .otf file and imports it into [books]; [onDone] gets the new ref, or null when the file is not a usable font. */
@Composable
internal fun rememberFontImporter(books: LocalBookRepository, onDone: (String?) -> Unit): () -> Unit = rememberFontImporter(books::importFont, onDone)

/**
 * Opens the system picker for a .ttf or .otf file and hands it to [importFont] (a ViewModel's `LocalBookRepository.importFont`); [onDone] gets
 * the new ref, or null when the file is not a usable font.
 */
@Composable
internal fun rememberFontImporter(importFont: suspend (bytes: ByteArray, loads: (Path) -> Boolean) -> String, onDone: (String?) -> Unit): () -> Unit {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val picker = rememberFilePickerLauncher(type = FileKitType.File(setOf("ttf", "otf")), mode = FileKitMode.Single) { file ->
        if (file != null && !busy) {
            // why: the size is checked before the bytes are read, so a huge file never fills memory
            busy = true
            scope.launch {
                // why: a platform font loader can throw anything on a file with valid magic bytes; any failure is "not a usable font", and busy always resets
                val ref = try {
                    if (file.size() > MAX_FONT_BYTES) throw InvalidFont()
                    importFont(file.readBytes(), ::customFontLoads)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (ignored: Exception) {
                    null
                } finally {
                    busy = false
                }
                if (ref != null) notifyFontsChanged()
                onDone(ref)
            }
        }
    }
    return { picker.launch() }
}
