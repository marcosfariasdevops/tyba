package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

// why: named like the classes so the tests keep their calls; the classes take their parts one by one, so a call with a graph resolves here

/** [graph]'s network settings. */
public fun NetworkPreferences(graph: TestGraph): NetworkPreferences = graph.networkPreferences

/** The tunnel providers over [graph]'s settings, client and network. */
public fun TunnelProviders(graph: TestGraph): TunnelProviders = TunnelProviders(graph.prefs, graph.http, graph.clock, graph.network.outsideTunnelHttp)
