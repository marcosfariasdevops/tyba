package io.gitlab.marcosfariasdev.tyba.sharedui.book

import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import okio.Path

actual fun customFontLoads(file: Path): Boolean = Typeface.Builder(file.toFile()).build() != null

actual fun customFontFamily(file: Path): FontFamily = FontFamily(Font(file.toFile()))

actual val hyphenationSupported: Boolean = true
