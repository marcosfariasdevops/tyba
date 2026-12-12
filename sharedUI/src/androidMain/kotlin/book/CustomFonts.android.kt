package io.gitlab.marcosfariasdev.tyba.sharedui.book

import android.graphics.Typeface
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import java.io.File

internal actual fun customFontLoads(file: File): Boolean = Typeface.Builder(file).build() != null

internal actual fun customFontFamily(file: File): FontFamily = FontFamily(Font(file))

internal actual val hyphenationSupported: Boolean = true
