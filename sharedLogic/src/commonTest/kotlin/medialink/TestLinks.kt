package io.gitlab.marcosfariasdev.tyba.sharedlogic.medialink

import io.gitlab.marcosfariasdev.tyba.sharedlogic.defaultDispatcher
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LINK_RESOLVE_MILLIS
import io.gitlab.marcosfariasdev.tyba.sharedlogic.extension.LinkResolver
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** A link resolver over [graph]'s parts, as `repositoryModule` builds one, with its own [limitMillis]. */
// why: named like the class so the tests keep their calls from before Koin built its parts (#951); a call with a graph resolves here
internal fun LinkResolver(graph: TestGraph, limitMillis: Long = LINK_RESOLVE_MILLIS): LinkResolver = LinkResolver(graph.sourceCalls, graph.db.extensions(), graph.scope, graph.defaultDispatcher, limitMillis)
