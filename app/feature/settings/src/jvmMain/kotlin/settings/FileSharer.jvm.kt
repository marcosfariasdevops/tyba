package io.gitlab.marcosfariasdev.tyba.sharedui.settings

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineDispatcher

@Composable
actual fun rememberFileSharer(ioDispatcher: CoroutineDispatcher): FileSharer? = null
