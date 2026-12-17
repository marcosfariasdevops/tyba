package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedlogic.reader.PageGap

internal val PageGap.dp: Dp get() = when (this) {
    PageGap.NONE -> 0.dp
    PageGap.SMALL -> 8.dp
    PageGap.LARGE -> 24.dp
}
