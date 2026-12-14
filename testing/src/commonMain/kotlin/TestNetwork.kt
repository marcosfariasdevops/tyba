package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library

// why: named like the class so the tests keep their calls from before Koin built it (#951); the class takes its parts one by one,
// so a call with a library resolves here

/** [library]'s network settings. */
public fun NetworkPreferences(library: Library): NetworkPreferences = library.networkPreferences
