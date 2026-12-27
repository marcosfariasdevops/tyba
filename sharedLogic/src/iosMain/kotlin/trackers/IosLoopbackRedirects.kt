package io.gitlab.marcosfariasdev.tyba.sharedlogic.trackers

import io.gitlab.marcosfariasdev.tyba.sharedlogic.network.KtorSockets

/**
 * [LoopbackRedirects] on iOS's sockets. iOS stops an app that leaves the screen, and its socket with it, so the page opens over the app in [window], which
 * tells when the user closed it and hands back what closes it.
 */
public class IosLoopbackRedirects(private val window: (page: String, onClosed: () -> Unit) -> (() -> Unit)) : LoopbackRedirects {
    override fun open(port: Int): LoopbackRedirect = ConnectionRedirect(KtorSockets, port, KtorSockets.scope, window)
}
