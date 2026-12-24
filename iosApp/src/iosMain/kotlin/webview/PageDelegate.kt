@file:OptIn(ExperimentalForeignApi::class)

package io.gitlab.marcosfariasdev.tyba.ios.webview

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
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWindowFeatures
import platform.darwin.NSObject

/** Keeps a page to [rules] as it goes from one address to the next, and answers [proxy]'s login. */
internal class PageDelegate(private val proxy: WebViewProxy, private val rules: WebViewRules) :
    NSObject(),
    WKNavigationDelegateProtocol,
    WKUIDelegateProtocol {
    val loaded = CompletableDeferred<Unit>()

    /** Given the address a page was refused, then null once another one shows. */
    var onBlocked: (String?) -> Unit = {}
    var onChange: () -> Unit = {}

    override fun webView(webView: WKWebView, decidePolicyForNavigationAction: WKNavigationAction, decisionHandler: (WKNavigationActionPolicy) -> Unit) {
        val url = decidePolicyForNavigationAction.request.URL?.absoluteString.orEmpty()
        // why: a page fills its own empty frames, which hold no address of their own
        val allowed = url.startsWith("about:") || rules.allows(url)
        if (!allowed && decidePolicyForNavigationAction.targetFrame?.mainFrame != false) onBlocked(url)
        decisionHandler(if (allowed) WKNavigationActionPolicy.WKNavigationActionPolicyAllow else WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
    }

    // why: a link that asks for a window of its own opens here, since there is only one
    override fun webView(webView: WKWebView, createWebViewWithConfiguration: WKWebViewConfiguration, forNavigationAction: WKNavigationAction, windowFeatures: WKWindowFeatures): WKWebView? {
        webView.loadRequest(forNavigationAction.request)
        return null
    }

    override fun webView(webView: WKWebView, didReceiveAuthenticationChallenge: NSURLAuthenticationChallenge, completionHandler: (NSURLSessionAuthChallengeDisposition, NSURLCredential?) -> Unit) {
        val login = proxyLogin(didReceiveAuthenticationChallenge, proxy.port, proxy.user, proxy.password)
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

    private fun failed(error: NSError) {
        onChange()
        // why: a page that moves on before it finished ends the first load this way, and the next one tells how it went
        if (error.domain == NSURLErrorDomain && error.code == NSURLErrorCancelled) return
        loaded.completeExceptionally(ExtensionRejected("the web view did not load the page: ${error.localizedDescription}"))
    }
}
