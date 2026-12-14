package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

import org.koin.core.Koin
import java.util.Collections
import java.util.WeakHashMap

// why: weak keys, so a test's library and its graph go once the test drops the library
private val graphs = Collections.synchronizedMap(WeakHashMap<Library, Koin>())

internal actual fun rememberGraph(library: Library, graph: Koin) {
    graphs[library] = graph
}

internal actual fun graphOf(library: Library): Koin? = graphs[library]
