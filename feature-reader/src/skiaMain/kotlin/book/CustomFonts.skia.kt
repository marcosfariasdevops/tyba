package io.gitlab.marcosfariasdev.tyba.sharedui.book

import io.gitlab.marcosfariasdev.tyba.sharedlogic.files.systemFileSystem
import okio.Path
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr

actual fun customFontLoads(file: Path): Boolean = FontMgr.default.makeFromData(Data.makeFromBytes(systemFileSystem().read(file) { readByteArray() })) != null

// why: Compose's Skia paragraph reads no hyphens setting (nothing in ui-text-desktop 1.12.2 uses Hyphens outside the style classes), so the switch is hidden
actual val hyphenationSupported: Boolean = false
