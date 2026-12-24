package io.gitlab.marcosfariasdev.tyba.sharedui.book

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.Path

// why: Compose has no font from a file on iOS, only from its bytes; a stored font's name is its hash, so it identifies the bytes
actual fun customFontFamily(file: Path): FontFamily = FontFamily(Font(file.name, systemFileSystem().read(file) { readByteArray() }))
