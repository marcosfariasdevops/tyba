package io.gitlab.marcosfariasdev.tyba.sharedui

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library
import io.gitlab.marcosfariasdev.tyba.sharedui.mihon.MihonImportViewModel

/** The import dialog's ViewModel over [library]'s repositories, as Koin builds it; a test passes it as `viewModel = remember { testMihonImportViewModel(lib) }`. */
internal fun testMihonImportViewModel(library: Library) = MihonImportViewModel(library.backup, library.extensions, library.tracking)
