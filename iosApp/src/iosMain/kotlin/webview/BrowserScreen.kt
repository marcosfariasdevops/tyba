package io.gitlab.marcosfariasdev.tyba.ios.webview

import io.gitlab.marcosfariasdev.tyba.ios.topController
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.ExtensionRejected
import io.gitlab.marcosfariasdev.tyba.uicore.resources.CoreRes
import io.gitlab.marcosfariasdev.tyba.uicore.resources.webview_blocked
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import platform.Foundation.NSURL
import platform.UIKit.UIAction
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIBarButtonSystemItem
import platform.UIKit.UIImage
import platform.UIKit.UIModalPresentationFullScreen
import platform.UIKit.UINavigationController
import platform.UIKit.UIView
import platform.UIKit.UIViewController
import platform.UIKit.navigationItem
import platform.UIKit.setToolbarItems
import kotlin.coroutines.resume

/** The sign-in window of an extension: its [page] under a bar with the system's own buttons. */
internal class BrowserScreen(private val page: WebPage, private val title: String) {
    private val answer = CompletableDeferred<Boolean>()
    private val notices = Channel<suspend () -> String?>(Channel.CONFLATED)
    private val back = symbol("chevron.backward") { page.view.goBack() }
    private val forward = symbol("chevron.forward") { page.view.goForward() }
    private val content = UIViewController().apply {
        view = page.view
        title = this@BrowserScreen.title
        navigationItem.leftBarButtonItem = system(UIBarButtonSystemItem.UIBarButtonSystemItemCancel) { answer.complete(false) }
        navigationItem.rightBarButtonItem = system(UIBarButtonSystemItem.UIBarButtonSystemItemDone) { answer.complete(true) }
        setToolbarItems(
            listOf(back, space(), forward, space(), system(UIBarButtonSystemItem.UIBarButtonSystemItemRefresh) { page.view.reload() }),
        )
    }

    /** Shows the page until the person closes it; true when they are done, false when they gave up. */
    suspend fun show(): Boolean = coroutineScope {
        val presenter = topController() ?: throw ExtensionRejected("there is no window to open the page in")
        val screen = UINavigationController(rootViewController = content)
        screen.modalPresentationStyle = UIModalPresentationFullScreen
        screen.setToolbarHidden(false)
        page.watch(
            onBlocked = { url -> notices.trySend { url?.let { getString(CoreRes.string.webview_blocked, NSURL.URLWithString(it)?.host ?: it) } } },
            onFailed = { reason -> notices.trySend { reason } },
            onChange = ::refresh,
        )
        refresh()
        val notes = launch { for (notice in notices) content.navigationItem.prompt = notice() }
        var closed = false
        try {
            // why: UIKit ignores the dismissal of a screen that is still coming in, which would leave this one with nobody to close it
            withContext(NonCancellable) { suspendCancellableCoroutine { shown -> presenter.presentViewController(screen, animated = true) { shown.resume(Unit) } } }
            answer.await().also { closed = true }
        } finally {
            notes.cancel()
            // why: the app lock closes the window too, and the page may not show over it on its way out
            withContext(NonCancellable) { suspendCancellableCoroutine { gone -> presenter.dismissViewControllerAnimated(closed) { gone.resume(Unit) } } }
            letGo()
        }
    }

    // why: the buttons hold this screen and it holds them, a circle through UIKit that Kotlin never frees, and the page would go on running in it
    private fun letGo() {
        content.navigationItem.leftBarButtonItem = null
        content.navigationItem.rightBarButtonItem = null
        content.setToolbarItems(null)
        back.primaryAction = null
        forward.primaryAction = null
        content.view = UIView()
    }

    private fun refresh() {
        back.enabled = page.view.canGoBack
        forward.enabled = page.view.canGoForward
        content.title = page.view.title?.takeIf { it.isNotBlank() } ?: title
    }
}

private fun action(run: () -> Unit) = UIAction.actionWithTitle("", image = null, identifier = null) { run() }

private fun system(item: UIBarButtonSystemItem, run: () -> Unit) = UIBarButtonItem(barButtonSystemItem = item, primaryAction = action(run))

// why: the system names these pictures for a screen reader, in its own language
private fun symbol(name: String, run: () -> Unit) = UIBarButtonItem(primaryAction = UIAction.actionWithTitle("", image = UIImage.systemImageNamed(name), identifier = null) { run() })

private fun space() = UIBarButtonItem.flexibleSpaceItem()
