package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SystemTheme
import io.gitlab.marcosfariasdev.tyba.sharedui.core.seedScheme

/** Portal values to a SystemTheme: color-scheme 1 dark, 2 light, 0 none; an accent seeds the dynamic scheme. */
internal fun portalTheme(p: PortalAppearance): SystemTheme {
    val dark = p.accent?.let { seedScheme(it, true) }
    val light = p.accent?.let { seedScheme(it, false) }
    return SystemTheme(
        dark = when (p.colorScheme) {
            1 -> true
            2 -> false
            else -> null
        },
        dynamic = if (dark != null && light != null) { d -> if (d) dark else light } else null,
    )
}

@Composable
internal actual fun systemTheme(): SystemTheme {
    // why: the flow is remembered once so only one gdbus monitor runs
    val p by remember { portalAppearance() }.collectAsStateWithLifecycle(PortalAppearance())
    return remember(p) { portalTheme(p) }
}

@Composable
internal actual fun SystemBars(dark: Boolean) {
    // why: a desktop window has no system bars to tint
}
