package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SystemTheme

@Composable
internal actual fun systemTheme(): SystemTheme {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    // why: below API 31 there are no system colours, so Dynamic falls back to Tyba; configuration changes (dark mode, wallpaper) recreate the activity, so no observer
    return remember(ctx, dark) {
        SystemTheme(dark, if (Build.VERSION.SDK_INT >= 31) { d -> if (d) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx) } else null)
    }
}

@Composable
internal actual fun SystemBars(dark: Boolean) {
    val view = LocalView.current
    val activity = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }.firstOrNull { it is android.app.Activity } as? android.app.Activity ?: return
    SideEffect {
        WindowCompat.getInsetsController(activity.window, view).run {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
}
