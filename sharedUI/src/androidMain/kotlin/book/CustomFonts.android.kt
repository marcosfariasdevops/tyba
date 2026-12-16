package io.gitlab.marcosfariasdev.tyba.sharedui.book

import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import okio.Path

internal actual fun customFontLoads(file: Path): Boolean = Typeface.Builder(file.toFile()).build() != null

internal actual fun customFontFamily(file: Path): FontFamily = FontFamily(Font(file.toFile()))

internal actual val hyphenationSupported: Boolean = true
