package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import okio.Path

actual fun customFontFamily(file: Path): FontFamily = FontFamily(Font(file.toFile()))
