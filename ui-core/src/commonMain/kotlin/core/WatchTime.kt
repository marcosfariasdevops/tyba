package io.gitlab.marcosfariasdev.tyba.sharedui.core

import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.uicore.resources.stats_hm
import io.gitlab.marcosfariasdev.tyba.uicore.resources.stats_min
import org.jetbrains.compose.resources.stringResource

/** [millis] of watching as minutes, or hours and minutes from an hour up. */
@Composable
fun watchTime(millis: Long): String {
    val minutes = millis / 60_000
    return if (minutes < 60) {
        stringResource(CoreRes.string.stats_min, minutes.toInt())
    } else {
        stringResource(CoreRes.string.stats_hm, (minutes / 60).toInt(), (minutes % 60).toInt())
    }
}
