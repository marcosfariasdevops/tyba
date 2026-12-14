package io.gitlab.marcosfariasdev.tyba.sharedlogic.network

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library

// why: named like the classes so the tests keep their calls from before Koin built them (#951); the classes take their parts one by one,
// so a call with a library resolves here

/** [library]'s network settings. */
public fun NetworkPreferences(library: Library): NetworkPreferences = library.networkPreferences
