package io.gitlab.marcosfariasdev.tyba.sharedui.shell

import androidx.compose.runtime.Composable
import io.gitlab.marcosfariasdev.tyba.sharedui.core.SystemTheme

/** What this OS offers for the theme right now; recomposes when the OS setting changes. */
@Composable internal expect fun systemTheme(): SystemTheme

/** Makes the OS bars' icons readable on the app's colours (Android); nothing on desktop. */
@Composable internal expect fun SystemBars(dark: Boolean)
