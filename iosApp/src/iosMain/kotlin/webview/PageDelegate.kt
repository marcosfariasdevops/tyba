@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.webview

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.runCatchingExceptions
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewProxy
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.WebViewRules
import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.proxyLogin
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.coroutines.CompletableDeferred
import platform.Foundation.NSError
import platform.Foundation.NSURLAuthenticationChallenge
import platform.Foundation.NSURLAuthenticationMethodServerTrust
import platform.Foundation.NSURLCredential
import platform.Foundation.NSURLErrorCancelled
import platform.Foundation.NSURLErrorDomain
import platform.Foundation.NSURLSessionAuthChallengeDisposition
import platform.Foundation.NSURLSessionAuthChallengePerformDefaultHandling
import platform.Foundation.NSURLSessionAuthChallengeRejectProtectionSpace
import platform.Foundation.NSURLSessionAuthChallengeUseCredential
import platform.WebKit.WKFrameInfo
import platform.WebKit.WKMediaCaptureType
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKPermissionDecision
import platform.WebKit.WKSecurityOrigin
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWindowFeatures
import platform.darwin.NSObject

private const val WEBKIT_ERRORS = "WebKitErrorDomain"
private const val LOAD_INTERRUPTED = 102L

/** Keeps a page to [rules] and its [route] as it goes from one address to the next, and answers [proxy]'s login. */
internal class PageDelegate(private val proxy: WebViewProxy, private val route: PageRoute, private val rules: WebViewRules) :
    NSObject(),
    WKNavigationDelegateProtocol,
    WKUIDelegateProtocol {
    val loaded = CompletableDeferred<Unit>()

    /** Given the address a page was refused, then null once another one shows. */
    var onBlocked: (String?) -> Unit = {}
    var onChange: () -> Unit = {}

    /** Given what the system says of a page that did not load. */
    var onFailed: (String) -> Unit = {}

    /** True in a window a person looks at: a page behind the app opens nothing by itself. */
    var opensLinks = false

    /** Lets go of who listens. */
    fun forget() {
        onBlocked = {}
        onChange = {}
        onFailed = {}
    }

    override fun webView(webView: WKWebView, decidePolicyForNavigationAction: WKNavigationAction, decisionHandler: (WKNavigationActionPolicy) -> Unit) {
        val url = decidePolicyForNavigationAction.request.URL?.absoluteString.orEmpty()
        // why: a page fills its own empty frames, which hold no address of their own
        val allowed = url.startsWith("about:") || rules.allows(url)
        if (allowed && decidePolicyForNavigationAction.targetFrame?.mainFrame == true) renewRoute()
        if (!allowed && decidePolicyForNavigationAction.targetFrame?.mainFrame != false) onBlocked(url)
        decisionHandler(if (allowed) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }

    // why: a link that asks for a window of its own opens here, since there is only one
    override fun webView(webView: WKWebView, createWebViewWithConfiguration: WKWebViewConfiguration, forNavigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures): WKWebView? {
        if (opensLinks) webView.loadRequest(forNavigationAction.request)
        return null
    }

    // why: WebKit asks the person when nobody answers here, and the app may use the camera for its scanner
    override fun webView(webView: WKWebView, requestMediaCapturePermissionForOrigin: WKSecurityOrigin, initiatedByFrame: WKFrameInfo, type: WKMediaCaptureType, decisionHandler: (WKPermissionDecision) -> Unit) = decisionHandler(WKPermissionDecision.WKPermissionDecisionDeny)

    override fun webView(webView: WKWebView, requestDeviceOrientationAndMotionPermissionForOrigin: WKSecurityOrigin, initiatedByFrame: WKFrameInfo, decisionHandler: (WKPermissionDecision) -> Unit) = decisionHandler(WKPermissionDecision.WKPermissionDecisionDeny)

    override fun webView(webView: WKWebView, didReceiveAuthenticationChallenge: NSURLAuthenticationChallenge, completionHandler: (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit) {
        // why: the proxy may have no port to give, and an error that left a call of WebKit's would end the app
        val login = runCatchingExceptions { proxyLogin(didReceiveAuthenticationChallenge, proxy.port, proxy.user, proxy.password) }.getOrNull()
        when {
            login != null -> completionHandler(NSURLSessionAuthChallengeUseCredential, login)

            // why: the system checks the certificate, and refuses a bad one
            didReceiveAuthenticationChallenge.protectionSpace.authenticationMethod == NSURLAuthenticationMethodServerTrust ->
                completionHandler(NSURLSessionAuthChallengePerformDefaultHandling, null)

            // why: a login the device keeps for a site is not the extension's
            else -> completionHandler(NSURLSessionAuthChallengeRejectProtectionSpace, null)
        }
    }

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, didCommitNavigation: WKNavigation?) {
        onBlocked(null)
        onChange()
    }

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) {
        loaded.complete(Unit)
        onChange()
    }

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, didFailProvisionalNavigation: WKNavigation?, withError: NSError) = failed(withError)

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, didFailNavigation: WKNavigation?, withError: NSError) = failed(withError)

    override fun webViewWebContentProcessDidTerminate(webView: WKWebView) {
        loaded.completeExceptionally(ExtensionRejected("the web view's process ended"))
        onChange()
    }

    // why: with no proxy to give, the page keeps the dead one and its load fails; an error that left a call of WebKit's would end the app
    private fun renewRoute() {
        runCatchingExceptions { route.renew() }
    }

    private fun failed(error: NSError) {
        renewRoute()
        onChange()
        // why: a page that moves on before it finished ends the first load this way, and the next one tells how it went
        if (error.domain == NSURLErrorDomain && error.code == NSURLErrorCancelled) return
        // why: a refused address ends its load too, and onBlocked already told it
        if (error.domain != WEBKIT_ERRORS || error.code != LOAD_INTERRUPTED) onFailed(error.localizedDescription)
        loaded.completeExceptionally(ExtensionRejected("the web view did not load the page: ${error.localizedDescription}"))
    }
}
