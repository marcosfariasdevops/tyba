package io.gitlab.marcosfariasdev.tyba.sharedui.core

import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineDispatcher

// why: iOS has colour filters (Settings > Accessibility > Display) and tells an app only about the greyscale one
@Composable
actual fun systemColorCorrection(ioDispatcher: CoroutineDispatcher): OsCorrection = OsCorrection.Unknown

// why: iOS opens only the app's own page of Settings for an app, never Accessibility
@Composable
actual fun rememberOpenSystemColorCorrection(): () -> Boolean = { false }

actual fun isMacOs(): Boolean = false
