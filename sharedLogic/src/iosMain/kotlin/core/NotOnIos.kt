package io.gitlab.marcosfariasdev.tyba.sharedlogic.core

/** Fails a call whose iOS half is not written yet, naming [what] is missing and what would provide it. */
// why: a prototype (#1625); an Error says "not written" where an Exception would read as a wrong password or a bad signature
internal fun notOnIos(what: String): Nothing = throw NotImplementedError("Not implemented on iOS yet: $what")
