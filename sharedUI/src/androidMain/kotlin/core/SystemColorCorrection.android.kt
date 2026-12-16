package io.gitlab.marcosfariasdev.tyba.sharedui.core

import android.content.ActivityNotFoundException
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineDispatcher

private const val ENABLED = "accessibility_display_daltonizer_enabled"
private const val TYPE = "accessibility_display_daltonizer"

@Composable
internal actual fun systemColorCorrection(ioDispatcher: CoroutineDispatcher): OsCorrection {
    val resolver = LocalContext.current.contentResolver
    fun read(): OsCorrection = OsCorrection.Known(
        on = Settings.Secure.getInt(resolver, ENABLED, 0) == 1,
        type = when (Settings.Secure.getInt(resolver, TYPE, -1)) {
            11 -> OsCorrectionType.PROTANOPIA
            12 -> OsCorrectionType.DEUTERANOPIA
            13 -> OsCorrectionType.TRITANOPIA
            else -> null
        },
    )
    var state by remember { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                state = read()
            }
        }
        resolver.registerContentObserver(Settings.Secure.getUriFor(ENABLED), false, observer)
        resolver.registerContentObserver(Settings.Secure.getUriFor(TYPE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return state
}

@Composable
@ReadOnlyComposable
internal actual fun rememberOpenSystemColorCorrection(): () -> Boolean {
    val context = LocalContext.current
    return {
        try {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}

internal actual fun isMacOs(): Boolean = false
