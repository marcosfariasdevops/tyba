package io.gitlab.marcosfariasdev.tyba.ios.scan

import androidx.compose.ui.window.ComposeUIViewController
import io.gitlab.marcosfariasdev.tyba.ios.AppLinks
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.looksLikeWireGuardConfig
import io.gitlab.marcosfariasdev.tyba.sharedui.core.QrScanner
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.scan_hint
import io.gitlab.marcosfariasdev.tyba.uicore.resources.scan_hint_watch
import io.gitlab.marcosfariasdev.tyba.uicore.resources.scan_hint_wireguard
import org.jetbrains.compose.resources.StringResource
import platform.AVFoundation.AVCaptureDevice
import platform.AVFoundation.AVMediaTypeVideo
import platform.UIKit.UIApplication
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene

/** Reads the app's QR codes with the camera, on a screen of its own that asks for the camera when it opens. */
internal class CameraScanner private constructor(private val camera: AVCaptureDevice, private val links: AppLinks) : QrScanner {
    override fun scan() = open(CoreRes.string.scan_hint, AppLinks::isPairLink) { links.open(it, scanned = true) }

    override fun scanWatch() = open(CoreRes.string.scan_hint_watch, AppLinks::isWatchLink) { links.open(it, scanned = true) }

    // why: the config holds a private key, so its text goes to the caller alone
    override fun scanWireGuard(onText: (String) -> Unit) = open(CoreRes.string.scan_hint_wireguard, ::looksLikeWireGuardConfig, onText)

    private fun open(hint: StringResource, accepts: (String) -> Boolean, onText: (String) -> Unit) {
        val presenter = topController() ?: return
        var shown = false
        var closed = false
        fun close(text: String? = null) {
            // why: UIKit ignores the dismissal of a screen that is still coming in, which would lose the text and leave no way out. The
            // camera also reads while the screen leaves, and a code seen after the person closed it is not wanted any more
            if (!shown || closed) return
            closed = true
            // why: the screen that asked is back before the text reaches it
            presenter.dismissViewControllerAnimated(true) { text?.let(onText) }
        }
        val screen = ComposeUIViewController { ScanScreen(camera, hint, accepts = { shown && accepts(it) }, onText = ::close, onClose = { close() }) }
        screen.modalPresentationStyle = UIModalPresentationFullScreen
        presenter.presentViewController(screen, animated = true) { shown = true }
    }

    companion object {
        /** Null where there is no camera, as on the simulator. */
        fun orNull(links: AppLinks): QrScanner? = AVCaptureDevice.defaultDeviceWithMediaType(AVMediaTypeVideo)?.let { CameraScanner(it, links) }
    }
}

private fun topController(): UIViewController? {
    val scene = UIApplication.sharedApplication.connectedScenes.firstNotNullOfOrNull { it as? UIWindowScene }
    return generateSequence(scene?.keyWindow?.rootViewController) { it.presentedViewController }.lastOrNull()
}
