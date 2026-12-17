package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.Res
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_reason_added
import io.gitlab.marcosfariasdev.tyba.sharedui.resources.groups_reason_matched
import org.jetbrains.compose.resources.stringResource

/** Sparkle for matched by the rule, pin for added by hand; each says so to a screen reader. */
@Composable
internal fun ReasonIcons(matched: Boolean, added: Boolean) {
    val tint = MaterialTheme.colorScheme.primary
    if (matched) Icon(Icons.Default.AutoAwesome, stringResource(Res.string.groups_reason_matched), Modifier.size(18.dp), tint = tint)
    if (added) Icon(Icons.Default.PushPin, stringResource(Res.string.groups_reason_added), Modifier.size(18.dp), tint = tint)
}
