package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.nav_back
import org.jetbrains.compose.resources.stringResource

/**
 * The back arrow of a sub-page, with [title] beside it for a list page, in the place of the category's own title. [barTitle] is what the app bar says instead on one pane, where it also takes the arrow ([InnerPage]).
 */
@Composable
fun PageBack(onBack: () -> Unit, title: String? = null, barTitle: String? = title) {
    val inner = LocalInnerPage.current
    DisposableEffect(inner, barTitle) {
        inner?.title = barTitle
        inner?.back = onBack
        onDispose {
            inner?.title = null
            inner?.back = null
        }
    }
    if (inner?.inAppBar == true) return
    Row(
        // why: an icon button pads its glyph by 12dp, so this puts the arrow on the groups' edge
        Modifier.padding(start = GroupInset - Spacing.md, end = GroupInset, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        IconAction(Icons.AutoMirrored.Filled.ArrowBack, stringResource(CoreRes.string.nav_back), onBack)
        if (title != null) Text(title, Modifier.semantics { heading() }, style = pageTitleStyle())
    }
}
