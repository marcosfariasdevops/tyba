package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.sharedlogic.appearance.CorrectionScope

// why: ADR 0013, one filter (sRGB to linear, matrix, linear to sRGB) corrects images and video, which theme colors cannot reach; null leaves the content untouched
internal expect fun Modifier.colorCorrection(matrix: FloatArray?): Modifier

// why: a state not read yet counts as not offered, so the window is never filtered on a guess
internal fun wholeAppActive(scope: CorrectionScope, os: OsCorrection?): Boolean = scope == CorrectionScope.WHOLE_APP && os != null && os.wholeAppOffered()
