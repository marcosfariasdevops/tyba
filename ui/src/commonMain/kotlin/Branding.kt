package io.gitlab.marcosfariasdev.tyba.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.core.integrations.Branding
import io.gitlab.marcosfariasdev.tyba.core.integrations.DeArrowConfig
import io.gitlab.marcosfariasdev.tyba.core.library.Library
import io.gitlab.marcosfariasdev.tyba.core.library.PlayItem

/** Where DeArrow lookups go; [config] is null while DeArrow is off. */
internal class BrandingContext(val library: Library, val config: DeArrowConfig?)

internal val LocalBranding = staticCompositionLocalOf<BrandingContext?> { null }

/** [item] with its DeArrow title and thumbnail once they load; the item itself while DeArrow is off or has nothing. For display only: actions keep the original. */
@Composable
internal fun rememberBranded(item: PlayItem): PlayItem {
    val ctx = LocalBranding.current
    val config = ctx?.config
    val b by produceState<Branding?>(null, config, item.url) {
        value = if (ctx != null && config != null) ctx.library.branding.get(config, item) else null
    }
    val got = b ?: return item
    return item.copy(title = got.title ?: item.title, thumbnail = got.thumbnail ?: item.thumbnail)
}
