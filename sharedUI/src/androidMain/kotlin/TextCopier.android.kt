package io.gitlab.marcosfariasdev.tyba.sharedui

import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry

internal actual fun plainTextClipEntry(text: String): ClipEntry = ClipEntry(ClipData.newPlainText("", text))

internal var plantedAndroid547 = mutableListOf<Int>()
