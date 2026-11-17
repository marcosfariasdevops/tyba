package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Suppress("UNUSED_PARAMETER")
@Composable
fun FeedScreen(library: Library) {
    Box(Modifier.fillMaxSize(), Alignment.Center) { Text(stringResource(Res.string.placeholder_feed)) }
}
