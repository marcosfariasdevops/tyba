package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import okio.Path
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr

internal actual fun customFontLoads(file: Path): Boolean = FontMgr.default.makeFromData(Data.makeFromBytes(file.toFile().readBytes())) != null

internal actual fun customFontFamily(file: Path): FontFamily = FontFamily(Font(file.toFile()))

// why: Compose desktop's Skia paragraph reads no hyphens setting (nothing in ui-text-desktop 1.12.2 uses Hyphens outside the style classes), so the switch is hidden
internal actual val hyphenationSupported: Boolean = false
