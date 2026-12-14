package io.gitlab.marcosfariasdev.tyba.sharedlogic.library

/** A link resolver over [library]'s parts, as `repositoryModule` builds one, with its own [limitMillis]. */
// why: named like the class so the tests keep their calls from before Koin built its parts (#951); a call with a library resolves here
internal fun LinkResolver(library: Library, limitMillis: Long = LINK_RESOLVE_MILLIS): LinkResolver = LinkResolver(library.sourceCalls, library.db.extensions(), library.scope, library.defaultDispatcher, limitMillis)
