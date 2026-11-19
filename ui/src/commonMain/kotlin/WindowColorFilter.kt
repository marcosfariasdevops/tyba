package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.library.CorrectionScope

// why: ADR 0015, one filter on the window root (sRGB to linear, matrix, linear to sRGB) corrects images and video too; null leaves the content untouched
internal expect fun Modifier.wholeAppCorrection(matrix: FloatArray?): Modifier

// why: a state not read yet counts as not offered, so the window is never filtered on a guess
internal fun wholeAppActive(scope: CorrectionScope, os: OsCorrection?): Boolean = scope == CorrectionScope.WHOLE_APP && os != null && os.wholeAppOffered()
