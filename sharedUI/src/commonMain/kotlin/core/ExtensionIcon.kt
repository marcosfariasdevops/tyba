package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage

/** An extension's manifest icon, or its letter avatar when it has none or the image fails to decode. [name] is the accessible label when [label] is true. */
@Composable
internal fun ExtensionIcon(name: String, icon: ByteArray?, size: Dp = Sizes.avatar, label: Boolean = false, description: String = name) {
    var failed by remember(icon) { mutableStateOf(false) }
    val mod = if (label) Modifier.semantics { contentDescription = description } else Modifier.clearAndSetSemantics {}
    if (icon == null || failed) {
        androidx.compose.foundation.layout.Box(mod) { Avatar(name, null, size) }
    } else {
        AsyncImage(icon, null, mod.size(size).clip(if (size < 32.dp) MaterialTheme.shapes.extraSmall else MaterialTheme.shapes.small).mediaCorrection(), contentScale = ContentScale.Fit, onError = { failed = true })
    }
}
