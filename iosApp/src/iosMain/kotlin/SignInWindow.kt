package io.gitlab.marcosfariasdev.tyba.ios

import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.Foundation.NSURL
import platform.UIKit.UIWindow
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/**
 * Opens a sign-in [page] over the app, in the system's own window, whose address and typed password the app cannot read (ADR 0005). [onClosed] runs when the
 * person closes it; the result closes it. Any thread may call both.
 */
internal fun showSignIn(page: String, onClosed: () -> Unit): () -> Unit {
    val window = SignInWindow(page, onClosed)
    dispatch_async(dispatch_get_main_queue()) { window.open() }
    return { dispatch_async(dispatch_get_main_queue()) { window.close() } }
}

private class SignInWindow(private val page: String, private val onClosed: () -> Unit) :
    NSObject(),
    ASWebAuthenticationPresentationContextProvidingProtocol {
    private var session: ASWebAuthenticationSession? = null

    fun open() {
        val url = NSURL.URLWithString(page) ?: return onClosed()
        // why: no callback scheme, since the page comes back to the app's own loopback socket, which then closes this window
        val opened = ASWebAuthenticationSession(url, callbackURLScheme = null) { _, _ -> onClosed() }
        opened.presentationContextProvider = this
        session = opened
        if (!opened.start()) onClosed()
    }

    fun close() {
        session?.cancel()
        session = null
    }

    override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor = keyWindow() ?: UIWindow()
}
