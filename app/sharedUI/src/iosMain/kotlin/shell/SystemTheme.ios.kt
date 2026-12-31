package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SystemTheme
import platform.UIKit.UIApplication
import platform.UIKit.UIStatusBarStyleDarkContent
import platform.UIKit.UIStatusBarStyleLightContent
import platform.UIKit.setStatusBarStyle

@Composable
internal actual fun systemTheme(): SystemTheme {
    val dark = isSystemInDarkTheme()
    // why: iOS offers no palette from the wallpaper, so Dynamic falls back to Tyba
    return remember(dark) { SystemTheme(dark) }
}

@Composable
internal actual fun SystemBars(dark: Boolean) {
    // why: Compose's view controller decides no bar style, so Info.plist leaves the status bar to the application (UIViewControllerBasedStatusBarAppearance)
    SideEffect { UIApplication.sharedApplication.setStatusBarStyle(if (dark) UIStatusBarStyleLightContent else UIStatusBarStyleDarkContent, animated = true) }
}
