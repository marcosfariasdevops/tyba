package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.Modifier

// why: Whole app is never offered on Android, the OS has its own correction
internal actual fun Modifier.wholeAppCorrection(matrix: FloatArray?): Modifier = this
