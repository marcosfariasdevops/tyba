package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.core.notOnIos
import io.gitlab.marcosfariasdev.tyba.sharedlogic.sync.RelayClients

/** The loopback proxies of WebViews and relayed sources, not written yet: every call fails. */
public class IosLoopbackProxies : LoopbackProxies {
    override fun open(dial: suspend (String, Int) -> Upstream, allowHost: (String) -> Boolean): LoopbackProxy = notOnIos("the loopback proxy; POSIX sockets would do it")

    override fun relayClients(proxy: LoopbackProxy): RelayClients = notOnIos("clients through the loopback proxy")
}
