package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.MihonImportViewModel
import io.gitlab.marcosfariasdev.tyba.testing.TestGraph

/** The import dialog's ViewModel over [graph]'s repositories, as Koin builds it; a test passes it as `viewModel = remember { testMihonImportViewModel(lib) }`. */
internal fun testMihonImportViewModel(graph: TestGraph) = MihonImportViewModel(graph.backup, graph.extensions, graph.tracking)
