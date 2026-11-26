package io.gitlab.marcosfariasdev.tyba.sharedui

import androidx.compose.runtime.staticCompositionLocalOf

/** A camera scanner for pairing QR codes, where the platform has one (Android, ADR 0034); the desktop has none. */
interface QrScanner {
    /** Opens the camera, asking for its permission now. A pairing link it reads goes where an opened tyba://pair link goes (the `pairLink` flow of [App]). */
    fun scan()
}

internal val LocalQrScanner = staticCompositionLocalOf<QrScanner?> { null }
