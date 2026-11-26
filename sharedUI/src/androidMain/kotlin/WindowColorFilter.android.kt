package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.ui.Modifier

// why: Whole app is never offered on Android, the OS has its own correction
internal actual fun Modifier.colorCorrection(matrix: FloatArray?): Modifier = this
