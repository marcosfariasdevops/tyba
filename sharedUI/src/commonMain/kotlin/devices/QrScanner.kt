package io.gitlab.marcosfariasdev.tyba.sharedui.devices

import androidx.compose.runtime.staticCompositionLocalOf
import io.gitlab.marcosfariasdev.tyba.sharedui.App

/** A camera scanner for pairing QR codes, where the platform has one (Android, docs/sync.md); the desktop has none. */
interface QrScanner {
    /** Opens the camera, asking for its permission now. A pairing link it reads goes where an opened tyba://pair link goes (the `pairLink` flow of [App]). */
    fun scan()

    fun scanWatch() = scan()

    /** Opens the camera for a WireGuard config QR code (#224); [onText] gets the config text the first such code holds. */
    fun scanWireGuard(onText: (String) -> Unit)
}

/** A pairing link pushed by the platform; [scanned]: it came from the in-app scanner, so the dialog pairs without asking. */
data class PairRequest(val link: String, val scanned: Boolean)

internal val LocalQrScanner = staticCompositionLocalOf<QrScanner?> { null }
