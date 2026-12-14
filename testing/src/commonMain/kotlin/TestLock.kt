package io.gitlab.marcosfariasdev.tyba.sharedlogic.lock

import io.gitlab.marcosfariasdev.tyba.sharedlogic.library.Library

/** [library]'s lock secrets, as the tests reached them before Koin built them (#951). */
// why: named like the class so the tests keep their calls; the class takes its parts one by one, so a call with a library resolves here
public fun LockSecrets(library: Library): LockSecrets = library.lockSecrets
